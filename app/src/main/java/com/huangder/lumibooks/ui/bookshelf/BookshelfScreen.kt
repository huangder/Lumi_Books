@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.ui.bookshelf.spine.SpineArrangement
import com.huangder.lumibooks.ui.theme.usesFlatLumiChrome
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import com.huangder.lumibooks.ui.icons.ControlIcon
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassSamplingQuality
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import com.huangder.lumibooks.ui.components.liquidGlassMenuAnchor
import com.huangder.lumibooks.ui.components.shiftHue
import androidx.compose.foundation.layout.fillMaxHeight
import com.huangder.lumibooks.ui.icons.AppIcons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.itemsIndexed as lazyListItemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.drawAppShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.animation.core.snap
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookshelfLayout
import com.huangder.lumibooks.domain.model.BookDeleteMode
import com.huangder.lumibooks.data.sync.BookDownloadState
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.FolderMoveResult
import com.huangder.lumibooks.domain.model.LibraryFolder
import com.huangder.lumibooks.ui.animation.AppEasing
import com.huangder.lumibooks.ui.animation.LumiMotion
import com.huangder.lumibooks.ui.components.rememberLazyGridReorderState
import com.huangder.lumibooks.ui.components.rememberLazyListReorderState
import com.huangder.lumibooks.ui.components.reorderableItemMotion
import com.huangder.lumibooks.ui.animation.OverscrollBounce
import com.huangder.lumibooks.ui.animation.mainTabEntrance
import com.huangder.lumibooks.ui.animation.BookCoverTitleColor
import com.huangder.lumibooks.ui.animation.BookCoverTitleStyle
import com.huangder.lumibooks.ui.animation.BookReaderTransitionPhase
import com.huangder.lumibooks.ui.animation.LocalBookReaderAnchorScope
import com.huangder.lumibooks.ui.animation.bookCoverTransitionAnchor
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.layout.currentAdaptiveWindowInfo
import com.huangder.lumibooks.ui.components.StatusGradientOverlay
import com.huangder.lumibooks.ui.components.LocalMainNavigationInsets
import com.huangder.lumibooks.ui.components.BookCoverStatusBadge
import com.huangder.lumibooks.ui.components.BookProgressStatus
import com.huangder.lumibooks.ui.components.CloudAwareBookDeleteDialog
import com.huangder.lumibooks.ui.components.DeferredLoadingIndicator
import com.huangder.lumibooks.ui.components.ProvideLiquidGlassBackdrop
import com.huangder.lumibooks.ui.animation.coverFlowEntranceItem
import com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop
import com.huangder.lumibooks.ui.navigation.LocalMainTabBackground
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.LiquidGlassMenuItem
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.LiquidGlassMenuSpec
import com.huangder.lumibooks.ui.components.LiquidGlassTextButton
import com.huangder.lumibooks.ui.components.LocalLiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.home.HomeViewModel
import com.huangder.lumibooks.ui.home.SortBy
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import com.huangder.lumibooks.R
import androidx.compose.ui.res.stringResource
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    initialLayoutMode: Int? = null,
    onNavigateToReader: (book: Book, sourceBounds: Rect?) -> Unit,
    onAddBook: (folderId: String?) -> Unit,
    requestedFolderId: String? = null,
    onRequestedFolderConsumed: () -> Unit = {},
    onMessage: (String) -> Unit = {},
    onRefreshAuthorizedDirectories: () -> Unit = {},
    onOverlayProgressChange: (Float) -> Unit = {},
    onSearchActiveChange: (Boolean) -> Unit = {},
    onContextMenuVisibleChange: (Boolean) -> Unit = {},
    onFolderOpenChange: (Boolean) -> Unit = {},
    onCurrentFolderChange: (String?) -> Unit = {},
    onHeaderBottomChange: (Float) -> Unit = {},
    onEnterCoverFlow: (((() -> Unit)) -> Unit)? = null,
    onNavigateToReaderCoverFlow: ((Book, Rect?) -> Unit)? = null,
    onNavigateToReaderZoom: ((Book, Rect?) -> Unit)? = null,
    onNavigateToReaderTurnstile: ((Book, Rect?) -> Unit)? = null,
    onOpenHiddenLibrary: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
    onStartupContentPlaced: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tilesAvailable = com.huangder.lumibooks.edition.editionHasTileBookshelf &&
        com.huangder.lumibooks.edition.rememberTileBookshelfAvailable()
    val tileGate = com.huangder.lumibooks.edition.rememberTileBookshelfGate()
    // A saved tile layout shows as the grid where tiles are unavailable; the preference stays.
    val effectiveLayoutMode = BookshelfLayout.displayed(
        if (uiState.bookshelfLayoutModeLoaded) {
            uiState.bookshelfLayoutMode
        } else {
            initialLayoutMode ?: uiState.bookshelfLayoutMode
        },
        tilesAvailable
    )
    /** Tiles draw their own scrolling title and floating capsules: no fixed header, no blur band. */
    val tilesActive = effectiveLayoutMode == BookshelfLayout.Tiles
    val savedSelection = if (uiState.bookshelfLocationLoaded && uiState.bookshelfLayoutModeLoaded &&
        uiState.foldersLoaded && uiState.tagsLoaded
    ) remember(uiState.bookshelfLastFilter, uiState.bookshelfLastFolderId, uiState.bookshelfLayoutMode,
        uiState.folders, uiState.tags
    ) { uiState.savedBookshelfSelection() } else null
    var selectedFilter by rememberSaveable(stateSaver = BookshelfFilterSaver) {
        mutableStateOf(savedSelection?.filter ?: BookshelfFilter.All)
    }
    val changeLayout: (Int) -> Unit = { mode ->
        val commit = {
            if (mode == BookshelfLayout.CoverFlow) selectedFilter = BookshelfFilter.All
            viewModel.setBookshelfLayoutMode(mode)
        }
        if (mode == BookshelfLayout.CoverFlow && effectiveLayoutMode != mode && onEnterCoverFlow != null) {
            onEnterCoverFlow(commit)
        } else if (mode == BookshelfLayout.Tiles && effectiveLayoutMode != mode) {
            tileGate(commit)
        } else commit()
    }
    var currentFolderId by rememberSaveable {
        mutableStateOf(requestedFolderId?.takeIf { id -> uiState.folders.any { it.id == id } }
            ?: savedSelection?.folderId.takeIf { requestedFolderId == null })
    }
    var renderedFolderId by rememberSaveable { mutableStateOf(currentFolderId) }
    var folderNavigationForward by remember { mutableStateOf(true) }
    // The filter and folder last used survive leaving the bookshelf and restarting the app. They
    // are restored once, without a folder transition; afterwards every change is written back.
    var bookshelfLocationRestored by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(savedSelection, requestedFolderId) {
        val saved = savedSelection ?: return@LaunchedEffect
        if (bookshelfLocationRestored) return@LaunchedEffect
        if (selectedFilter == BookshelfFilter.All) {
            selectedFilter = saved.filter
        }
        if (currentFolderId == null) {
            currentFolderId = requestedFolderId?.takeIf { id -> uiState.folders.any { it.id == id } }
                ?: saved.folderId.takeIf { requestedFolderId == null }
            renderedFolderId = currentFolderId
        }
        bookshelfLocationRestored = true
    }
    LaunchedEffect(selectedFilter, bookshelfLocationRestored) {
        if (bookshelfLocationRestored) viewModel.saveBookshelfFilter(selectedFilter.encode())
    }
    LaunchedEffect(currentFolderId, bookshelfLocationRestored) {
        if (bookshelfLocationRestored) viewModel.saveBookshelfFolder(currentFolderId)
    }
    LaunchedEffect(currentFolderId, requestedFolderId) {
        onFolderOpenChange(currentFolderId != null || requestedFolderId != null)
        onCurrentFolderChange(requestedFolderId ?: currentFolderId)
    }
    val folderTransitionAlpha = remember { Animatable(1f) }
    val folderTransitionOffset = remember { Animatable(0f) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val contextMenuState = rememberBookContextMenuState()
    var coverFlowMenuVisible by remember { mutableStateOf(false) }
    val folderContextMenuState = rememberFolderContextMenuState()
    val eInkMode = LocalEInkMode.current
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInkMode
    val isMaterial3 = LocalUseMaterial3Theme.current
    val navigationInsets = LocalMainNavigationInsets.current
    val collectionBottomPadding = when {
        // The side rail frees the bottom edge; only the system bar remains.
        !navigationInsets.bottomBar ->
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding() + 24.dp
        // Every theme shares the floating tab capsule, so the bottom room no longer depends on it.
        else -> 24.dp
    } + navigationInsets.bottomAccessory
    val density = LocalDensity.current
    val mainTabBackground = LocalMainTabBackground.current
    val bookshelfContentBackdrop = rememberLayerBackdrop()
    val bookshelfBackdrop = if (mainTabBackground != null && isLiquidGlass) {
        rememberCombinedBackdrop(mainTabBackground.backdrop, bookshelfContentBackdrop)
    } else bookshelfContentBackdrop
    var bookshelfHeaderHeightPx by remember { mutableStateOf(0) }
    var isEditing by remember { mutableStateOf(false) }
    var categoriesPanelExpanded by remember { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf(emptySet<String>()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var deletingBookIds by remember { mutableStateOf(emptySet<String>()) }
    var booksPendingDeletion by remember { mutableStateOf(emptyList<Book>()) }
    var pendingDeleteMode by remember { mutableStateOf(BookDeleteMode.LOCAL_ONLY) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var expandedSearchBookId by remember { mutableStateOf<String?>(null) }
    var expandedListBookId by remember { mutableStateOf<String?>(null) }
    var expandedListFolderId by remember { mutableStateOf<String?>(null) }
    var searchLauncherBounds by remember { mutableStateOf(Rect.Zero) }
    var showBatchTagSheet by remember { mutableStateOf(false) }
    var showSyncStatusSheet by remember { mutableStateOf(false) }
    val webdavSyncStatus by viewModel.webdavSyncStatus.collectAsStateWithLifecycle()
    val dismissedSyncFailureAt by viewModel.dismissedSyncFailureAt.collectAsStateWithLifecycle()
    var metadataRepairBookIds by remember { mutableStateOf<Set<String>?>(null) }
    var showBatchMoveSheet by remember { mutableStateOf(false) }
    var moveTargetBook by remember { mutableStateOf<Book?>(null) }
    var pendingCrossStorageMove by remember { mutableStateOf<PendingCrossStorageBookMove?>(null) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var renameFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var deleteFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var relocateFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var folderCoverTarget by remember { mutableStateOf<LibraryFolder?>(null) }
    // Hidden library: pull past the top for the passcode panel; hiding sets the passcode first.
    val hiddenPullState = com.huangder.lumibooks.ui.privacy.rememberHiddenLibraryPullState()
    val shelfBounceState = remember { com.huangder.lumibooks.ui.animation.OverscrollBounceState() }
    val gateMotion = com.huangder.lumibooks.ui.privacy.rememberGateMotionState()
    var gateVisible by remember { mutableStateOf(false) }
    var gateAnchor by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    var booksAwaitingPasscode by remember { mutableStateOf(emptySet<String>()) }
    /** Books playing their exit animation before they move into the hidden library. */
    var hidingBookIds by remember { mutableStateOf(emptySet<String>()) }
    val hideScope = rememberCoroutineScope()
    val lockViewModel: com.huangder.lumibooks.ui.privacy.HiddenLibraryLockViewModel = hiltViewModel()
    // Hidden books leave with the same shrink-and-fade as deleted ones, then move to the vault.
    // Covers stay faded until the write lands, so they never flash back for a frame.
    val startHide: (Set<String>) -> Unit = { ids ->
        hidingBookIds = hidingBookIds + ids
        hideScope.launch {
            kotlinx.coroutines.delay(350)
            if (contextMenuState.selectedBook?.id in ids && contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
            }
            viewModel.setBooksHidden(ids, hidden = true) {
                hidingBookIds = hidingBookIds - ids
                selectedBookIds = selectedBookIds - ids
                if (selectedBookIds.isEmpty()) isEditing = false
            }
        }
    }
    val requestHideBooks: (Set<String>) -> Unit = { ids ->
        if (ids.isNotEmpty()) {
            if (lockViewModel.lockState.value.hasPasscode) {
                startHide(ids)
            } else {
                booksAwaitingPasscode = ids
                gateAnchor = null
                gateVisible = true
            }
        }
    }
    val motionEnabled = LocalMotionEnabled.current
    val liquidCollectionTopPadding = if (bookshelfHeaderHeightPx > 0) {
        with(density) { bookshelfHeaderHeightPx.toDp() } +
            if (effectiveLayoutMode == BookshelfLayout.CoverFlow && !isEditing) 2.dp else 12.dp
    } else if (isEditing) {
        116.dp
    } else {
        240.dp
    }

    val filterTabs = buildList {
        add(BookshelfFilterTab(BookshelfFilter.All, stringResource(R.string.filter_all)))
        add(BookshelfFilterTab(BookshelfFilter.EpubMobi, stringResource(R.string.filter_epub_mobi)))
        add(BookshelfFilterTab(BookshelfFilter.Pdf, stringResource(R.string.format_pdf)))
        add(BookshelfFilterTab(BookshelfFilter.Txt, stringResource(R.string.format_txt)))
        add(BookshelfFilterTab(BookshelfFilter.Markdown, stringResource(R.string.format_markdown)))
        add(BookshelfFilterTab(BookshelfFilter.Comic, stringResource(R.string.format_cbz)))
        add(BookshelfFilterTab(BookshelfFilter.Favorites, stringResource(R.string.filter_favorites)))
        uiState.tags.forEach { tag ->
            add(BookshelfFilterTab(BookshelfFilter.Tag(tag.id), tag.name))
        }
    }

    LaunchedEffect(uiState.tags, uiState.tagsLoaded) {
        // Before the tags load the list is empty; a restored tag filter must survive that.
        if (!uiState.tagsLoaded) return@LaunchedEffect
        val activeTagFilter = selectedFilter as? BookshelfFilter.Tag
        if (activeTagFilter != null && uiState.tags.none { it.id == activeTagFilter.tagId }) {
            selectedFilter = BookshelfFilter.All
        }
    }

    LaunchedEffect(uiState.folderMessage) {
        uiState.folderMessage?.let { message ->
            onMessage(message)
            viewModel.clearFolderMessage()
        }
    }

    LaunchedEffect(requestedFolderId, uiState.foldersLoaded, uiState.folders) {
        val requested = requestedFolderId ?: return@LaunchedEffect
        if (!uiState.foldersLoaded) return@LaunchedEffect
        if (uiState.folders.any { it.id == requested }) {
            folderNavigationForward = true
            currentFolderId = requested
        }
        onRequestedFolderConsumed()
    }

    LaunchedEffect(uiState.folders, uiState.foldersLoaded, currentFolderId) {
        // Before the folders load the list is empty; a restored folder must survive that.
        if (!uiState.foldersLoaded) return@LaunchedEffect
        if (currentFolderId != null && uiState.folders.none { it.id == currentFolderId }) {
            folderNavigationForward = false
            currentFolderId = null
        }
        if (expandedListFolderId != null && uiState.folders.none { it.id == expandedListFolderId }) {
            expandedListFolderId = null
        }
    }

    LaunchedEffect(uiState.books) {
        if (selectedBookIds.isNotEmpty()) {
            selectedBookIds = uiState.books.asSequence().map { it.id }
                .filter { it in selectedBookIds }.toSet()
        }
        expandedSearchBookId?.let { id ->
            if (uiState.books.none { it.id == id }) expandedSearchBookId = null
        }
        expandedListBookId?.let { id ->
            if (uiState.books.none { it.id == id }) expandedListBookId = null
        }
    }

    LaunchedEffect(deletingBookIds) {
        if (deletingBookIds.isNotEmpty()) {
            kotlinx.coroutines.delay(350)
            val deletesContextMenuTarget = contextMenuState.selectedBook?.id in deletingBookIds
            if (deletesContextMenuTarget && contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }
                    .first { it == ContextMenuPhase.Idle }
            }
            viewModel.deleteBooks(booksPendingDeletion, pendingDeleteMode)
            deletingBookIds = emptySet()
            booksPendingDeletion = emptyList()
            pendingDeleteMode = BookDeleteMode.LOCAL_ONLY
            selectedBookIds = emptySet()
            isEditing = false
        }
    }

    LaunchedEffect(isSearchActive) {
        if (!isSearchActive) {
            kotlinx.coroutines.delay(540)
            if (!isSearchActive) searchQuery = ""
        }
    }

    // 通知 NavGraph 隐藏/显示底部 TabBar
    // 编辑书本信息对话框状态
    var showEditDialog by remember { mutableStateOf(false) }
    var editingBook by remember { mutableStateOf<Book?>(null) }

    // 自定义封面：记录正在操作的书本
    var coverTargetBook by remember { mutableStateOf<Book?>(null) }
    var coverSourceBook by remember { mutableStateOf<Book?>(null) }
    var pendingContextMenuAction by remember { mutableStateOf<PendingBookMenuAction?>(null) }
    var pendingFolderMenuAction by remember { mutableStateOf<PendingFolderMenuAction?>(null) }
    val exportBooks = rememberBookExportAction()
    val exportSelectedBooks = { exportBooks(uiState.books.filter { it.id in selectedBookIds }) }

    // 删除动画：记录正在删除的书本 ID
    var tagTargetBook by remember { mutableStateOf<Book?>(null) }
    var showTagSheet by remember { mutableStateOf(false) }

    // 图片选择器（自定义封面）
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val book = coverTargetBook
        coverTargetBook = null
        if (uri != null && book != null) {
            viewModel.updateCustomCover(book, uri)
        }
    }
    val folderCoverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val folder = folderCoverTarget
        folderCoverTarget = null
        if (uri != null && folder != null) {
            viewModel.updateFolderCover(folder, uri)
        }
    }

    val launchCoverPicker: (Book) -> Unit = { book ->
        coverTargetBook = book
        runCatching { coverPickerLauncher.launch("image/*") }
            .onFailure { error ->
                coverTargetBook = null
                onMessage(error.message ?: "Unable to open the image picker")
            }
    }
    val launchFolderCoverPicker: (LibraryFolder) -> Unit = { folder ->
        folderCoverTarget = folder
        runCatching { folderCoverPickerLauncher.launch("image/*") }
            .onFailure { error ->
                folderCoverTarget = null
                onMessage(error.message ?: "Unable to open the image picker")
            }
    }

    val openBookNotes: (Book) -> Unit = { book ->
        runCatching {
            val intent = android.content.Intent(context, BookNotesActivity::class.java)
                .putExtra("bookId", book.id)
            context.startActivity(intent)
        }.onFailure { error ->
            onMessage(error.message ?: "Unable to open bookmarks and notes")
        }
    }

    LaunchedEffect(pendingContextMenuAction) {
        val pendingAction = pendingContextMenuAction ?: return@LaunchedEffect
        if (contextMenuState.phase != ContextMenuPhase.Idle) {
            snapshotFlow { contextMenuState.phase }
                .first { it == ContextMenuPhase.Idle }
        }

        val currentBook = uiState.books.firstOrNull { it.id == pendingAction.book.id }
        if (currentBook != null) {
            when (pendingAction.type) {
                PendingBookMenuActionType.Favorite ->
                    viewModel.updateBook(currentBook.copy(isFavorite = !currentBook.isFavorite))
                PendingBookMenuActionType.Pin ->
                    viewModel.updateBook(currentBook.copy(isPinned = !currentBook.isPinned))
                PendingBookMenuActionType.CustomCover -> coverSourceBook = currentBook
                PendingBookMenuActionType.RemoveCustomCover -> viewModel.removeCustomCover(currentBook)
                PendingBookMenuActionType.BookmarksNotes -> openBookNotes(currentBook)
                PendingBookMenuActionType.Export -> exportBooks(listOf(currentBook))
                PendingBookMenuActionType.Tags -> {
                    tagTargetBook = currentBook
                    showTagSheet = true
                }
                PendingBookMenuActionType.EditInfo -> {
                    editingBook = currentBook
                    showEditDialog = true
                }
                PendingBookMenuActionType.BookDetails ->
                    BookDetailsActivity.start(context, currentBook.id)
                PendingBookMenuActionType.ToggleReadStatus ->
                    viewModel.updateBook(currentBook.toggleReadStatus())
                PendingBookMenuActionType.MoveToFolder -> moveTargetBook = currentBook
                PendingBookMenuActionType.Hide -> requestHideBooks(setOf(currentBook.id))
                PendingBookMenuActionType.Archive -> viewModel.archiveBook(currentBook.id)
                PendingBookMenuActionType.WantToRead -> viewModel.toggleWantToRead(currentBook)
            }
        }
        pendingContextMenuAction = null
    }

    LaunchedEffect(pendingFolderMenuAction) {
        val pendingAction = pendingFolderMenuAction ?: return@LaunchedEffect
        if (folderContextMenuState.phase != ContextMenuPhase.Idle) {
            snapshotFlow { folderContextMenuState.phase }
                .first { it == ContextMenuPhase.Idle }
        }
        val currentFolder = uiState.folders.firstOrNull { it.id == pendingAction.folder.id }
        if (currentFolder != null) {
            when (pendingAction.type) {
                PendingFolderMenuActionType.Rename -> renameFolder = currentFolder
                PendingFolderMenuActionType.SetCover -> launchFolderCoverPicker(currentFolder)
                PendingFolderMenuActionType.RemoveCover -> viewModel.removeFolderCover(currentFolder)
                PendingFolderMenuActionType.Move -> relocateFolder = currentFolder
                PendingFolderMenuActionType.Delete -> deleteFolder = currentFolder
            }
        }
        pendingFolderMenuAction = null
    }

    val selection = BookshelfSelection(renderedFolderId, selectedFilter)
    LaunchedEffect(selection, bookshelfLocationRestored) {
        if (bookshelfLocationRestored) viewModel.setBookshelfSelection(selection)
    }
    val preparedListing by viewModel.preparedBookshelf.collectAsStateWithLifecycle()
    val emptyListing = remember { BookshelfListing() }
    // Never show an older snapshot after books have moved into the hidden library.
    val visibleListing = preparedListing?.takeIf {
        it.hiddenBooks == uiState.hiddenBooks && it.selection.folderId == renderedFolderId &&
            (bookshelfLocationRestored || it.selection == selection)
    }
    val listing = visibleListing?.listing ?: emptyListing
    val listingReady = visibleListing?.selection == selection
    LaunchedEffect(currentFolderId, motionEnabled, eInkMode) {
        if (currentFolderId == renderedFolderId) return@LaunchedEffect
        if (eInkMode) {
            renderedFolderId = currentFolderId
            folderTransitionAlpha.snapTo(1f)
            folderTransitionOffset.snapTo(0f)
            return@LaunchedEffect
        }
        if (!motionEnabled) {
            folderTransitionOffset.snapTo(0f)
            folderTransitionAlpha.animateTo(0f, tween(70, easing = AppEasing.Standard))
            renderedFolderId = currentFolderId
            snapshotFlow { preparedListing?.selection == BookshelfSelection(renderedFolderId, selectedFilter) }.first { it }
            folderTransitionAlpha.snapTo(0f)
            folderTransitionAlpha.animateTo(1f, tween(90, easing = AppEasing.Standard))
            return@LaunchedEffect
        }
        val direction = if (folderNavigationForward) -1f else 1f
        coroutineScope {
            launch { folderTransitionAlpha.animateTo(0f, tween(160, easing = AppEasing.Accelerate)) }
            launch { folderTransitionOffset.animateTo(32f * direction, tween(180, easing = AppEasing.Accelerate)) }
        }
        renderedFolderId = currentFolderId
        snapshotFlow { preparedListing?.selection == BookshelfSelection(renderedFolderId, selectedFilter) }.first { it }
        folderTransitionAlpha.snapTo(0f)
        folderTransitionOffset.snapTo(-32f * direction)
        coroutineScope {
            launch { folderTransitionAlpha.animateTo(1f, tween(220, easing = AppEasing.Decelerate)) }
            launch { folderTransitionOffset.animateTo(0f, tween(240, easing = AppEasing.Smooth)) }
        }
    }

    val filteredBooks = listing.books
    val visibleFolders = listing.folders
    val currentPath = listing.path
    val allFolderCounts = listing.totalFolderCounts
    val displayedFolderCounts = listing.folderCounts
    val displayedFolderFinishedCounts = listing.finishedFolderCounts
    val finishedBookCount = listing.finishedBookCount
    val folderPreviewBooks = listing.folderPreviews
    val tagIdsByBook = listing.tagIdsByBook
    val tagNamesByBook = listing.tagNamesByBook
    val spinePoses = remember(uiState.spinePoses) {
        uiState.spinePoses.mapNotNull { (id, stored) ->
            com.huangder.lumibooks.ui.bookshelf.spine.SpinePose.fromStorageKey(stored)?.let { id to it }
        }.toMap()
    }

    val openFolder: (LibraryFolder) -> Unit = { folder ->
        isEditing = false
        selectedBookIds = emptySet()
        expandedListBookId = null
        expandedListFolderId = null
        folderNavigationForward = true
        currentFolderId = folder.id
    }
    val menuHost = LocalLiquidGlassMenuHost.current
    val categoriesPanelSurfaceColor = AppColors.WindowBg
    val showBookshelfCategoriesPanel: (Rect) -> Unit = { bounds ->
        if (categoriesPanelExpanded) {
            menuHost?.dismiss()
        } else if (menuHost != null) {
            categoriesPanelExpanded = true
            menuHost.show(
                LiquidGlassMenuSpec(
                    anchorBounds = bounds,
                    width = 1000.dp,
                    items = emptyList(),
                    forceSolid = true,
                    fadeOnlyPanel = true,
                    surfaceColor = categoriesPanelSurfaceColor,
                    onDismiss = { categoriesPanelExpanded = false },
                    content = { _, select ->
                        BookshelfCategoriesMenuContent(
                            viewModel = viewModel,
                            onDismiss = { menuHost.dismiss() },
                            onTargetSelected = { target ->
                                context.startActivity(
                                    BookshelfCategoryBooksActivity.createIntent(context, target)
                                )
                            },
                            onFolderSelected = { folder -> select { openFolder(folder) } }
                        )
                    }
                )
            )
        }
    }
    val navigateToFolder: (String?) -> Unit = { folderId ->
        isEditing = false
        selectedBookIds = emptySet()
        expandedListBookId = null
        expandedListFolderId = null
        folderNavigationForward = folderPath(uiState.folders, folderId).size >
            folderPath(uiState.folders, currentFolderId).size
        currentFolderId = folderId
    }

    ConfigurableBackHandler(enabled = currentFolderId != null || isEditing) {
        if (isEditing) {
            isEditing = false
            selectedBookIds = emptySet()
        } else {
            val parentId = folderPath(uiState.folders, currentFolderId).lastOrNull()?.parentId
            folderNavigationForward = false
            currentFolderId = parentId
        }
    }

    LaunchedEffect(effectiveLayoutMode, selectedFilter) {
        expandedListBookId = null
        expandedListFolderId = null
        if (contextMenuState.phase != ContextMenuPhase.Idle) contextMenuState.dismiss()
        if (folderContextMenuState.phase != ContextMenuPhase.Idle) folderContextMenuState.dismiss()
    }

    val toggleBookSelection: (Book) -> Unit = { book ->
        selectedBookIds = if (book.id in selectedBookIds) {
            selectedBookIds - book.id
        } else {
            selectedBookIds + book.id
        }
    }
    val toggleSelectAll: () -> Unit = {
        selectedBookIds = if (filteredBooks.all { it.id in selectedBookIds }) {
            emptySet()
        } else {
            filteredBooks.mapTo(linkedSetOf()) { it.id }
        }
    }
    val editBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        editingBook = book
        showEditDialog = true
    }
    val openDetailsFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        BookDetailsActivity.start(context, book.id)
    }
    val moveBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        moveTargetBook = book
    }
    val deleteBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        booksPendingDeletion = listOf(book)
        showBatchDeleteConfirm = true
    }
    val chooseCoverFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        coverSourceBook = book
    }
    val removeCoverFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        viewModel.removeCustomCover(book)
    }
    val editTagsFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        tagTargetBook = book
        showTagSheet = true
    }
    val openNotesFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        openBookNotes(book)
    }
    val exportBookFromList: (Book) -> Unit = { book ->
        expandedListBookId = null
        exportBooks(listOf(book))
    }
    val renameFolderFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        renameFolder = folder
    }
    val deleteFolderFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        deleteFolder = folder
    }
    val setFolderCoverFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        launchFolderCoverPicker(folder)
    }
    val removeFolderCoverFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        viewModel.removeFolderCover(folder)
    }
    val moveFolderFromList: (LibraryFolder) -> Unit = { folder ->
        expandedListFolderId = null
        relocateFolder = folder
    }

    fun completeBookMove(request: PendingCrossStorageBookMove, allowCrossStorageMove: Boolean) {
        viewModel.moveBooksToFolder(
            bookIds = request.bookIds,
            targetFolderId = request.targetFolderId,
            allowCrossStorageMove = allowCrossStorageMove
        ) { success ->
            if (!success) return@moveBooksToFolder
            if (request.isBatch) {
                showBatchMoveSheet = false
                selectedBookIds = emptySet()
                isEditing = false
            } else {
                moveTargetBook = null
            }
            onMessage(context.getString(R.string.folder_move_success, request.bookIds.size, request.targetName))
        }
    }

    fun requestBookMove(bookIds: Set<String>, targetFolderId: String?, isBatch: Boolean) {
        val targetName = targetFolderId
            ?.let { id -> uiState.folders.firstOrNull { it.id == id }?.name }
            ?: context.getString(R.string.library_root)
        val request = PendingCrossStorageBookMove(bookIds, targetFolderId, isBatch, targetName)
        if (viewModel.requiresCrossStorageMoveConfirmation(bookIds, targetFolderId)) {
            pendingCrossStorageMove = request
        } else {
            completeBookMove(request, allowCrossStorageMove = false)
        }
    }

    val searchBlurProgress by animateFloatAsState(
        targetValue = if (isSearchActive && !eInkMode) 1f else 0f,
        animationSpec = if (eInkMode) snap() else tween(if (isSearchActive) 210 else 230),
        label = "bookshelfSearchBlur"
    )
    // Both follow running animations. They are read only where they are drawn (and forwarded to
    // the navigation host from a snapshot flow), so a menu or search animation no longer
    // recomposes this whole screen on every frame.
    val overlayProgress: () -> Float = {
        if (eInkMode) {
            0f
        } else {
            maxOf(
                contextMenuState.scrimAlpha.value,
                folderContextMenuState.scrimAlpha.value,
                searchBlurProgress,
                gateMotion.presence
            )
        }
    }
    val reduceTransparency = LocalReduceTransparency.current
    val contentBlurRadius: () -> Float = {
        if (eInkMode) {
            0f
        } else {
            maxOf(
                if (reduceTransparency) 0f else 20f * contextMenuState.scrimAlpha.value,
                if (reduceTransparency) 0f else 20f * folderContextMenuState.scrimAlpha.value,
                if (tilesActive) 0f else with(density) { 34.dp.toPx() } * searchBlurProgress,
                if (reduceTransparency) 0f else with(density) { 28.dp.toPx() } * gateMotion.presence
            )
        }
    }
    val contentBlur = remember { com.huangder.lumibooks.ui.animation.QuantizedBlur() }
    val headerBlur = remember { com.huangder.lumibooks.ui.animation.QuantizedBlur() }
    val latestOverlayProgress = rememberUpdatedState(overlayProgress)
    val latestOverlayProgressChange = rememberUpdatedState(onOverlayProgressChange)
    LaunchedEffect(Unit) {
        snapshotFlow { latestOverlayProgress.value() }
            .collect { latestOverlayProgressChange.value(it) }
    }
    val hiddenPullEnabled = !isEditing && !isSearchActive && !gateVisible && !coverFlowMenuVisible &&
        contextMenuState.phase == ContextMenuPhase.Idle &&
        folderContextMenuState.phase == ContextMenuPhase.Idle
    val captureShelfVerticalDrag = hiddenPullEnabled &&
        (effectiveLayoutMode == BookshelfLayout.Spine || effectiveLayoutMode == BookshelfLayout.CoverFlow)
    val onShelfPullRelease: (Float) -> Unit = { offset ->
        if (hiddenPullEnabled && hiddenPullState.release(offset)) {
            gateAnchor = hiddenPullState.anchorAt(offset)
            booksAwaitingPasscode = emptySet()
            gateVisible = true
        }
    }
    // Read the phases during composition so changes invalidate this screen and the
    // navigation host can reliably restore the bottom bar after dismissal completes.
    val contextMenuVisible =
        coverFlowMenuVisible || contextMenuState.phase != ContextMenuPhase.Idle ||
            folderContextMenuState.phase != ContextMenuPhase.Idle
    SideEffect {
        onSearchActiveChange(isSearchActive && !eInkMode)
        onContextMenuVisibleChange(contextMenuVisible)
    }
    DisposableEffect(Unit) {
        onDispose {
            onOverlayProgressChange(0f)
            onSearchActiveChange(false)
            onContextMenuVisibleChange(false)
        }
    }

    val tileMenuOptions = if (com.huangder.lumibooks.edition.editionHasTileBookshelf) {
        BookshelfTileMenuOptions(
            showLayout = true,
            extraItems = if (tilesActive) com.huangder.lumibooks.edition.rememberTileBookshelfMenuItems() else emptyList()
        )
    } else null
    val toggleTileMoreMenu = rememberBookshelfMoreMenu(
        layoutMode = effectiveLayoutMode,
        isSyncing = uiState.isWebdavSyncing,
        onSyncClick = { viewModel.syncWebdavNow() },
        onRefreshClick = onRefreshAuthorizedDirectories,
        onLayoutModeChange = changeLayout,
        onCreateFolder = { showCreateFolderDialog = true },
        onAddBook = { onAddBook(renderedFolderId) },
        onEdit = {
            isEditing = true
            expandedListBookId = null
            expandedListFolderId = null
        },
        sortBy = uiState.sortBy,
        onSortByChange = viewModel::setSortBy,
        onSyncStatusClick = { showSyncStatusSheet = true },
        tileOptions = tileMenuOptions,
        width = 220.dp
    )
    val selectedFilterLabel = filterTabs.firstOrNull { it.filter == selectedFilter }?.label
        ?: stringResource(R.string.filter_all)
    val tileChrome = if (!tilesActive) null else com.huangder.lumibooks.ui.bookshelf.tiles.TileShelfChrome(
        libraryBookCount = uiState.books.size,
        libraryFinishedBookCount = finishedBookCount,
        folderPath = currentPath,
        onNavigateToFolder = navigateToFolder,
        filterLabel = selectedFilterLabel,
        filterActive = selectedFilter != BookshelfFilter.All,
        onBrowseFilters = { bounds -> showBookshelfCategoriesPanel(bounds) },
        onSearch = {
            isEditing = false
            selectedBookIds = emptySet()
            expandedSearchBookId = null
            isSearchActive = true
        },
        onMoreMenu = toggleTileMoreMenu,
        isSyncing = uiState.isWebdavSyncing,
        syncAttention = (webdavSyncStatus as? com.huangder.lumibooks.data.sync.WebdavSyncStatus.Failed)
            ?.let { it.finishedAt != dismissedSyncFailureAt } == true,
        selectedCount = selectedBookIds.size,
        onEditToggle = {
            isEditing = !isEditing
            expandedListBookId = null
            expandedListFolderId = null
            if (!isEditing) selectedBookIds = emptySet()
        },
        onSelectAll = toggleSelectAll,
        onMoveSelected = { showBatchMoveSheet = true },
        onTagSelected = { showBatchTagSheet = true },
        onDeleteSelected = {
            booksPendingDeletion = uiState.books.filter { it.id in selectedBookIds }
            showBatchDeleteConfirm = true
        },
        onHideSelected = { requestHideBooks(selectedBookIds) },
        onExportSelected = exportSelectedBooks,
        onRepairMetadata = { metadataRepairBookIds = selectedBookIds.toSet() },
        syncBanner = {
            WebdavSyncBanner(
                status = webdavSyncStatus,
                dismissedFailureAt = dismissedSyncFailureAt,
                onDismissFailure = viewModel::dismissSyncFailure,
                onOpenStatus = { showSyncStatusSheet = true }
            )
        }
    )
    val pageBackground = if (mainTabBackground == null) Modifier.background(AppColors.PageBg) else Modifier
    val startupPlacement = if (onStartupContentPlaced != null && !uiState.isLoading &&
        bookshelfLocationRestored && listingReady &&
        (uiState.foldersLoaded || uiState.error != null)
    ) Modifier.onGloballyPositioned { onStartupContentPlaced() } else Modifier
    ProvideLiquidGlassBackdrop(bookshelfBackdrop.takeIf { isLiquidGlass }) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(pageBackground)
            .then(startupPlacement)
            .semantics { testTagsAsResourceId = true }
            .testTag(BOOKSHELF_SCREEN_TAG)
    ) {
        // ── 内容层（高斯模糊） ──
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isLiquidGlass) Modifier.layerBackdrop(bookshelfContentBackdrop) else Modifier
                )
                .graphicsLayer { renderEffect = contentBlur.at(contentBlurRadius()) }
                .then(pageBackground)
        ) {
            if (mainTabBackground == null) {
                val glowAccent = AppColors.Accent
                com.huangder.lumibooks.ui.components.AmbientGlow(
                    remember(glowAccent) { listOf(glowAccent, glowAccent.shiftHue(32f), glowAccent.shiftHue(-28f)) },
                    intensity = .55f, height = 360.dp)
            }
            if (isLiquidGlass) {
                OverscrollBounce(
                    modifier = Modifier.fillMaxSize(),
                    state = shelfBounceState,
                    captureVerticalDrag = captureShelfVerticalDrag,
                    translateContent = effectiveLayoutMode != BookshelfLayout.CoverFlow,
                    onTopPullRelease = onShelfPullRelease,
                    onTopPullDrag = { offset, delta -> hiddenPullState.onDrag(offset, delta) }
                ) {
                    BookshelfCollection(
                        layoutMode = effectiveLayoutMode,
                        coverFlowStateKey = "${renderedFolderId.orEmpty()}:$selectedFilter",
                        coverFlowEnabled = !isSearchActive && folderContextMenuState.phase == ContextMenuPhase.Idle,
                        onCoverFlowMenuVisibleChange = { coverFlowMenuVisible = it },
                        books = filteredBooks,
                        folders = visibleFolders,
                        folderBookCounts = displayedFolderCounts,
                        folderFinishedBookCounts = displayedFolderFinishedCounts,
                        folderPreviewBooks = folderPreviewBooks,
                        tagNamesByBook = tagNamesByBook,
                        isLoading = uiState.isLoading || visibleListing == null,
                        deletingBookIds = deletingBookIds + hidingBookIds,
                        isEditing = isEditing,
                        selectedBookIds = selectedBookIds,
                        contextMenuState = contextMenuState,
                        folderContextMenuState = folderContextMenuState,
                        syncedBookIds = uiState.syncedBookIds,
                        downloadStates = uiState.downloadStates,
                        expandedListBookId = expandedListBookId,
                        expandedListFolderId = expandedListFolderId,
                        topPadding = liquidCollectionTopPadding,
                        bottomPadding = if (navigationInsets.bottomBar) {
                            120.dp + navigationInsets.bottomAccessory
                        } else {
                            collectionBottomPadding
                        },
                        onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onSelectionToggle = toggleBookSelection,
                        onExpandedBookChange = {
                            expandedListFolderId = null
                            expandedListBookId = it
                        },
                        onExpandedFolderChange = {
                            expandedListBookId = null
                            expandedListFolderId = it
                        },
                        onBookClick = { book, bounds ->
                            when (effectiveLayoutMode) {
                                BookshelfLayout.CoverFlow -> (onNavigateToReaderCoverFlow ?: onNavigateToReader)(book, bounds)
                                BookshelfLayout.Spine -> (onNavigateToReaderZoom ?: onNavigateToReader)(book, bounds)
                                BookshelfLayout.Tiles -> (onNavigateToReaderTurnstile ?: onNavigateToReader)(book, bounds)
                                else -> onNavigateToReader(book, bounds)
                            }
                        },
                        spineSceneKey = renderedFolderId.orEmpty(),
                        spineSharpCovers = uiState.spineSharpCovers,
                        onReorder = if (isSearchActive) null else viewModel::reorderBooks,
                        spineSavedOrder = uiState.bookshelfCustomOrder?.let {
                            if (uiState.sortBy == SortBy.CUSTOM) it else emptyList()
                        },
                        spineItemRows = if (uiState.sortBy == SortBy.CUSTOM) {
                            uiState.spineRowsByScene[renderedFolderId.orEmpty()].orEmpty()
                        } else emptyMap(),
                        onSpineArrange = if (isSearchActive) null else { arrangement ->
                            viewModel.reorderSpines(renderedFolderId.orEmpty(), arrangement)
                        },
                        spineStacked = if (uiState.sortBy == SortBy.CUSTOM) {
                            uiState.spineStackedByScene[renderedFolderId.orEmpty()].orEmpty()
                        } else emptySet(),
                        spinePoses = spinePoses,
                        onSpinePoseChange = { id, pose -> viewModel.setSpinePose(id, pose?.storageKey) },
                        onFolderClick = openFolder,
                        onFolderRename = renameFolderFromList,
                        onFolderDelete = deleteFolderFromList,
                        onFolderSetCover = setFolderCoverFromList,
                        onFolderRemoveCover = removeFolderCoverFromList,
                        onFolderMove = moveFolderFromList,
                        onAddBook = { onAddBook(renderedFolderId) },
                        onEditInfo = editBookFromList,
                        onBookDetails = openDetailsFromList,
                        onMoveToFolder = moveBookFromList,
                        onDelete = deleteBookFromList,
                        onFavorite = { book -> viewModel.updateBook(book.copy(isFavorite = !book.isFavorite)) },
                        onCustomCover = chooseCoverFromList,
                        onRemoveCustomCover = removeCoverFromList,
                        onTags = editTagsFromList,
                        onBookmarksNotes = openNotesFromList,
                        onExportBook = exportBookFromList,
                        onToggleHidden = { book -> requestHideBooks(setOf(book.id)) },
                        onArchive = { book -> viewModel.archiveBook(book.id) },
                        onToggleReadStatus = { book -> viewModel.updateBook(book.toggleReadStatus()) },
                        tileChrome = tileChrome,
                        modifier = Modifier
                            // Before widthIn, so the capped shelf centers beside the side rail.
                            .padding(start = navigationInsets.start)
                            .widthIn(max = 1000.dp)
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = folderTransitionAlpha.value
                                translationY = folderTransitionOffset.value.dp.toPx()
                            }
                            .align(Alignment.TopCenter)
                    )
                }
            } else {
            OverscrollBounce(
                modifier = Modifier.fillMaxSize(),
                state = shelfBounceState,
                captureVerticalDrag = captureShelfVerticalDrag,
                translateContent = effectiveLayoutMode != BookshelfLayout.CoverFlow,
                onTopPullRelease = onShelfPullRelease,
                onTopPullDrag = { offset, delta -> hiddenPullState.onDrag(offset, delta) }
            ) {
                Column(
                    modifier = Modifier
                        .padding(start = navigationInsets.start)
                        .widthIn(max = 1000.dp)
                        .fillMaxSize()
                        .align(Alignment.TopCenter)
                ) {
                    if (!tilesActive) BookshelfCapsuleHeader(
                        filterTabs = filterTabs,
                        selectedFilter = selectedFilter,
                        isEditing = isEditing,
                        selectedCount = selectedBookIds.size,
                        libraryBookCount = uiState.books.size,
                        libraryFinishedBookCount = finishedBookCount,
                        onFilterSelected = { selectedFilter = it },
                        onEditToggle = {
                            isEditing = !isEditing
                            expandedListBookId = null
                            expandedListFolderId = null
                            if (!isEditing) selectedBookIds = emptySet()
                        },
                        onDeleteSelected = {
                            booksPendingDeletion = uiState.books.filter { it.id in selectedBookIds }
                            showBatchDeleteConfirm = true
                        },
                        onTagSelected = { showBatchTagSheet = true },
                        onMoveSelected = { showBatchMoveSheet = true },
                        onHideSelected = { requestHideBooks(selectedBookIds) },
                        onRepairMetadata = { metadataRepairBookIds = selectedBookIds.toSet() },
                        onExportSelected = exportSelectedBooks,
                        folderPath = currentPath,
                        onNavigateToFolder = navigateToFolder,
                        onCreateFolder = { showCreateFolderDialog = true },
                        onBrowseFilters = { bounds ->
                            showBookshelfCategoriesPanel(bounds)
                        },
                        onSearchClick = {
                            isEditing = false
                            selectedBookIds = emptySet()
                            expandedSearchBookId = null
                            isSearchActive = true
                        },
                        onSyncClick = { viewModel.syncWebdavNow() },
                        onSyncStatusClick = { showSyncStatusSheet = true },
                        syncBanner = {
                            WebdavSyncBanner(
                                status = webdavSyncStatus,
                                dismissedFailureAt = dismissedSyncFailureAt,
                                onDismissFailure = viewModel::dismissSyncFailure,
                                onOpenStatus = { showSyncStatusSheet = true }
                            )
                        },
                        onRefreshClick = onRefreshAuthorizedDirectories,
                        layoutMode = effectiveLayoutMode,
                        isWebdavSyncing = uiState.isWebdavSyncing,
                        onSelectAll = toggleSelectAll,
                        onLayoutModeChange = changeLayout,
                        spineSharpCovers = uiState.spineSharpCovers,
                        onSpineSharpCoversChange = viewModel::setSpineSharpCovers,
                        tileMenuOptions = tileMenuOptions,
                        sortBy = uiState.sortBy,
                        onSortByChange = viewModel::setSortBy,
                        onAddBook = { onAddBook(renderedFolderId) },
                        onCoverFlowAddBook = { onAddBook(renderedFolderId) },
                        onSearchBoundsChanged = { searchLauncherBounds = it }
                    )

                    // ── 书架网格 ──
                    BookshelfCollection(
                        layoutMode = effectiveLayoutMode,
                        coverFlowStateKey = "${renderedFolderId.orEmpty()}:$selectedFilter",
                        coverFlowEnabled = !isSearchActive && folderContextMenuState.phase == ContextMenuPhase.Idle,
                        onCoverFlowMenuVisibleChange = { coverFlowMenuVisible = it },
                        books = filteredBooks,
                        folders = visibleFolders,
                        folderBookCounts = displayedFolderCounts,
                        folderFinishedBookCounts = displayedFolderFinishedCounts,
                        folderPreviewBooks = folderPreviewBooks,
                        tagNamesByBook = tagNamesByBook,
                        isLoading = uiState.isLoading || visibleListing == null,
                        deletingBookIds = deletingBookIds + hidingBookIds,
                        isEditing = isEditing,
                        selectedBookIds = selectedBookIds,
                        contextMenuState = contextMenuState,
                        folderContextMenuState = folderContextMenuState,
                        syncedBookIds = uiState.syncedBookIds,
                        downloadStates = uiState.downloadStates,
                        expandedListBookId = expandedListBookId,
                        expandedListFolderId = expandedListFolderId,
                        topPadding = if (isEditing) 12.dp else 0.dp,
                        bottomPadding = collectionBottomPadding,
                        onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                        onSelectionToggle = toggleBookSelection,
                        onExpandedBookChange = {
                            expandedListFolderId = null
                            expandedListBookId = it
                        },
                        onExpandedFolderChange = {
                            expandedListBookId = null
                            expandedListFolderId = it
                        },
                        onBookClick = { book, bounds ->
                            when (effectiveLayoutMode) {
                                BookshelfLayout.CoverFlow -> (onNavigateToReaderCoverFlow ?: onNavigateToReader)(book, bounds)
                                BookshelfLayout.Spine -> (onNavigateToReaderZoom ?: onNavigateToReader)(book, bounds)
                                BookshelfLayout.Tiles -> (onNavigateToReaderTurnstile ?: onNavigateToReader)(book, bounds)
                                else -> onNavigateToReader(book, bounds)
                            }
                        },
                        spineSceneKey = renderedFolderId.orEmpty(),
                        spineSharpCovers = uiState.spineSharpCovers,
                        onReorder = if (isSearchActive) null else viewModel::reorderBooks,
                        spineSavedOrder = uiState.bookshelfCustomOrder?.let {
                            if (uiState.sortBy == SortBy.CUSTOM) it else emptyList()
                        },
                        spineItemRows = if (uiState.sortBy == SortBy.CUSTOM) {
                            uiState.spineRowsByScene[renderedFolderId.orEmpty()].orEmpty()
                        } else emptyMap(),
                        onSpineArrange = if (isSearchActive) null else { arrangement ->
                            viewModel.reorderSpines(renderedFolderId.orEmpty(), arrangement)
                        },
                        spineStacked = if (uiState.sortBy == SortBy.CUSTOM) {
                            uiState.spineStackedByScene[renderedFolderId.orEmpty()].orEmpty()
                        } else emptySet(),
                        spinePoses = spinePoses,
                        onSpinePoseChange = { id, pose -> viewModel.setSpinePose(id, pose?.storageKey) },
                        onFolderClick = openFolder,
                        onFolderRename = renameFolderFromList,
                        onFolderDelete = deleteFolderFromList,
                        onFolderSetCover = setFolderCoverFromList,
                        onFolderRemoveCover = removeFolderCoverFromList,
                        onFolderMove = moveFolderFromList,
                        onAddBook = { onAddBook(renderedFolderId) },
                        onEditInfo = editBookFromList,
                        onBookDetails = openDetailsFromList,
                        onMoveToFolder = moveBookFromList,
                        onDelete = deleteBookFromList,
                        onFavorite = { book -> viewModel.updateBook(book.copy(isFavorite = !book.isFavorite)) },
                        onCustomCover = chooseCoverFromList,
                        onRemoveCustomCover = removeCoverFromList,
                        onTags = editTagsFromList,
                        onBookmarksNotes = openNotesFromList,
                        onExportBook = exportBookFromList,
                        onToggleHidden = { book -> requestHideBooks(setOf(book.id)) },
                        onArchive = { book -> viewModel.archiveBook(book.id) },
                        onToggleReadStatus = { book -> viewModel.updateBook(book.toggleReadStatus()) },
                        tileChrome = tileChrome,
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                alpha = folderTransitionAlpha.value
                                translationY = folderTransitionOffset.value.dp.toPx()
                            }
                    )
                } // Column 结束
            } // OverscrollBounce 结束
        } // 内容层 Box 结束（renderEffect 模糊作用于此）

            // Lock revealed in the gap that opens above the pulled content. Glass keeps the
            // header fixed, so the gap starts under it; otherwise the whole page moves down.
            val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
            val glassHeaderBottom = with(density) { bookshelfHeaderHeightPx.toDp() }
            com.huangder.lumibooks.ui.privacy.HiddenLibraryPullIndicator(
                bounceState = shelfBounceState,
                pullState = hiddenPullState,
                enabled = hiddenPullEnabled,
                gapTop = if (isLiquidGlass) glassHeaderBottom else 0.dp,
                restingGap = if (isLiquidGlass) (liquidCollectionTopPadding - glassHeaderBottom).coerceAtLeast(0.dp) else 0.dp,
                minCenter = if (isLiquidGlass) glassHeaderBottom + 22.dp else statusBarTop + 22.dp,
                // Center over the shelf, which sits beside the side rail.
                modifier = Modifier.align(Alignment.TopCenter).padding(start = navigationInsets.start).zIndex(1f)
            )
        // ── 长按上下文菜单覆盖层（在内容层之外，不被模糊） ──
        }

        if (tilesActive) {
            // A plain fade under the status bar keeps its icons legible over the tiles. It sits
            // outside the pull-down bounce, so pulling the shelf does not drag a band of it along.
            // PageBg is transparent over a background; follow the background's own colour.
            val fadeColor = AppColors.ChromeTint
            val eInkFade = LocalEInkMode.current
            val statusFadeHeight = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding() + 8.dp
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(statusFadeHeight)
                    .drawBehind {
                        if (eInkFade) {
                            drawRect(fadeColor)
                        } else {
                            drawRect(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(fadeColor.copy(alpha = 0.85f), fadeColor.copy(alpha = 0f))
                                )
                            )
                        }
                    }
            )
            val dimColor = AppColors.WindowBg
            Box(
                Modifier
                    .matchParentSize()
                    .drawBehind {
                        val alpha = 0.6f * searchBlurProgress
                        if (alpha > 0.001f) drawRect(dimColor.copy(alpha = alpha))
                    }
            )
        }

        if (visibleListing == null && uiState.error == null &&
            effectiveLayoutMode != BookshelfLayout.CoverFlow
        ) {
            DeferredLoadingIndicator(Modifier.align(Alignment.Center))
        }

        if (isLiquidGlass && !tilesActive) {
            val controlsBackdrop = if (effectiveLayoutMode == BookshelfLayout.CoverFlow) {
                bookshelfBackdrop
            } else {
                val topBlurBackdrop = rememberLayerBackdrop()
                val blurHeight = if (bookshelfHeaderHeightPx > 0) {
                    with(density) { bookshelfHeaderHeightPx.toDp() } - 10.dp
                } else {
                    154.dp
                }
                val sampleHeaderBlur = !reduceTransparency && LocalLiquidGlassSamplingQuality.current.scale < 1f
                StatusGradientOverlay(
                    backdrop = bookshelfBackdrop,
                    exportedBackdrop = topBlurBackdrop,
                    height = blurHeight,
                    blurRadius = 38.dp,
                    solidFraction = 0.68f,
                    sampleBlurOverLiveContent = sampleHeaderBlur,
                    // The full-width blur band would carry a copy of the glow across the swipe.
                    visibility = mainTabBackground?.let { background ->
                        { if (background.isTransitioning()) 0f else 1f }
                    },
                )
                if (sampleHeaderBlur || mainTabBackground != null) {
                    rememberCombinedBackdrop(bookshelfBackdrop, topBlurBackdrop)
                } else {
                    topBlurBackdrop
                }
            }
            ProvideLiquidGlassBackdrop(controlsBackdrop) {
                BookshelfCapsuleHeader(
                    filterTabs = filterTabs,
                    selectedFilter = selectedFilter,
                    isEditing = isEditing,
                    selectedCount = selectedBookIds.size,
                    libraryBookCount = uiState.books.size,
                    libraryFinishedBookCount = finishedBookCount,
                    onFilterSelected = { selectedFilter = it },
                    onEditToggle = {
                        isEditing = !isEditing
                        expandedListBookId = null
                        expandedListFolderId = null
                        if (!isEditing) selectedBookIds = emptySet()
                    },
                    onDeleteSelected = {
                        booksPendingDeletion = uiState.books.filter { it.id in selectedBookIds }
                        showBatchDeleteConfirm = true
                    },
                    onTagSelected = { showBatchTagSheet = true },
                    onMoveSelected = { showBatchMoveSheet = true },
                    onHideSelected = { requestHideBooks(selectedBookIds) },
                    onRepairMetadata = { metadataRepairBookIds = selectedBookIds.toSet() },
                    onExportSelected = exportSelectedBooks,
                    folderPath = currentPath,
                    onNavigateToFolder = navigateToFolder,
                    onCreateFolder = { showCreateFolderDialog = true },
                    onBrowseFilters = { bounds ->
                        showBookshelfCategoriesPanel(bounds)
                    },
                    onSearchClick = {
                        isEditing = false
                        selectedBookIds = emptySet()
                        expandedSearchBookId = null
                        isSearchActive = true
                    },
                    onSyncClick = { viewModel.syncWebdavNow() },
                    onSyncStatusClick = { showSyncStatusSheet = true },
                    syncBanner = {
                        WebdavSyncBanner(
                            status = webdavSyncStatus,
                            dismissedFailureAt = dismissedSyncFailureAt,
                            onDismissFailure = viewModel::dismissSyncFailure,
                            onOpenStatus = { showSyncStatusSheet = true }
                        )
                    },
                    onRefreshClick = onRefreshAuthorizedDirectories,
                    layoutMode = effectiveLayoutMode,
                    isWebdavSyncing = uiState.isWebdavSyncing,
                    onSelectAll = toggleSelectAll,
                    onLayoutModeChange = changeLayout,
                    spineSharpCovers = uiState.spineSharpCovers,
                    onSpineSharpCoversChange = viewModel::setSpineSharpCovers,
                    tileMenuOptions = tileMenuOptions,
                    sortBy = uiState.sortBy,
                    onSortByChange = viewModel::setSortBy,
                    onAddBook = { onAddBook(renderedFolderId) },
                    onCoverFlowAddBook = { onAddBook(renderedFolderId) },
                    onSearchBoundsChanged = { searchLauncherBounds = it },
                    modifier = Modifier
                        .zIndex(2f)
                        .padding(start = navigationInsets.start)
                        .onGloballyPositioned { coordinates ->
                            bookshelfHeaderHeightPx = coordinates.size.height
                            onHeaderBottomChange(coordinates.boundsInRoot().bottom)
                        }
                        .graphicsLayer { renderEffect = headerBlur.at(contentBlurRadius()) }
                        .align(Alignment.TopCenter)
                        .widthIn(max = 1000.dp)
                )
            }
        }

        ProvideLiquidGlassBackdrop(bookshelfBackdrop.takeIf { isLiquidGlass }) {
            BookshelfSearchOverlay(
                visible = isSearchActive,
                query = searchQuery,
                books = uiState.books,
                tagNamesByBook = tagNamesByBook,
                expandedBookId = expandedSearchBookId,
                deletingBookIds = deletingBookIds,
                syncedBookIds = uiState.syncedBookIds,
                downloadStates = uiState.downloadStates,
                onQueryChange = { searchQuery = it },
                onDismiss = {
                    isSearchActive = false
                    expandedSearchBookId = null
                },
                onExpandedBookChange = { expandedSearchBookId = it },
                onBookClick = { book ->
                    onNavigateToReader(book, null)
                },
                onEditInfo = { book ->
                    expandedSearchBookId = null
                    editingBook = book
                    showEditDialog = true
                },
                onBookDetails = { book ->
                    expandedSearchBookId = null
                    BookDetailsActivity.start(context, book.id)
                },
                onMoveToFolder = { book ->
                    expandedSearchBookId = null
                    moveTargetBook = book
                },
                onDelete = { book ->
                    expandedSearchBookId = null
                    booksPendingDeletion = listOf(book)
                    showBatchDeleteConfirm = true
                },
                onFavorite = { book ->
                    viewModel.updateBook(book.copy(isFavorite = !book.isFavorite))
                },
                onCustomCover = { book ->
                    expandedSearchBookId = null
                    coverSourceBook = book
                },
                onRemoveCustomCover = { book ->
                    expandedSearchBookId = null
                    viewModel.removeCustomCover(book)
                },
                onTags = { book ->
                    expandedSearchBookId = null
                    tagTargetBook = book
                    showTagSheet = true
                },
                onBookmarksNotes = { book ->
                    expandedSearchBookId = null
                    openBookNotes(book)
                },
                onExportBook = { book ->
                    expandedSearchBookId = null
                    exportBooks(listOf(book))
                },
                onToggleReadStatus = { book ->
                    expandedSearchBookId = null
                    viewModel.updateBook(book.toggleReadStatus())
                },
                onArchive = { book ->
                    expandedSearchBookId = null
                    viewModel.archiveBook(book.id)
                },
                launcherBounds = searchLauncherBounds,
                modifier = Modifier.zIndex(2.6f)
            )
        }

        BookContextMenuOverlay(
            state = contextMenuState,
            onDelete = { book ->
                booksPendingDeletion = listOf(book)
                showBatchDeleteConfirm = true
            },
            onFavorite = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Favorite, book)
            },
            onPin = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Pin, book)
            },
            onCustomCover = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.CustomCover, book)
            },
            onRemoveCustomCover = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.RemoveCustomCover, book)
            },
            onBookmarksNotes = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.BookmarksNotes, book)
            },
            onExportBook = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Export, book)
            },
            onTags = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Tags, book)
            },
            onEditInfo = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.EditInfo, book)
            },
            onBookDetails = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.BookDetails, book)
            },
            onToggleReadStatus = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.ToggleReadStatus, book)
            },
            onMoveToFolder = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.MoveToFolder, book)
            },
            onArchive = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Archive, book)
            },
            onToggleWantToRead = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.WantToRead, book)
            },
            onToggleHidden = { book ->
                pendingContextMenuAction = PendingBookMenuAction(PendingBookMenuActionType.Hide, book)
            }
        )

        FolderContextMenuOverlay(
            state = folderContextMenuState,
            bookCount = folderContextMenuState.selectedFolder
                ?.let { displayedFolderCounts[it.id] }
                ?: 0,
            previewBooks = folderContextMenuState.selectedFolder
                ?.let { folderPreviewBooks[it.id] }
                .orEmpty(),
            onRename = { folder ->
                pendingFolderMenuAction = PendingFolderMenuAction(
                    PendingFolderMenuActionType.Rename,
                    folder
                )
            },
            onDelete = { folder ->
                pendingFolderMenuAction = PendingFolderMenuAction(
                    PendingFolderMenuActionType.Delete,
                    folder
                )
            },
            onSetCover = { folder ->
                pendingFolderMenuAction = PendingFolderMenuAction(
                    PendingFolderMenuActionType.SetCover,
                    folder
                )
            },
            onRemoveCover = { folder ->
                pendingFolderMenuAction = PendingFolderMenuAction(
                    PendingFolderMenuActionType.RemoveCover,
                    folder
                )
            },
            onMove = { folder ->
                pendingFolderMenuAction = PendingFolderMenuAction(
                    PendingFolderMenuActionType.Move,
                    folder
                )
            }
        )

        // ── 自定义封面来源选择（选择图片 / 网络搜索） ──
        coverSourceBook?.let { sourceBook ->
            CustomCoverSourceSheet(
                book = sourceBook,
                onDismiss = { coverSourceBook = null },
                onPickImage = {
                    coverSourceBook = null
                    launchCoverPicker(sourceBook)
                },
                onWebSearch = {
                    coverSourceBook = null
                    runCatching {
                        CoverSearchActivity.start(context, sourceBook.id, sourceBook.title)
                    }.onFailure { error ->
                        onMessage(error.message ?: "Unable to open cover search")
                    }
                }
            )
        }

        // ── 编辑书本信息对话框（卡片风格） ──
        editingBook?.takeIf { showEditDialog }?.let { currentEditingBook ->
            com.huangder.lumibooks.ui.components.LiquidGlassDialog(
                onDismissRequest = {
                    showEditDialog = false
                    editingBook = null
                },
                modifier = Modifier.imePadding(),
                backgroundScrimColor = Color.Transparent,
                fallbackBlurRadius = 18.dp,
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                com.huangder.lumibooks.ui.components.EditInputDialog(
                    title = stringResource(R.string.edit_book_info),
                    fields = listOf(
                        Triple(
                            stringResource(R.string.book_title_label),
                            stringResource(R.string.book_title_original_hint),
                            currentEditingBook.title
                        ),
                        Triple(
                            stringResource(R.string.book_author_label),
                            stringResource(R.string.book_author_original_hint),
                            currentEditingBook.author
                        )
                    ),
                    onBack = {
                        showEditDialog = false
                        editingBook = null
                    },
                    onConfirm = { values ->
                        viewModel.updateBook(
                            currentEditingBook.copy(
                                title = values.getOrElse(0) { currentEditingBook.title },
                                author = values.getOrElse(1) { currentEditingBook.author }
                            )
                        )
                        showEditDialog = false
                        editingBook = null
                    }
                )
            }
        }

        tagTargetBook?.takeIf { showTagSheet }?.let { targetBook ->
            BookTagBottomSheet(
                tags = uiState.tags,
                bookId = targetBook.id,
                selectedTagIds = tagIdsByBook[targetBook.id].orEmpty(),
                onDismiss = {
                    showTagSheet = false
                    tagTargetBook = null
                },
                onTagCheckedChange = { tag, isChecked ->
                    viewModel.setBookTag(targetBook.id, tag.id, isChecked)
                },
                onCreateTag = { name, parentId ->
                    viewModel.createAndAssignTag(targetBook.id, name, parentId)
                },
                onDeleteTag = { tag, deleteChildren ->
                    viewModel.deleteTag(tag.id, deleteChildren)
                }
            )
        }

        metadataRepairBookIds?.let { bookIds ->
            BookMetadataRepairSheet(bookIds, viewModel, onDismiss = { metadataRepairBookIds = null })
        }

        if (showSyncStatusSheet) {
            val sheetContext = androidx.compose.ui.platform.LocalContext.current
            WebdavSyncStatusSheet(
                viewModel = viewModel,
                onDismiss = { showSyncStatusSheet = false },
                onOpenLogs = {
                    sheetContext.startActivity(
                        com.huangder.lumibooks.ui.settings.DetailActivity.createIntent(
                            sheetContext,
                            com.huangder.lumibooks.ui.settings.WEBDAV_LOGS_CATEGORY
                        )
                    )
                },
                onOpenSettings = {
                    showSyncStatusSheet = false
                    sheetContext.startActivity(
                        com.huangder.lumibooks.ui.settings.DetailActivity.createIntent(sheetContext, "webdav")
                    )
                }
            )
        }

        if (showBatchTagSheet) {
            BatchBookTagSheet(
                tags = uiState.tags,
                bookIds = selectedBookIds,
                selectedBookCount = selectedBookIds.size,
                onDismiss = { showBatchTagSheet = false },
                onCreateTag = { name ->
                    viewModel.createAndAssignTagToBooks(selectedBookIds, name)
                },
                onApply = { tagIds ->
                    tagIds.forEach { tagId ->
                        viewModel.addTagToBooks(selectedBookIds, tagId)
                    }
                    showBatchTagSheet = false
                }
            )
        }

        if (showBatchMoveSheet) {
            FolderMoveSheet(
                folders = uiState.folders,
                selectedBookCount = selectedBookIds.size,
                sourceFolderId = renderedFolderId,
                onDismiss = { showBatchMoveSheet = false },
                onCreateFolder = { name, parentId ->
                    viewModel.createFolder(name, parentId)
                },
                onMove = { targetFolderId ->
                    requestBookMove(selectedBookIds, targetFolderId, isBatch = true)
                }
            )
        }

        moveTargetBook?.let { targetBook ->
            val sourceFolderId = uiState.bookFolderLinks
                .firstOrNull { it.bookId == targetBook.id }
                ?.folderId
            FolderMoveSheet(
                folders = uiState.folders,
                selectedBookCount = 1,
                sourceFolderId = sourceFolderId,
                onDismiss = { moveTargetBook = null },
                onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
                onMove = { targetFolderId ->
                    requestBookMove(setOf(targetBook.id), targetFolderId, isBatch = false)
                }
            )
        }

        pendingCrossStorageMove?.let { request ->
            LiquidGlassAlertDialog(
                onDismissRequest = { pendingCrossStorageMove = null },
                titleText = stringResource(R.string.folder_cross_storage_confirmation_title),
                text = { Text(stringResource(R.string.folder_cross_storage_confirmation_message)) },
                actions = listOf(
                    AppDialogAction(
                        text = stringResource(R.string.confirm),
                        onClick = {
                            pendingCrossStorageMove = null
                            completeBookMove(request, allowCrossStorageMove = true)
                        },
                        role = AppDialogActionRole.Primary
                    ),
                    AppDialogAction(
                        text = stringResource(R.string.cancel),
                        onClick = { pendingCrossStorageMove = null },
                        role = AppDialogActionRole.Cancel
                    )
                ))
        }

        if (showCreateFolderDialog) {
            FolderNameDialog(
                title = stringResource(R.string.new_category_folder),
                onDismiss = { showCreateFolderDialog = false },
                onConfirm = { name ->
                    viewModel.createFolder(name, renderedFolderId) { created ->
                        if (created != null) showCreateFolderDialog = false
                    }
                },
                storageChoices = buildList {
                    add(context.getString(R.string.folder_storage_virtual) to "")
                    uiState.authorizedBookDirectories.forEach { uri ->
                        add(
                            context.getString(R.string.folder_storage_authorized, uri.substringAfterLast('/')) to uri
                        )
                    }
                },
                onConfirmWithStorage = { name, storageUri ->
                    viewModel.createFolder(name, renderedFolderId, storageUri) { created ->
                        if (created != null) showCreateFolderDialog = false
                    }
                }
            )
        }

        renameFolder?.let { folder ->
            FolderNameDialog(
                title = stringResource(R.string.rename_folder),
                initialName = folder.name,
                onDismiss = { renameFolder = null },
                onConfirm = { name ->
                    viewModel.renameFolder(folder.id, name) { renamed ->
                        if (renamed) renameFolder = null
                    }
                }
            )
        }

        relocateFolder?.let { folder ->
            FolderRelocationSheet(
                folders = uiState.folders,
                sourceFolder = folder,
                onDismiss = { relocateFolder = null },
                onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
                onMove = { targetParentId ->
                    viewModel.moveFolder(folder.id, targetParentId) { result ->
                        if (result == FolderMoveResult.Success) relocateFolder = null
                    }
                }
            )
        }

        deleteFolder?.let { folder ->
            val count = allFolderCounts[folder.id] ?: 0
            LiquidGlassAlertDialog(
                onDismissRequest = { deleteFolder = null },
                titleText = stringResource(R.string.delete_folder_title, folder.name),
                text = { Text(stringResource(R.string.delete_folder_confirm, count)) },
                actions = listOf(
                    AppDialogAction(
                        text = stringResource(R.string.delete),
                        onClick = {
                            viewModel.deleteFolder(folder.id)
                            deleteFolder = null
                        },
                        role = AppDialogActionRole.Destructive,
                        tintedColor = AppColors.Destructive
                    ),
                    AppDialogAction(
                        text = stringResource(R.string.cancel),
                        onClick = { deleteFolder = null },
                        role = AppDialogActionRole.Cancel
                    )
                ))
        }

        if (showBatchDeleteConfirm) {
            val targets = booksPendingDeletion.ifEmpty {
                uiState.books.filter { it.id in selectedBookIds }
            }
            CloudAwareBookDeleteDialog(
                bookCount = targets.size,
                hasRemoteBooks = targets.any { it.remoteFileName != null },
                hasLocalCopies = targets.any { !it.isCloudOnly },
                onDismiss = {
                    showBatchDeleteConfirm = false
                    booksPendingDeletion = emptyList()
                },
                onDelete = { mode ->
                    if (mode == BookDeleteMode.CLOUD_ONLY) {
                        // The books stay on the shelf, so nothing fades out.
                        viewModel.deleteBooks(targets, mode)
                        booksPendingDeletion = emptyList()
                        selectedBookIds = emptySet()
                        isEditing = false
                    } else {
                        pendingDeleteMode = mode
                        booksPendingDeletion = targets
                        deletingBookIds = targets.mapTo(mutableSetOf()) { it.id }
                    }
                    showBatchDeleteConfirm = false
                }
            )
        }

        // Passcode panel above everything on the shelf. It opens from the pull (unlocking the
        // hidden library) or before the very first hide (creating the passcode).
        com.huangder.lumibooks.ui.privacy.HiddenLibraryGate(
            visible = gateVisible,
            purpose = com.huangder.lumibooks.ui.privacy.PasscodeGatePurpose.Unlock,
            forHide = booksAwaitingPasscode.isNotEmpty(),
            anchorInRoot = gateAnchor,
            motionState = gateMotion,
            onUnlocked = {
                gateVisible = false
                val pending = booksAwaitingPasscode
                booksAwaitingPasscode = emptySet()
                if (pending.isNotEmpty()) {
                    startHide(pending)
                } else {
                    lockViewModel.unlockSession()
                    onOpenHiddenLibrary()
                }
            },
            onDismiss = {
                gateVisible = false
                booksAwaitingPasscode = emptySet()
            },
            viewModel = lockViewModel,
            modifier = Modifier.zIndex(4f)
        )
    }
    }
}

@Composable
internal fun BookshelfCollection(
    layoutMode: Int,
    books: List<Book>,
    tagNamesByBook: Map<String, List<String>>,
    isLoading: Boolean,
    deletingBookIds: Set<String>,
    isEditing: Boolean,
    selectedBookIds: Set<String>,
    contextMenuState: BookContextMenuState,
    folderContextMenuState: FolderContextMenuState = rememberFolderContextMenuState(),
    syncedBookIds: Set<String>,
    downloadStates: Map<String, BookDownloadState> = emptyMap(),
    expandedListBookId: String?,
    expandedListFolderId: String? = null,
    topPadding: Dp,
    bottomPadding: Dp,
    onHaptic: () -> Unit,
    onSelectionToggle: (Book) -> Unit,
    onExpandedBookChange: (String?) -> Unit,
    onExpandedFolderChange: (String?) -> Unit = {},
    onBookClick: (Book, Rect?) -> Unit,
    onAddBook: () -> Unit,
    onEditInfo: (Book) -> Unit,
    onBookDetails: (Book) -> Unit = {},
    onMoveToFolder: (Book) -> Unit = {},
    onDelete: (Book) -> Unit,
    onFavorite: (Book) -> Unit,
    onCustomCover: (Book) -> Unit,
    onRemoveCustomCover: (Book) -> Unit,
    onTags: (Book) -> Unit,
    onBookmarksNotes: (Book) -> Unit,
    onExportBook: ((Book) -> Unit)? = null,
    folders: List<LibraryFolder> = emptyList(),
    folderBookCounts: Map<String, Int> = emptyMap(),
    folderFinishedBookCounts: Map<String, Int> = emptyMap(),
    folderPreviewBooks: Map<String, List<Book?>> = emptyMap(),
    onFolderClick: (LibraryFolder) -> Unit = {},
    onFolderRename: (LibraryFolder) -> Unit = {},
    onFolderDelete: (LibraryFolder) -> Unit = {},
    onFolderSetCover: (LibraryFolder) -> Unit = {},
    onFolderRemoveCover: (LibraryFolder) -> Unit = {},
    onFolderMove: (LibraryFolder) -> Unit = {},
    showAddBook: Boolean = true,
    coverFlowStateKey: String = "root",
    coverFlowEnabled: Boolean = true,
    onCoverFlowMenuVisibleChange: (Boolean) -> Unit = {},
    /** Hide on the shelf, unhide in the hidden library; null leaves the action out. */
    onToggleHidden: ((Book) -> Unit)? = null,
    onArchive: ((Book) -> Unit)? = null,
    onToggleReadStatus: (Book) -> Unit = {},
    /** Folder shown by the spine shelf; each one drops its books once per process. */
    spineSceneKey: String = "",
    spineSharpCovers: Boolean = false,
    /**
     * Commits a drag on the shelf with the new order of [books]' ids. Null turns dragging off;
     * a long press then opens the menu at once, as before.
     */
    onReorder: ((List<String>) -> Unit)? = null,
    spineSavedOrder: List<String>? = emptyList(),
    spineItemRows: Map<String, Int> = emptyMap(),
    onSpineArrange: ((SpineArrangement) -> Unit)? = null,
    spineStacked: Set<String> = emptySet(),
    spinePoses: Map<String, com.huangder.lumibooks.ui.bookshelf.spine.SpinePose> = emptyMap(),
    onSpinePoseChange: ((String, com.huangder.lumibooks.ui.bookshelf.spine.SpinePose?) -> Unit)? = null,
    /** Title, filter and actions for the tile layout, which draws them itself; null elsewhere. */
    tileChrome: com.huangder.lumibooks.ui.bookshelf.tiles.TileShelfChrome? = null,
    modifier: Modifier = Modifier
) {
    // Tiles need their chrome; screens that never pass it (hidden library, categories) keep the grid.
    val targetMode = BookshelfLayout.normalize(layoutMode).let {
        if (it == BookshelfLayout.Tiles && tileChrome == null) BookshelfLayout.Grid else it
    }
    val coverFlowStates = rememberSaveableStateHolder()
    val useWideLayout = currentAdaptiveWindowInfo().usesWideLayout
    var renderedMode by remember { mutableStateOf(targetMode) }
    var transitionInProgress by remember { mutableStateOf(false) }
    val transitionAlpha = remember { Animatable(1f) }
    val transitionScale = remember { Animatable(1f) }
    val inheritedBackdrop = LocalLiquidGlassBackdrop.current
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val reorderMotion = LocalMotionEnabled.current && !LocalEInkMode.current
    val listReorder = rememberLazyListReorderState<Book>(listState, listReorderKey)
    val gridKeyOf = remember(renderedMode) { { book: Book -> "grid_${renderedMode}_${book.id}" } }
    val gridReorder = rememberLazyGridReorderState<Book>(gridState, gridKeyOf)
    /** Book lifted by a long press, before it is dragged or its menu opens. */
    var liftedBookId by remember { mutableStateOf<String?>(null) }
    /**
     * Book whose menu a long hold opened. It keeps its grown size while the menu is up: the menu
     * flies the cover out of and back into exactly that size, and only then does it shrink back.
     */
    var menuHeldBookId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(contextMenuState.phase) {
        if (contextMenuState.phase == ContextMenuPhase.Idle) menuHeldBookId = null
    }
    val currentBooks by rememberUpdatedState(books)
    val currentOnReorder by rememberUpdatedState(onReorder)
    val anchorScope = LocalBookReaderAnchorScope.current
    val closingBookId = anchorScope?.transitionState?.let { transition ->
        transition.activeBookId?.takeIf {
            transition.phase == BookReaderTransitionPhase.Closing
        }
    }

    LaunchedEffect(closingBookId, books, folders, renderedMode, isLoading) {
        // Tiles bring the closing book back into view themselves.
        if (renderedMode == BookshelfLayout.CoverFlow || renderedMode == BookshelfLayout.Spine ||
            renderedMode == BookshelfLayout.Tiles) return@LaunchedEffect
        val bookId = closingBookId ?: return@LaunchedEffect
        val index = books.indexOfFirst { it.id == bookId }
        if (index < 0) return@LaunchedEffect
        val itemIndex = folders.size + index
        runCatching {
            if (renderedMode == 1) {
                if (listState.layoutInfo.visibleItemsInfo.none { it.key == "list_$bookId" }) {
                    listState.scrollToItem(itemIndex)
                }
            } else {
                if (gridState.layoutInfo.visibleItemsInfo.none { it.key == "grid_${renderedMode}_$bookId" }) {
                    gridState.scrollToItem(itemIndex)
                }
            }
        }
    }

    // Sequential transition: shrink/fade the current layout out, replace it, then grow/fade the
    // new layout in. Real backdrop effects are temporarily disabled while the parent layer is
    // animated so HyperOS never has to traverse nested blur/refraction render nodes.
    LaunchedEffect(targetMode) {
        if (targetMode != renderedMode) {
            if (targetMode == BookshelfLayout.CoverFlow) {
                // The navigation-level light veil owns this switch, including header and tab bar.
                renderedMode = targetMode
                return@LaunchedEffect
            }
            transitionInProgress = true
            try {
                // Give the fallback surfaces one frame to replace real backdrop effects.
                androidx.compose.runtime.withFrameNanos { }
                coroutineScope {
                    launch {
                        transitionAlpha.animateTo(
                            0f,
                            animationSpec = tween(140, easing = AppEasing.Standard)
                        )
                    }
                    launch {
                        transitionScale.animateTo(
                            0.93f,
                            animationSpec = tween(150, easing = AppEasing.Standard)
                        )
                    }
                }

                renderedMode = targetMode
                if (targetMode == BookshelfLayout.Tiles) return@LaunchedEffect
                transitionAlpha.snapTo(0f)
                transitionScale.snapTo(0.93f)

                // Let the replacement Lazy layout finish composition while fully transparent.
                // Otherwise its first visible frame can arrive after the fade has already advanced.
                androidx.compose.runtime.withFrameNanos { }

                coroutineScope {
                    launch {
                        transitionAlpha.animateTo(
                            1f,
                            animationSpec = tween(190, easing = AppEasing.Decelerate)
                        )
                    }
                    launch {
                        transitionScale.animateTo(
                            1f,
                            animationSpec = tween(210, easing = AppEasing.Decelerate)
                        )
                    }
                }
            } finally {
                transitionAlpha.snapTo(1f)
                transitionScale.snapTo(1f)
                transitionInProgress = false
            }
        }
    }

    // List mode intentionally keeps only the glass tint, border, and highlight. Its background is
    // solid, so blur/refraction adds cost without adding useful visual detail.
    ProvideLiquidGlassBackdrop(
        // Tiles are solid colour blocks too, with solid capsules: no backdrop sampling at all.
        backdrop = if (renderedMode == 1 || renderedMode == BookshelfLayout.Tiles || transitionInProgress) null
            else inheritedBackdrop
    ) {
        val transitionModifier = if (transitionInProgress) {
            modifier.graphicsLayer {
                alpha = transitionAlpha.value
                scaleX = transitionScale.value
                scaleY = transitionScale.value
            }
        } else {
            modifier
        }
        Box(modifier = transitionModifier) {
            if (renderedMode == BookshelfLayout.Tiles && tileChrome != null) {
                val statusBarTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
                com.huangder.lumibooks.edition.EditionTileBookshelf(
                    params = com.huangder.lumibooks.ui.bookshelf.tiles.TileShelfParams(
                        books = books, folders = folders, folderBookCounts = folderBookCounts,
                        folderPreviewBooks = folderPreviewBooks,
                        isLoading = isLoading, isEditing = isEditing,
                        selectedBookIds = selectedBookIds, deletingBookIds = deletingBookIds,
                        downloadStates = downloadStates,
                        topPadding = statusBarTop, bottomPadding = bottomPadding,
                        enabled = coverFlowEnabled && !transitionInProgress,
                        sceneKey = coverFlowStateKey,
                        actions = CoverFlowBookActions(
                            open = onBookClick, details = onBookDetails, favorite = onFavorite,
                            editInfo = onEditInfo, customCover = onCustomCover, removeCustomCover = onRemoveCustomCover,
                            tags = onTags, notes = onBookmarksNotes, move = onMoveToFolder, delete = onDelete,
                            hide = onToggleHidden, archive = onArchive, export = onExportBook
                        ),
                        onToggleReadStatus = onToggleReadStatus,
                        onSelectionToggle = onSelectionToggle, onHaptic = onHaptic,
                        onMenuVisibleChange = onCoverFlowMenuVisibleChange,
                        onFolderClick = onFolderClick, onFolderRename = onFolderRename,
                        onFolderDelete = onFolderDelete, onFolderSetCover = onFolderSetCover,
                        onFolderRemoveCover = onFolderRemoveCover, onFolderMove = onFolderMove,
                        onReorder = onReorder.takeIf { !transitionInProgress },
                        onAddBook = onAddBook,
                        chrome = tileChrome
                    ),
                    modifier = Modifier.fillMaxSize()
                )
            } else if (renderedMode == BookshelfLayout.CoverFlow) {
                coverFlowStates.SaveableStateProvider(coverFlowStateKey) {
                    CoverFlowBookshelf(
                        modifier = Modifier.mainTabEntrance(),
                        books = books, folders = folders, folderBookCounts = folderBookCounts,
                        tagNamesByBook = tagNamesByBook, isLoading = isLoading, isEditing = isEditing,
                        selectedBookIds = selectedBookIds, deletingBookIds = deletingBookIds,
                        syncedBookIds = syncedBookIds, downloadStates = downloadStates,
                        topPadding = topPadding, bottomPadding = bottomPadding, showAddBook = false,
                        enabled = coverFlowEnabled && !transitionInProgress,
                        actions = CoverFlowBookActions(
                            open = onBookClick, details = onBookDetails, favorite = onFavorite,
                            editInfo = onEditInfo, customCover = onCustomCover, removeCustomCover = onRemoveCustomCover,
                            tags = onTags, notes = onBookmarksNotes, move = onMoveToFolder, delete = onDelete,
                            hide = onToggleHidden, archive = onArchive, export = onExportBook
                        ),
                        onMenuVisibleChange = onCoverFlowMenuVisibleChange,
                        onHaptic = onHaptic, onSelectionToggle = onSelectionToggle, onAddBook = onAddBook,
                        onFolderClick = onFolderClick, onFolderRename = onFolderRename,
                        onFolderDelete = onFolderDelete, onFolderSetCover = onFolderSetCover,
                        onFolderRemoveCover = onFolderRemoveCover, onFolderMove = onFolderMove,
                        onReorder = onReorder.takeIf { !transitionInProgress },
                        folderPreviewBooks = folderPreviewBooks
                    )
                }
            } else if (renderedMode == BookshelfLayout.Spine) {
                com.huangder.lumibooks.ui.bookshelf.spine.SpineBookshelf(
                    params = com.huangder.lumibooks.ui.bookshelf.spine.SpineShelfParams(
                        books = books, folders = folders, folderBookCounts = folderBookCounts,
                        isEditing = isEditing,
                        selectedBookIds = selectedBookIds, deletingBookIds = deletingBookIds,
                        topPadding = topPadding, bottomPadding = bottomPadding,
                        enabled = coverFlowEnabled && !transitionInProgress,
                        sceneKey = spineSceneKey,
                        sharpCovers = spineSharpCovers,
                        onFolderRename = onFolderRename, onFolderSetCover = onFolderSetCover,
                        onFolderRemoveCover = onFolderRemoveCover, onFolderMove = onFolderMove,
                        onFolderDelete = onFolderDelete,
                        actions = CoverFlowBookActions(
                            open = onBookClick, details = onBookDetails, favorite = onFavorite,
                            editInfo = onEditInfo, customCover = onCustomCover, removeCustomCover = onRemoveCustomCover,
                            tags = onTags, notes = onBookmarksNotes, move = onMoveToFolder, delete = onDelete,
                            hide = onToggleHidden, archive = onArchive, export = onExportBook
                        ),
                        onFolderClick = onFolderClick,
                        onSelectionToggle = onSelectionToggle, onHaptic = onHaptic,
                        onMenuVisibleChange = onCoverFlowMenuVisibleChange,
                        savedOrder = spineSavedOrder,
                        rowsByItem = spineItemRows,
                        onArrange = onSpineArrange.takeIf { !transitionInProgress },
                        stackedItems = spineStacked,
                        poses = spinePoses,
                        onPoseChange = onSpinePoseChange
                    ),
                    modifier = Modifier.mainTabEntrance()
                )
            } else if (renderedMode == 1) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 14.dp,
                        top = topPadding,
                        end = 14.dp,
                        bottom = bottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    folders.forEach { folder ->
                        item(key = "folder_list_${folder.id}") {
                            Box(Modifier.mainTabEntrance()) {
                                FolderListItem(
                                    folder = folder,
                                    bookCount = folderBookCounts[folder.id] ?: 0,
                                    finishedBookCount = folderFinishedBookCounts[folder.id] ?: 0,
                                    previewBooks = folderPreviewBooks[folder.id].orEmpty(),
                                    enabled = !isEditing,
                                    expanded = !isEditing && expandedListFolderId == folder.id,
                                    onClick = { onFolderClick(folder) },
                                    onLongClick = {
                                        onHaptic()
                                        onExpandedFolderChange(
                                            if (expandedListFolderId == folder.id) null else folder.id
                                        )
                                    },
                                    onRename = { onFolderRename(folder) },
                                    onDelete = { onFolderDelete(folder) },
                                    onSetCover = { onFolderSetCover(folder) },
                                    onRemoveCover = { onFolderRemoveCover(folder) },
                                    onMove = { onFolderMove(folder) }
                                )
                            }
                        }
                    }
                    val listBooks = listReorder.draftOrder?.let { draft ->
                        mergeDraftGroup(books, draft)
                    } ?: books
                    lazyListItemsIndexed(listBooks, key = { _, book -> "list_${book.id}" }, contentType = { _, _ -> "book_list" }) { _, book ->
                        val listDrag = if (onReorder != null && !isEditing && !transitionInProgress) {
                            BookDragCallbacks(
                                onLift = {
                                    onHaptic()
                                    liftedBookId = book.id
                                },
                                onDragStart = {
                                    val all = currentBooks
                                    val group = pinnedGroupRange(all, all.indexOf(book)) { it.isPinned }
                                    if (group.isEmpty()) {
                                        false
                                    } else {
                                        onExpandedBookChange(null)
                                        listReorder.start(book, all.slice(group))
                                    }
                                },
                                onDrag = { delta -> listReorder.dragBy(delta.y) },
                                onDragEnd = {
                                    liftedBookId = null
                                    val draft = listReorder.finish(animateDrop = reorderMotion)
                                    commitBookOrder(currentBooks, draft, currentOnReorder)
                                },
                                onDragCancel = {
                                    liftedBookId = null
                                    listReorder.cancel()
                                },
                                onMenu = {
                                    liftedBookId = null
                                    onHaptic()
                                    onExpandedBookChange(
                                        if (expandedListBookId == book.id) null else book.id
                                    )
                                }
                            )
                        } else null
                        val listHolding = liftedBookId == book.id && listReorder.draggedItem != book
                        val listLiftScale by animateFloatAsState(
                            targetValue = when {
                                !reorderMotion -> 1f
                                listHolding -> HOLD_GROW_LIST_SCALE
                                listReorder.draggedItem == book -> 1.02f
                                else -> 1f
                            },
                            // A still hold grows steadily until the actions open.
                            animationSpec = if (listHolding) {
                                tween(HOLD_TO_MENU_MILLIS.toInt(), easing = LinearEasing)
                            } else {
                                spring(dampingRatio = 0.7f, stiffness = 500f)
                            },
                            label = "listLift"
                        )
                        Box(
                            Modifier
                                .then(
                                    reorderableItemMotion(
                                        book, listReorder,
                                        motionEnabled = reorderMotion && listReorder.draftOrder != null
                                    )
                                )
                                .graphicsLayer {
                                    scaleX = listLiftScale
                                    scaleY = listLiftScale
                                }
                                .mainTabEntrance()
                        ) {
                            BookshelfSearchResultItem(
                                book = book,
                                tagNames = tagNamesByBook[book.id].orEmpty(),
                                expanded = !isEditing && expandedListBookId == book.id,
                                isDeleting = book.id in deletingBookIds,
                                isSynced = book.id in syncedBookIds,
                                downloadState = downloadStates[book.id],
                                onExpandedChange = {
                                    onExpandedBookChange(
                                        if (expandedListBookId == book.id) null else book.id
                                    )
                                },
                                onClick = { onBookClick(book, null) },
                                onEditInfo = { onEditInfo(book) },
                                onBookDetails = { onBookDetails(book) },
                                onMoveToFolder = { onMoveToFolder(book) },
                                onDelete = { onDelete(book) },
                                onFavorite = { onFavorite(book) },
                                onCustomCover = { onCustomCover(book) },
                                onRemoveCustomCover = { onRemoveCustomCover(book) },
                                onTags = { onTags(book) },
                                onBookmarksNotes = { onBookmarksNotes(book) },
                                onExportBook = onExportBook?.let { export -> { export(book) } },
                                onToggleReadStatus = { onToggleReadStatus(book) },
                                selectionMode = isEditing,
                                selected = book.id in selectedBookIds,
                                onSelectionToggle = { onSelectionToggle(book) },
                                onToggleHidden = onToggleHidden?.let { toggle -> { toggle(book) } },
                                onArchive = onArchive?.let { archive -> { archive(book) } },
                                dragCallbacks = listDrag
                            )
                        }
                    }
                    if (showAddBook && !isLoading && !isEditing) {
                        item(key = "add_book_list") {
                            Box(Modifier.mainTabEntrance()) {
                                AddBookListItem(onClick = onAddBook)
                            }
                        }
                    }
                }
            } else {
                val gridSpacing = if (renderedMode == 3) 12.dp else AppSpace.lg
            LazyVerticalGrid(
                state = gridState,
                columns = if (useWideLayout && renderedMode >= 2) {
                    GridCells.Adaptive(140.dp)
                } else {
                    GridCells.Fixed(renderedMode)
                },
                contentPadding = PaddingValues(
                    start = AppSpace.lg,
                    top = topPadding,
                    end = AppSpace.lg,
                    bottom = bottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                verticalArrangement = Arrangement.spacedBy(AppSpace.lg),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(
                    folders,
                    key = { _, folder -> "folder_grid_${renderedMode}_${folder.id}" },
                    contentType = { _, _ -> "folder_grid" }
                ) { _, folder ->
                    Box(Modifier.mainTabEntrance()) {
                        FolderGridItem(
                            folder = folder,
                            bookCount = folderBookCounts[folder.id] ?: 0,
                            finishedBookCount = folderFinishedBookCounts[folder.id] ?: 0,
                            previewBooks = folderPreviewBooks[folder.id].orEmpty(),
                            enabled = !isEditing,
                            contextMenuState = folderContextMenuState,
                            onHaptic = onHaptic,
                            onClick = { onFolderClick(folder) },
                        )
                    }
                }
                val gridBooks = gridReorder.draftOrder ?: books
                itemsIndexed(gridBooks, key = { _, book -> "grid_${renderedMode}_${book.id}" }, contentType = { _, _ -> "book_grid" }) { _, book ->
                    val gridDrag: ((() -> Unit) -> BookDragCallbacks)? =
                        if (onReorder != null && !isEditing && !transitionInProgress) {
                            { openMenu ->
                                BookDragCallbacks(
                                    onLift = {
                                        onHaptic()
                                        liftedBookId = book.id
                                    },
                                    onDragStart = {
                                        val all = currentBooks
                                        val group = pinnedGroupRange(all, all.indexOf(book)) { it.isPinned }
                                        !group.isEmpty() && gridReorder.start(book, all, group)
                                    },
                                    onDrag = gridReorder::dragBy,
                                    onDragEnd = {
                                        liftedBookId = null
                                        val draft = gridReorder.finish(animateDrop = reorderMotion)
                                        commitBookOrder(currentBooks, draft, currentOnReorder)
                                    },
                                    onDragCancel = {
                                        liftedBookId = null
                                        gridReorder.cancel()
                                    },
                                    onMenu = {
                                        menuHeldBookId = book.id
                                        liftedBookId = null
                                        openMenu()
                                    }
                                )
                            }
                        } else null
                    val gridMenuHeld = menuHeldBookId == book.id
                    // Lifted also keeps the cover out of its own pressed (0.95) state, which a
                    // finger still down on the opened menu would otherwise bring back.
                    val gridLifted = liftedBookId == book.id || gridMenuHeld || gridReorder.draggedItem == book
                    val gridHolding = liftedBookId == book.id && gridReorder.draggedItem != book
                    val gridLiftScale by animateFloatAsState(
                        targetValue = when {
                            !reorderMotion -> 1f
                            // Hidden under the menu's own cover, which returns to the resting
                            // size: be there already when it lands.
                            gridMenuHeld -> 1f
                            gridHolding -> HOLD_GROW_GRID_SCALE
                            gridReorder.draggedItem == book -> 1.06f
                            else -> 1f
                        },
                        // A still hold grows steadily until the menu opens from that size.
                        animationSpec = if (gridMenuHeld) {
                            snap()
                        } else if (gridHolding) {
                            tween(HOLD_TO_MENU_MILLIS.toInt(), easing = LinearEasing)
                        } else {
                            spring(dampingRatio = 0.7f, stiffness = 500f)
                        },
                        label = "gridLift"
                    )
                    val gridFloating = gridReorder.isFloating(book)
                    Box(
                        Modifier
                            .then(
                                if (reorderMotion && gridReorder.draftOrder != null && !gridFloating) {
                                    Modifier.animateItem(
                                        fadeInSpec = null,
                                        fadeOutSpec = null,
                                        placementSpec = tween(
                                            LumiMotion.MenuEnterMillis,
                                            easing = AppEasing.Smooth
                                        )
                                    )
                                } else Modifier
                            )
                            .zIndex(if (gridFloating) 1f else 0f)
                            .graphicsLayer {
                                val offset = gridReorder.translationOf(book)
                                translationX = offset.x
                                translationY = offset.y
                                scaleX = gridLiftScale
                                scaleY = gridLiftScale
                            }
                    ) {
                    Box(Modifier.mainTabEntrance()) {
                        AnimatedBookGridItem(
                            book = book,
                            isDeleting = book.id in deletingBookIds,
                            isEditing = isEditing,
                            isSelected = book.id in selectedBookIds,
                            contextMenuState = contextMenuState,
                            syncedBookIds = syncedBookIds,
                            downloadState = downloadStates[book.id],
                            onHaptic = onHaptic,
                            onSelectionToggle = { onSelectionToggle(book) },
                            onClick = { bounds -> onBookClick(book, bounds) },
                            lifted = gridLifted,
                            dragCallbacks = gridDrag
                        )
                    }
                    }
                }
                if (showAddBook && !isLoading && !isEditing) {
                    item(key = "add_book_grid_$renderedMode") {
                        Box(Modifier.mainTabEntrance()) {
                            AddBookItem(onClick = onAddBook)
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
private fun BookshelfTitle(
    path: List<LibraryFolder>,
    bookCount: Int,
    finishedBookCount: Int,
    onNavigateToFolder: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(path, scrollState.maxValue) {
        scrollState.scrollTo(scrollState.maxValue)
    }
    Row(
        modifier = modifier.horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.huangder.lumibooks.ui.components.MainTabTitle(
            text = stringResource(R.string.bookshelf_title),
            color = if (path.isEmpty()) AppColors.TextPrimary else AppColors.Accent,
            modifier = Modifier.clickable(
                enabled = path.isNotEmpty(),
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onNavigateToFolder(null) }
        )
        path.forEachIndexed { index, folder ->
            Text(
                text = " > ",
                fontSize = AppType.Section,
                color = AppColors.TextSecondary,
                maxLines = 1
            )
            Text(
                text = folder.name,
                fontSize = AppType.Section,
                fontWeight = FontWeight.Bold,
                fontFamily = resolveAppFontFamily(KaiTi),
                color = if (index == path.lastIndex) AppColors.TextPrimary else AppColors.Accent,
                maxLines = 1,
                modifier = Modifier.clickable(
                    enabled = index != path.lastIndex,
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onNavigateToFolder(folder.id) }
            )
        }
    }
}

private const val BOOKSHELF_SCREEN_TAG = "bookshelf_screen"

/** Edit and More in the title row share this size. */
private val BookshelfTitleActionSize = 36.dp
private val BookshelfTitleActionIconSize = 17.dp

/** Tile-mode extras for the bookshelf "more" menu; null where the edition has no tiles. */
internal class BookshelfTileMenuOptions(
    /** Official builds without Premium still list the layout; choosing it explains the feature. */
    val showLayout: Boolean,
    /** Extra rows appended while tiles are shown (live tiles, size presets). */
    val extraItems: List<LiquidGlassMenuItem> = emptyList()
)

/**
 * The bookshelf "more" menu: edit, import, sort, folders, sync and layout. Returns a toggle that
 * opens it under an anchor (or closes it), so the title row and the tile action capsule share it.
 */
@Composable
private fun rememberBookshelfMoreMenu(
    layoutMode: Int,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onLayoutModeChange: (Int) -> Unit,
    onCreateFolder: () -> Unit,
    onAddBook: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    sortBy: SortBy = SortBy.DATE_ADDED,
    onSortByChange: (SortBy) -> Unit = {},
    spineSharpCovers: Boolean = false,
    onSpineSharpCoversChange: (Boolean) -> Unit = {},
    onSyncStatusClick: () -> Unit = {},
    tileOptions: BookshelfTileMenuOptions? = null,
    width: Dp = 196.dp
): (Rect) -> Unit {
    val menuHost = LocalLiquidGlassMenuHost.current
    var menuExpanded by remember { mutableStateOf(false) }
    val syncLabel = stringResource(if (isSyncing) R.string.webdav_syncing else R.string.webdav_sync_now)
    val syncStatusLabel = stringResource(R.string.webdav_sync_status_menu)
    val standardGridLabel = stringResource(R.string.bookshelf_standard_grid)
    val compactGridLabel = stringResource(R.string.bookshelf_compact_grid)
    val listLayoutLabel = stringResource(R.string.bookshelf_list_layout)
    val coverFlowLabel = stringResource(R.string.bookshelf_cover_flow)
    val spineShelfLabel = stringResource(R.string.bookshelf_spine_shelf)
    val tilesLabel = stringResource(R.string.bookshelf_tiles)
    val spineSharpLabel = stringResource(R.string.bookshelf_spine_sharp_covers)
    val createFolderLabel = stringResource(R.string.new_category_folder)
    val refreshLabel = stringResource(R.string.refresh_authorized_folders)
    val importLabel = stringResource(R.string.bookshelf_import_book)
    val editLabel = stringResource(R.string.edit)
    val layoutGroupLabel = stringResource(R.string.bookshelf_layout)
    val sortGroupLabel = stringResource(R.string.bookshelf_sort_group)
    val sortLastReadLabel = stringResource(R.string.bookshelf_sort_last_read)
    val sortDateAddedLabel = stringResource(R.string.bookshelf_sort_date_added)
    val sortTitleLabel = stringResource(R.string.bookshelf_sort_title)
    val sortAuthorLabel = stringResource(R.string.bookshelf_sort_author)
    val sortCustomLabel = stringResource(R.string.bookshelf_sort_custom)
    val currentSortLabel = when (sortBy) {
        SortBy.LAST_READ -> sortLastReadLabel
        SortBy.DATE_ADDED -> sortDateAddedLabel
        SortBy.TITLE -> sortTitleLabel
        SortBy.AUTHOR -> sortAuthorLabel
        SortBy.CUSTOM -> sortCustomLabel
    }
    return { anchorBounds ->
        if (menuExpanded) {
            menuHost?.dismiss()
        } else if (menuHost != null && anchorBounds != Rect.Zero) {
            menuExpanded = true
            menuHost.show(
                LiquidGlassMenuSpec(
                    anchorBounds = anchorBounds,
                    width = width,
                    onDismiss = { menuExpanded = false },
                    items = buildList {
                        if (onEdit != null) add(LiquidGlassMenuItem(editLabel, AppIcons.PencilSimple, onClick = onEdit))
                        if (onAddBook != null) add(LiquidGlassMenuItem(importLabel, AppIcons.Plus, onClick = onAddBook))
                        add(
                            LiquidGlassMenuItem(
                                label = sortGroupLabel,
                                icon = AppIcons.ArrowsDownUp,
                                subtitle = currentSortLabel,
                                dividerBefore = true,
                                submenuItems = listOf(
                                    LiquidGlassMenuItem(sortLastReadLabel,
                                        selected = sortBy == SortBy.LAST_READ,
                                        onClick = { onSortByChange(SortBy.LAST_READ) }),
                                    LiquidGlassMenuItem(sortDateAddedLabel,
                                        selected = sortBy == SortBy.DATE_ADDED,
                                        onClick = { onSortByChange(SortBy.DATE_ADDED) }),
                                    LiquidGlassMenuItem(sortTitleLabel,
                                        selected = sortBy == SortBy.TITLE,
                                        onClick = { onSortByChange(SortBy.TITLE) }),
                                    LiquidGlassMenuItem(sortAuthorLabel,
                                        selected = sortBy == SortBy.AUTHOR,
                                        onClick = { onSortByChange(SortBy.AUTHOR) }),
                                    LiquidGlassMenuItem(sortCustomLabel,
                                        selected = sortBy == SortBy.CUSTOM,
                                        onClick = { onSortByChange(SortBy.CUSTOM) })
                                )
                            )
                        )
                        add(LiquidGlassMenuItem(label = createFolderLabel, icon = AppIcons.FolderPlus, onClick = onCreateFolder))
                        add(LiquidGlassMenuItem(label = refreshLabel, icon = AppIcons.ArrowClockwise, onClick = onRefreshClick))
                        // Sync and its status form one group: a divider above, and the
                        // layout group title below supplies the closing divider.
                        add(
                            LiquidGlassMenuItem(
                                label = syncLabel,
                                icon = AppIcons.ArrowsClockwise,
                                dividerBefore = true,
                                onClick = { if (!isSyncing) onSyncClick() }
                            )
                        )
                        add(LiquidGlassMenuItem(label = syncStatusLabel, icon = AppIcons.Cloud, onClick = onSyncStatusClick))
                        add(
                            LiquidGlassMenuItem(
                                label = standardGridLabel,
                                groupTitle = layoutGroupLabel,
                                icon = layoutIcon(layoutMode = 2, compact = false),
                                selected = layoutMode == 2,
                                onClick = { onLayoutModeChange(2) }
                            )
                        )
                        add(
                            LiquidGlassMenuItem(
                                label = compactGridLabel,
                                icon = layoutIcon(layoutMode = 3, compact = false),
                                selected = layoutMode == 3,
                                onClick = { onLayoutModeChange(3) }
                            )
                        )
                        add(
                            LiquidGlassMenuItem(
                                label = listLayoutLabel,
                                icon = AppIcons.List,
                                selected = layoutMode == 1,
                                onClick = { onLayoutModeChange(1) }
                            )
                        )
                        add(
                            LiquidGlassMenuItem(
                                label = coverFlowLabel,
                                icon = AppIcons.Cards,
                                selected = layoutMode == BookshelfLayout.CoverFlow,
                                onClick = { onLayoutModeChange(BookshelfLayout.CoverFlow) }
                            )
                        )
                        add(
                            LiquidGlassMenuItem(
                                label = spineShelfLabel,
                                icon = AppIcons.Books,
                                selected = layoutMode == BookshelfLayout.Spine,
                                onClick = { onLayoutModeChange(BookshelfLayout.Spine) }
                            )
                        )
                        if (tileOptions?.showLayout == true) add(
                            LiquidGlassMenuItem(
                                label = tilesLabel,
                                icon = AppIcons.SquaresFour,
                                selected = layoutMode == BookshelfLayout.Tiles,
                                onClick = { onLayoutModeChange(BookshelfLayout.Tiles) }
                            )
                        )
                        if (layoutMode == BookshelfLayout.Spine) add(
                            LiquidGlassMenuItem(
                                label = spineSharpLabel,
                                icon = AppIcons.Image,
                                selected = spineSharpCovers,
                                dividerBefore = true,
                                onClick = { onSpineSharpCoversChange(!spineSharpCovers) }
                            )
                        )
                        if (layoutMode == BookshelfLayout.Tiles) {
                            tileOptions?.extraItems?.forEachIndexed { index, item ->
                                add(if (index == 0) item.copy(dividerBefore = true) else item)
                            }
                        }
                    }
                )
            )
        }
    }
}

@Composable
private fun BookshelfHeaderActions(
    layoutMode: Int,
    isSyncing: Boolean,
    onSyncClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onLayoutModeChange: (Int) -> Unit,
    onCreateFolder: () -> Unit,
    onAddBook: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    sortBy: SortBy = SortBy.DATE_ADDED,
    onSortByChange: (SortBy) -> Unit = {},
    spineSharpCovers: Boolean = false,
    onSpineSharpCoversChange: (Boolean) -> Unit = {},
    onSyncStatusClick: () -> Unit = {},
    tileOptions: BookshelfTileMenuOptions? = null,
    modifier: Modifier = Modifier
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val scheme = MaterialTheme.colorScheme
    val contentColor = when {
        expressive -> scheme.onTertiaryContainer
        flat || isLiquidGlass -> AppColors.TextPrimary
        else -> AppColors.OnAccent
    }
    val container = when {
        expressive -> scheme.tertiaryContainer
        flat -> AppColors.BgGray
        else -> AppColors.Accent
    }
    var menuAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    val toggleMenu = rememberBookshelfMoreMenu(
        layoutMode = layoutMode,
        isSyncing = isSyncing,
        onSyncClick = onSyncClick,
        onRefreshClick = onRefreshClick,
        onLayoutModeChange = onLayoutModeChange,
        onCreateFolder = onCreateFolder,
        onAddBook = onAddBook,
        onEdit = onEdit,
        sortBy = sortBy,
        onSortByChange = onSortByChange,
        spineSharpCovers = spineSharpCovers,
        onSpineSharpCoversChange = onSpineSharpCoversChange,
        onSyncStatusClick = onSyncStatusClick,
        tileOptions = tileOptions
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassIconButton(
            imageVector = AppIcons.DotsThreeVertical,
            contentDescription = stringResource(R.string.more_options),
            onClick = { toggleMenu(menuAnchorBounds) },
            size = if (layoutMode == BookshelfLayout.CoverFlow) 44.dp else BookshelfTitleActionSize,
            iconSize = if (layoutMode == BookshelfLayout.CoverFlow) 20.dp else BookshelfTitleActionIconSize,
            pressFeedbackEnabled = layoutMode == BookshelfLayout.CoverFlow,
            contentColor = contentColor,
            normalContainerColor = container,
            liquidContainerColor = AppColors.CardBg,
            liquidScrimColor = AppColors.CardBg.copy(alpha = 0.58f),
            modifier = Modifier.liquidGlassMenuAnchor().onGloballyPositioned { menuAnchorBounds = it.boundsInRoot() }
        )
    }
}

private fun layoutIcon(layoutMode: Int, compact: Boolean): ImageVector = when {
    compact && layoutMode == 1 -> AppIcons.List
    compact -> AppIcons.SquaresFour
    layoutMode == 1 -> AppIcons.List
    layoutMode == 2 -> AppIcons.SquaresFour
    else -> AppIcons.SquaresFour
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun BookshelfCapsuleHeader(
    filterTabs: List<BookshelfFilterTab>,
    selectedFilter: BookshelfFilter,
    isEditing: Boolean,
    selectedCount: Int,
    libraryBookCount: Int,
    libraryFinishedBookCount: Int,
    onFilterSelected: (BookshelfFilter) -> Unit,
    onEditToggle: () -> Unit,
    onDeleteSelected: () -> Unit,
    onTagSelected: () -> Unit,
    onMoveSelected: () -> Unit,
    onHideSelected: () -> Unit,
    onRepairMetadata: () -> Unit,
    onExportSelected: () -> Unit,
    folderPath: List<LibraryFolder>,
    onNavigateToFolder: (String?) -> Unit,
    onCreateFolder: () -> Unit,
    onBrowseFilters: (Rect) -> Unit,
    onSearchClick: () -> Unit,
    onSyncClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onSelectAll: () -> Unit,
    layoutMode: Int,
    isWebdavSyncing: Boolean,
    onLayoutModeChange: (Int) -> Unit,
    onSearchBoundsChanged: (Rect) -> Unit,
    sortBy: SortBy = SortBy.DATE_ADDED,
    onSortByChange: (SortBy) -> Unit = {},
    onAddBook: (() -> Unit)? = null,
    onCoverFlowAddBook: () -> Unit = {},
    spineSharpCovers: Boolean = false,
    onSpineSharpCoversChange: (Boolean) -> Unit = {},
    tileMenuOptions: BookshelfTileMenuOptions? = null,
    onSyncStatusClick: () -> Unit = {},
    syncBanner: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val menuHost = LocalLiquidGlassMenuHost.current
    var filterAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var browseAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var filterExpanded by remember { mutableStateOf(false) }
    val motionEnabled = LocalMotionEnabled.current
    val arrowRotation by animateFloatAsState(
        targetValue = if (filterExpanded) 180f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.78f, stiffness = 420f) else snap(),
        label = "bookshelfFilterArrow"
    )
    val selectedLabel = filterTabs.firstOrNull { it.filter == selectedFilter }?.label
        ?: stringResource(R.string.filter_all)

    DisposableEffect(menuHost) {
        onDispose {
            if (filterExpanded) menuHost?.dismiss()
        }
    }

    if (layoutMode == BookshelfLayout.CoverFlow && !isEditing) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalRippleConfiguration provides null) {
        Column(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BookshelfHeaderActions(layoutMode, isWebdavSyncing, onSyncClick, onRefreshClick,
                    onLayoutModeChange, onCreateFolder, onAddBook = onCoverFlowAddBook, onEdit = onEditToggle,
                    sortBy = sortBy, onSortByChange = onSortByChange,
                    onSyncStatusClick = onSyncStatusClick, tileOptions = tileMenuOptions,
                    modifier = Modifier.coverFlowEntranceItem(0))
                Spacer(Modifier.width(8.dp))
                if (folderPath.isNotEmpty()) {
                    LiquidGlassIconButton(imageVector = AppIcons.CaretUp,
                        contentDescription = stringResource(R.string.back),
                        onClick = { onNavigateToFolder(folderPath.dropLast(1).lastOrNull()?.id) },
                        size = 44.dp, iconSize = 20.dp, modifier = Modifier.coverFlowEntranceItem(1))
                    Spacer(Modifier.width(6.dp))
                }
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    // A small letter-spaced eyebrow over a Wenkai title: the shelf reads like a book's title page.
                    Column(Modifier.weight(1f, fill = false).padding(end = 8.dp).coverFlowEntranceItem(1)) {
                        if (folderPath.isEmpty()) Text(
                            stringResource(R.string.bookshelf_library_summary, libraryBookCount, libraryFinishedBookCount),
                            color = AppColors.TextSecondary, fontSize = AppType.Caption2, letterSpacing = 1.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(folderPath.lastOrNull()?.name ?: stringResource(R.string.bookshelf_title),
                            color = AppColors.TextPrimary, fontSize = 22.sp, lineHeight = 26.sp,
                            fontFamily = com.huangder.lumibooks.ui.theme.resolveAppFontFamily(KaiTi),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    syncBanner()
                }
                Spacer(Modifier.width(8.dp))
                LiquidGlassIconButton(imageVector = AppIcons.ListBullets,
                    contentDescription = stringResource(R.string.bookshelf_categories_title),
                    onClick = { if (browseAnchorBounds != Rect.Zero) onBrowseFilters(browseAnchorBounds) },
                    size = 44.dp, iconSize = 18.dp, modifier = Modifier.coverFlowEntranceItem(2)
                        .liquidGlassMenuAnchor()
                        .onGloballyPositioned { browseAnchorBounds = it.boundsInRoot() })
            }
        }
        }
        return
    }

    val headerCapsuleHeight = 48.dp

    // Transparent in every theme so the page atmosphere shows through; classic themes stack the
    // list below this header, so nothing scrolls underneath it.
    Column(
        modifier = modifier.fillMaxWidth()
    ) {
        // Row 1: the shared main-tab title (level with Home and Statistics). The book-count summary
        // is the eyebrow; edit, more and sync sit where Home keeps its avatar.
        com.huangder.lumibooks.ui.components.MainTabHeader(
            eyebrow = if (folderPath.isEmpty()) stringResource(R.string.bookshelf_library_summary,
                libraryBookCount, libraryFinishedBookCount) else null,
            trailing = {
                Spacer(Modifier.width(6.dp))
                androidx.compose.animation.AnimatedVisibility(
                    visible = !isEditing,
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = .8f),
                    exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = .8f)
                ) {
                    // Same size and fill as the "more" button beside it.
                    LiquidGlassIconButton(
                        imageVector = AppIcons.PencilSimple,
                        contentDescription = stringResource(R.string.edit),
                        onClick = onEditToggle,
                        size = BookshelfTitleActionSize,
                        iconSize = BookshelfTitleActionIconSize,
                        pressFeedbackEnabled = false,
                        contentColor = if (isLiquidGlass) AppColors.TextPrimary else Color.White,
                        normalContainerColor = AppColors.Accent,
                        liquidContainerColor = AppColors.CardBg,
                        liquidScrimColor = AppColors.CardBg.copy(alpha = 0.58f)
                    )
                }
                if (!isEditing) {
                    Spacer(Modifier.width(6.dp))
                    BookshelfHeaderActions(
                        layoutMode = layoutMode,
                        isSyncing = isWebdavSyncing,
                        onSyncClick = onSyncClick,
                        onRefreshClick = onRefreshClick,
                        onLayoutModeChange = onLayoutModeChange,
                        onCreateFolder = onCreateFolder,
                        onAddBook = onAddBook,
                        sortBy = sortBy,
                        onSortByChange = onSortByChange,
                        spineSharpCovers = spineSharpCovers,
                        onSpineSharpCoversChange = onSpineSharpCoversChange,
                        tileOptions = tileMenuOptions,
                        onSyncStatusClick = onSyncStatusClick
                    )
                }
            }
        ) {
            BookshelfTitle(
                path = folderPath,
                bookCount = libraryBookCount,
                finishedBookCount = libraryFinishedBookCount,
                onNavigateToFolder = onNavigateToFolder,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(10.dp))
            syncBanner()
        }

        Spacer(Modifier.height(12.dp))

        // Row 2: search and filter (or the editing actions), all one height.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.lg)
                .heightIn(min = headerCapsuleHeight)
        ) {
            Crossfade(
                targetState = isEditing,
                animationSpec = tween(180),
                modifier = Modifier.fillMaxWidth()
            ) { editing ->
                if (editing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassButton(
                            onClick = onEditToggle,
                            tintedColor = AppColors.CardBg.takeUnless { isLiquidGlass },
                            contentColor = AppColors.TextPrimary,
                            decorationModifier = Modifier,
                            modifier = Modifier
                                .widthIn(min = 88.dp)
                                .heightIn(min = headerCapsuleHeight)
                        ) {
                            Text(
                                text = stringResource(R.string.done),
                                maxLines = 1,
                                softWrap = false,
                                color = AppColors.TextPrimary,
                                fontSize = AppType.BodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LiquidGlassIconButton(
                            imageVector = AppIcons.Trash,
                            contentDescription = stringResource(R.string.delete),
                            onClick = onDeleteSelected,
                            enabled = selectedCount > 0,
                            size = 46.dp,
                            iconSize = 21.dp,
                            contentColor = Color.White,
                            normalContainerColor = AppColors.Destructive,
                            liquidContainerColor = AppColors.Destructive,
                            liquidScrimColor = Color(0xB8D92D3A)
                        )
                        LiquidGlassIconButton(
                            imageVector = AppIcons.Tag,
                            contentDescription = stringResource(R.string.tag_sheet_title),
                            onClick = onTagSelected,
                            enabled = selectedCount > 0,
                            size = 46.dp,
                            iconSize = 21.dp,
                            contentColor = AppColors.TextPrimary,
                            normalContainerColor = AppColors.CardBg,
                            liquidContainerColor = AppColors.CardBg,
                            liquidScrimColor = AppColors.CardBg.copy(alpha = 0.58f)
                        )
                        LiquidGlassIconButton(
                            imageVector = AppIcons.EyeSlash,
                            contentDescription = stringResource(R.string.hidden_library_hide),
                            onClick = onHideSelected,
                            enabled = selectedCount > 0,
                            size = 46.dp,
                            iconSize = 21.dp,
                            contentColor = AppColors.TextPrimary,
                            normalContainerColor = AppColors.CardBg,
                            liquidContainerColor = AppColors.CardBg,
                            liquidScrimColor = AppColors.CardBg.copy(alpha = 0.58f)
                        )
                        BookshelfSelectionMoreButton(
                            enabled = selectedCount > 0,
                            onMoveSelected = onMoveSelected,
                            onRepairMetadata = onRepairMetadata,
                            onExportSelected = onExportSelected
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BookshelfSearchLauncher(
                            onClick = onSearchClick,
                            onBoundsChanged = onSearchBoundsChanged,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        BookshelfFilterCapsule(
                            selectedLabel = selectedLabel,
                            expanded = filterExpanded,
                            arrowRotation = arrowRotation,
                            height = headerCapsuleHeight,
                            onBrowseAnchor = { browseAnchorBounds = it },
                            onFilterAnchor = { filterAnchorBounds = it },
                            onFilterClick = {
                                if (filterExpanded) {
                                    menuHost?.dismiss()
                                } else if (menuHost != null && filterAnchorBounds != Rect.Zero) {
                                    filterExpanded = true
                                    menuHost.show(
                                        LiquidGlassMenuSpec(
                                            anchorBounds = filterAnchorBounds,
                                            width = 176.dp,
                                            maxVisibleItems = 8,
                                            onDismiss = { filterExpanded = false },
                                            items = filterTabs.map { tab ->
                                                LiquidGlassMenuItem(
                                                    label = tab.label,
                                                    selected = tab.filter == selectedFilter,
                                                    onClick = { onFilterSelected(tab.filter) }
                                                )
                                            }
                                        )
                                    )
                                }
                            },
                            onBrowseClick = { if (browseAnchorBounds != Rect.Zero) onBrowseFilters(browseAnchorBounds) }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpace.lg, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.selected_books_count_compact, selectedCount),
                    color = AppColors.TextSecondary,
                    fontSize = AppType.Caption,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassButton(
                    onClick = onSelectAll,
                    tintedColor = AppColors.Accent,
                    contentColor = AppColors.OnAccent,
                    prominentShadow = false,
                    modifier = Modifier.heightIn(min = 40.dp)
                ) {
                    Text(
                        text = stringResource(R.string.select_all),
                        color = AppColors.OnAccent,
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun BookshelfSelectionMoreButton(
    enabled: Boolean,
    onMoveSelected: () -> Unit,
    onRepairMetadata: () -> Unit,
    onExportSelected: () -> Unit
) {
    val menuHost = LocalLiquidGlassMenuHost.current
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    val moveLabel = stringResource(R.string.move_to_folder)
    val repairLabel = stringResource(R.string.book_metadata_repair_action)
    val exportLabel = stringResource(R.string.book_export_action)

    LiquidGlassIconButton(
        imageVector = AppIcons.DotsThreeVertical,
        contentDescription = stringResource(R.string.more_options),
        onClick = {
            if (anchorBounds != Rect.Zero) {
                menuHost?.toggle(
                    LiquidGlassMenuSpec(
                        anchorBounds = anchorBounds,
                        width = 196.dp,
                        items = listOf(
                            LiquidGlassMenuItem(moveLabel, AppIcons.FolderSimple, onClick = onMoveSelected),
                            LiquidGlassMenuItem(repairLabel, AppIcons.TextT, onClick = onRepairMetadata),
                            LiquidGlassMenuItem(exportLabel, AppIcons.DownloadSimple, onClick = onExportSelected)
                        )
                    )
                )
            }
        },
        enabled = enabled,
        size = 46.dp,
        iconSize = 21.dp,
        contentColor = AppColors.TextPrimary,
        normalContainerColor = AppColors.CardBg,
        liquidContainerColor = AppColors.CardBg,
        liquidScrimColor = AppColors.CardBg.copy(alpha = 0.58f),
        modifier = Modifier.liquidGlassMenuAnchor()
            .onGloballyPositioned { anchorBounds = it.boundsInRoot() }
    )
}

/**
 * Filter capsule beside search: the label + caret open the filter menu, the list glyph opens the
 * categories panel. Same height as the search capsule so the row reads as one bar.
 */
@Composable
private fun BookshelfFilterCapsule(
    selectedLabel: String,
    expanded: Boolean,
    arrowRotation: Float,
    height: androidx.compose.ui.unit.Dp,
    onBrowseAnchor: (Rect) -> Unit,
    onFilterAnchor: (Rect) -> Unit,
    onFilterClick: () -> Unit,
    onBrowseClick: () -> Unit
) {
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val scheme = MaterialTheme.colorScheme
    val background by animateColorAsState(
        targetValue = when {
            expressive && expanded -> scheme.primaryContainer
            expressive -> scheme.secondaryContainer
            flat -> AppColors.BgGray
            else -> AppColors.CardBg
        },
        animationSpec = if (expressive && LocalMotionEnabled.current) tween(150) else snap(),
        label = "shelfFilterTone"
    )
    val foreground = when {
        expressive && expanded -> scheme.onPrimaryContainer
        expressive -> scheme.onSecondaryContainer
        else -> AppColors.TextPrimary
    }
    LiquidGlassSurface(
        controlEdge = true,
        shape = if (expressive) MaterialTheme.shapes.large else CircleShape,
        fallbackColor = background,
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.58f),
        decorationModifier = Modifier,
        modifier = Modifier
            .liquidGlassMenuAnchor(kind = com.huangder.lumibooks.ui.components.LiquidGlassMenuAnchorKind.Embedded)
            .onGloballyPositioned { onBrowseAnchor(it.boundsInRoot()) }
            .height(height)
    ) {
        Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .liquidGlassMenuAnchor(kind = com.huangder.lumibooks.ui.components.LiquidGlassMenuAnchorKind.Embedded)
                    .onGloballyPositioned { onFilterAnchor(it.boundsInRoot()) }
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onFilterClick
                    )
                    .padding(start = 20.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedLabel,
                    color = foreground,
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 84.dp)
                )
                Spacer(Modifier.width(6.dp))
                ControlIcon(
                    imageVector = AppIcons.CaretDown,
                    contentDescription = null,
                    tint = foreground,
                    modifier = Modifier
                        .size(17.dp)
                        .graphicsLayer { rotationZ = arrowRotation }
                )
            }
            Box(Modifier.width(1.dp).height(22.dp).background(AppColors.Divider))
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onBrowseClick
                    )
                    .padding(start = 14.dp, end = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                ControlIcon(
                    imageVector = AppIcons.ListBullets,
                    contentDescription = stringResource(R.string.bookshelf_categories_title),
                    tint = foreground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

private enum class PendingBookMenuActionType {
    Favorite,
    Pin,
    CustomCover,
    RemoveCustomCover,
    BookmarksNotes,
    Export,
    Tags,
    EditInfo,
    BookDetails,
    ToggleReadStatus,
    MoveToFolder,
    Hide,
    Archive,
    WantToRead
}

private data class PendingBookMenuAction(
    val type: PendingBookMenuActionType,
    val book: Book
)

internal data class PendingCrossStorageBookMove(
    val bookIds: Set<String>,
    val targetFolderId: String?,
    val isBatch: Boolean,
    val targetName: String
)

private enum class PendingFolderMenuActionType {
    Rename,
    SetCover,
    RemoveCover,
    Move,
    Delete
}

private data class PendingFolderMenuAction(
    val type: PendingFolderMenuActionType,
    val folder: LibraryFolder
)

internal sealed interface BookshelfFilter {
    data object All : BookshelfFilter
    data object EpubMobi : BookshelfFilter
    data object Pdf : BookshelfFilter
    data object Markdown : BookshelfFilter
    data object Txt : BookshelfFilter
    data object Comic : BookshelfFilter
    data object Favorites : BookshelfFilter
    data class Tag(val tagId: String) : BookshelfFilter

    /** Stable text form used to remember the filter across restarts. */
    fun encode(): String = when (this) {
        All -> "all"
        EpubMobi -> "epub_mobi"
        Pdf -> "pdf"
        Markdown -> "markdown"
        Txt -> "txt"
        Comic -> "comic"
        Favorites -> "favorites"
        is Tag -> TAG_PREFIX + tagId
    }

    companion object {
        private const val TAG_PREFIX = "tag:"

        /** Unknown or empty values fall back to [All]. */
        fun decode(value: String?): BookshelfFilter = when {
            value == null -> All
            value.startsWith(TAG_PREFIX) -> value.removePrefix(TAG_PREFIX).takeIf { it.isNotEmpty() }?.let(::Tag) ?: All
            else -> when (value) {
                "epub_mobi" -> EpubMobi
                "pdf" -> Pdf
                "markdown" -> Markdown
                "txt" -> Txt
                "comic" -> Comic
                "favorites" -> Favorites
                else -> All
            }
        }
    }
}

private val BookshelfFilterSaver = androidx.compose.runtime.saveable.Saver<BookshelfFilter, String>(
    save = { it.encode() },
    restore = { BookshelfFilter.decode(it) }
)

private data class BookshelfFilterTab(
    val filter: BookshelfFilter,
    val label: String
)

// ─── 带删除动画的书籍网格项 ──────────────────────────────────────

@Composable
private fun AnimatedBookGridItem(
    book: Book,
    isDeleting: Boolean,
    isEditing: Boolean,
    isSelected: Boolean,
    contextMenuState: BookContextMenuState,
    syncedBookIds: Set<String>,
    downloadState: BookDownloadState?,
    onHaptic: () -> Unit,
    onSelectionToggle: () -> Unit,
    onClick: (Rect?) -> Unit,
    lifted: Boolean = false,
    dragCallbacks: ((onMenu: () -> Unit) -> BookDragCallbacks)? = null
) {
    val scale by animateFloatAsState(
        targetValue = when {
            isDeleting -> 0.8f
            isEditing -> 0.955f
            else -> 1f
        },
        animationSpec = if (isDeleting) {
            tween(300, easing = AppEasing.Accelerate)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 360f)
        },
        label = "deleteScale"
    )
    val alphaAnim by animateFloatAsState(
        targetValue = if (isDeleting) 0f else 1f,
        animationSpec = tween(300, easing = AppEasing.Accelerate),
        label = "deleteAlpha"
    )

    // 等动画完成后执行实际删除（delay 期间动画持续播放）
    // 在组合期间读取值 → graphicsLayer 拿到最新值
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = alphaAnim
            }
    ) {
        BookGridItem(
            book = book,
            isEditing = isEditing,
            isSelected = isSelected,
            contextMenuState = contextMenuState,
            syncedBookIds = syncedBookIds,
            downloadState = downloadState,
            onHaptic = onHaptic,
            onSelectionToggle = onSelectionToggle,
            onClick = onClick,
            lifted = lifted,
            dragCallbacks = dragCallbacks
        )
    }
}

// ─── 书籍网格项 ────────────────────────────────────────────────

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BookGridItem(
    book: Book,
    isEditing: Boolean,
    isSelected: Boolean,
    contextMenuState: BookContextMenuState,
    syncedBookIds: Set<String>,
    downloadState: BookDownloadState?,
    onHaptic: () -> Unit,
    onSelectionToggle: () -> Unit,
    onClick: (Rect?) -> Unit,
    lifted: Boolean = false,
    dragCallbacks: ((onMenu: () -> Unit) -> BookDragCallbacks)? = null
) {
    val coverCorner = if (LocalAppTheme.current == "liquid_glass") 16.dp else AppRadius.sm
    // 是否为当前操作的目标书本（在组合期间读取，确保触发重组）
    val isTarget = contextMenuState.selectedBook?.id == book.id
    val isOverlayActive = contextMenuState.phase != ContextMenuPhase.Idle && isTarget
    // 在组合期间读取 pressScale → 值变化时触发重组 → graphicsLayer 拿到最新值
    val pressScaleValue = if (isTarget) contextMenuState.pressScale.value else 1f
    val overlayAlpha = if (isOverlayActive) contextMenuState.itemAlpha.value else 1f

    // 只保存坐标引用，避免滚动时把每帧变化的窗口坐标写入 Compose State。
    val coverCoordinates = remember {
        arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1)
    }

    // 监听 combinedClickable 的按下/抬起事件，驱动封面缩小动画
    val interactionSource = remember { MutableInteractionSource() }
    var isPressed by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> isPressed = true
                is androidx.compose.foundation.interaction.PressInteraction.Release -> isPressed = false
                is androidx.compose.foundation.interaction.PressInteraction.Cancel -> isPressed = false
            }
        }
    }
    // 按下时缩小到 0.95，否则用 contextMenuState 的 pressScale
    val coverScale = if (isPressed && !isEditing && !lifted) 0.95f else pressScaleValue
    val selectionAlpha by animateFloatAsState(
        targetValue = if (isEditing && isSelected) 1f else 0f,
        animationSpec = tween(160),
        label = "bookSelectionOutline"
    )
    val selectionColor = AppColors.Accent
    val selectionShape = AppRoundedCornerShape(22.dp)
    val dragEnabled = dragCallbacks != null && !isEditing
    // The cover's resting bounds, taken when the long press lifts it (before it grows).
    val restBounds = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    // Held until fully grown: the same menu a plain long press used to open, with a second
    // tick. Its cover sits on the resting bounds and starts at the grown size (boundsInRoot
    // includes the lift scale), keeps growing a little, then springs back to the usual menu
    // size; on close it returns to the resting bounds in one motion.
    val openMenu: () -> Unit = {
        val rest = restBounds[0]?.takeIf { it.width > 0f }
        restBounds[0] = null
        val grown = coverCoordinates[0]?.boundsInRoot() ?: androidx.compose.ui.geometry.Rect.Zero
        contextMenuState.onLongPressConfirmed(
            book = book,
            bounds = rest ?: grown,
            onHaptic = onHaptic,
            coverStartScale = if (rest != null) grown.width / rest.width else 1f,
            coverScaleVelocity = if (rest != null) HOLD_POP_VELOCITY else 0f
        )
    }
    val dragMenu = dragCallbacks?.invoke(openMenu)?.let { callbacks ->
        BookDragCallbacks(
            onLift = {
                restBounds[0] = coverCoordinates[0]?.boundsInRoot()
                callbacks.onLift()
            },
            onDragStart = callbacks.onDragStart,
            onDrag = callbacks.onDrag,
            onDragEnd = callbacks.onDragEnd,
            onDragCancel = callbacks.onDragCancel,
            onMenu = callbacks.onMenu
        )
    }

    Column(
        modifier = Modifier
            .graphicsLayer { alpha = overlayAlpha }
            .drawWithContent {
                drawContent()
                if (selectionAlpha > 0.001f) {
                    val gap = 7.dp.toPx()
                    drawAppShape(
                        shape = selectionShape,
                        color = selectionColor.copy(alpha = selectionAlpha),
                        topLeft = Offset(-gap, -gap),
                        size = Size(
                            width = size.width + gap * 2f,
                            height = size.height + gap * 2f
                        ),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
            .then(
                if (dragEnabled && dragMenu != null) {
                    Modifier
                        .longPressDragOrMenu(enabled = true, key = book.id, callbacks = dragMenu)
                        .longPressMenuSemantics(enabled = true, onMenu = openMenu)
                } else Modifier
            )
            .combinedClickable(
                indication = null,
                interactionSource = interactionSource,
                onClick = if (isEditing) onSelectionToggle else {
                    { onClick(coverCoordinates[0]?.boundsInRoot()) }
                },
                onLongClick = if (isEditing || dragEnabled) null else {
                    {
                        onHaptic()
                        contextMenuState.onLongPressConfirmed(
                            book = book,
                            bounds = coverCoordinates[0]?.boundsInRoot()
                                ?: androidx.compose.ui.geometry.Rect.Zero,
                            onHaptic = onHaptic
                        )
                    }
                }
            )
    ) {
        // 封面（3:4 比例）— 按下缩小 + overlay 状态控制
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .onGloballyPositioned { coordinates ->
                    coverCoordinates[0] = coordinates
                }
                .bookCoverTransitionAnchor(
                    bookId = book.id,
                    cornerRadiusDp = coverCorner.value,
                    titleStyle = BookCoverTitleStyle(
                        fontSizeSp = 14f,
                        maxLines = 2,
                        paddingDp = 8f,
                        color = BookCoverTitleColor.Secondary,
                        useKaiTi = false,
                        textAlignCenter = true,
                        takeCharacters = 8
                    )
                )
                .graphicsLayer {
                    scaleX = coverScale
                    scaleY = coverScale
                }
                .shadow(12.dp, AppRoundedCornerShape(coverCorner), ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow)
                .clip(AppRoundedCornerShape(coverCorner))
                .background(AppColors.BgGray)
        ) {
            if (book.coverPath != null) {
                val imgContext = LocalContext.current
                val coverPath = book.coverPath
                val request = remember(imgContext, book.id, coverPath) {
                    ImageRequest.Builder(imgContext)
                        .data(coverPath)
                        .memoryCacheKey(bookCoverMemoryCacheKey(book.id, coverPath))
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = book.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                // 无封面：灰色背景 + 书名
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AppColors.BgGray),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = book.title.take(8),
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            BookCoverStatusBadge(
                book = book,
                compact = true
            )
        }

        Spacer(Modifier.height(AppSpace.sm))

        // 书名（收藏时加心形）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = book.title,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (book.isFavorite) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = AppIcons.Heart.filled,
                    contentDescription = stringResource(R.string.favorite),
                    tint = AppColors.Accent,
                    modifier = Modifier.size(12.dp)
                )
            }
            if (book.isPinned) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = AppIcons.PushPin,
                    contentDescription = stringResource(R.string.book_pin),
                    tint = AppColors.Accent,
                    modifier = Modifier.size(12.dp)
                )
            }
            if (book.id in syncedBookIds) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = AppIcons.CloudFilled,
                    contentDescription = stringResource(R.string.category_webdav),
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        // 作者
        Text(
            text = book.author,
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
        BookProgressStatus(
            book = book,
            downloadState = downloadState,
            compact = true,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

// ─── 分类文件夹 ────────────────────────────────────────────────

@Composable
private fun FolderListItem(
    folder: LibraryFolder,
    bookCount: Int,
    finishedBookCount: Int,
    previewBooks: List<Book?>,
    enabled: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onSetCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onMove: () -> Unit
) {
    val eInkMode = LocalEInkMode.current
    val shape = AppRoundedCornerShape(if (LocalAppTheme.current == "liquid_glass") 24.dp else 16.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        LiquidGlassSurface(
            shape = shape,
            fallbackColor = AppColors.CardBg,
            contentScrimColor = AppColors.CardBg.copy(alpha = 0.76f),
            interactive = false,
            effectPadding = 1.dp,
            decorationModifier = Modifier,
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.62f }
                .combinedClickable(
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FolderCover(
                    folder = folder,
                    cornerRadius = 14.dp,
                    previewBooks = previewBooks,
                    modifier = Modifier
                        .width(69.dp)
                        .height(92.dp)
                )
                Spacer(Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = folder.name,
                            color = AppColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = resolveAppFontFamily(KaiTi),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (folder.storageDocumentUri != null) {
                            Icon(
                                imageVector = AppIcons.Link,
                                contentDescription = stringResource(R.string.folder_storage_linked),
                                tint = if (folder.storageMissing) AppColors.Destructive else AppColors.Accent,
                                modifier = Modifier
                                    .padding(start = 5.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.bookshelf_book_counts_summary, bookCount, finishedBookCount),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Footnote,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = if (eInkMode) {
                EnterTransition.None
            } else {
                expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
                    clip = false
                ) + fadeIn(tween(130))
            },
            exit = if (eInkMode) {
                ExitTransition.None
            } else {
                shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(190),
                    clip = false
                ) + fadeOut(tween(140))
            }
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                FolderListActionRow(
                    folder = folder,
                    visible = expanded,
                    onRename = onRename,
                    onDelete = onDelete,
                    onSetCover = onSetCover,
                    onRemoveCover = onRemoveCover,
                    onMove = onMove
                )
            }
        }
    }
}

@Composable
private fun FolderGridItem(
    folder: LibraryFolder,
    bookCount: Int,
    finishedBookCount: Int,
    previewBooks: List<Book?>,
    enabled: Boolean,
    contextMenuState: FolderContextMenuState,
    onHaptic: () -> Unit,
    onClick: () -> Unit
) {
    val coverCorner = if (LocalAppTheme.current == "liquid_glass") 16.dp else AppRadius.sm
    val isTarget = contextMenuState.selectedFolder?.id == folder.id
    val overlayActive = contextMenuState.phase != ContextMenuPhase.Idle && isTarget
    val overlayAlpha = if (overlayActive) contextMenuState.itemAlpha.value else 1f
    val coverCoordinates = remember {
        arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1)
    }
    val interactionSource = remember { MutableInteractionSource() }
    var isPressed by remember { mutableStateOf(false) }
    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> isPressed = true
                is androidx.compose.foundation.interaction.PressInteraction.Release -> isPressed = false
                is androidx.compose.foundation.interaction.PressInteraction.Cancel -> isPressed = false
            }
        }
    }
    val pressScale = if (isPressed && enabled) 0.95f else 1f
    Column(
        modifier = Modifier
            .graphicsLayer { alpha = overlayAlpha * if (enabled) 1f else 0.62f }
            .combinedClickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = {
                    contextMenuState.onLongPressConfirmed(
                        folder = folder,
                        bounds = coverCoordinates[0]?.boundsInRoot() ?: Rect.Zero,
                        onHaptic = onHaptic
                    )
                }
            )
    ) {
        FolderCover(
            folder = folder,
            cornerRadius = coverCorner,
            previewBooks = previewBooks,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .onGloballyPositioned { coordinates -> coverCoordinates[0] = coordinates }
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    10.dp,
                    AppRoundedCornerShape(coverCorner),
                    ambientColor = Color(0x08000000),
                    spotColor = Color(0x08000000)
                )
        )
        Spacer(Modifier.height(AppSpace.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = folder.name,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (folder.storageDocumentUri != null) {
                Icon(
                    imageVector = AppIcons.Link,
                    contentDescription = stringResource(R.string.folder_storage_linked),
                    tint = if (folder.storageMissing) AppColors.Destructive else AppColors.Accent,
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .size(15.dp)
                )
            }
        }
        Text(
            text = stringResource(R.string.bookshelf_book_counts_summary, bookCount, finishedBookCount),
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary,
            maxLines = 1
        )
    }
}

// ─── 添加书籍 ──────────────────────────────────────────────────

@Composable
private fun AddBookListItem(onClick: () -> Unit) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val shape = AppRoundedCornerShape(if (isLiquidGlass) 24.dp else 16.dp)
    LiquidGlassSurface(
        shape = shape,
        fallbackColor = AppColors.CardBg,
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.76f),
        onClick = onClick,
        effectPadding = 1.dp,
        decorationModifier = Modifier,
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(AppColors.Accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.PlusFilled,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.import_book),
                color = AppColors.TextPrimary,
                fontSize = AppType.Section,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun AddBookItem(onClick: () -> Unit) {
    val coverCorner = if (LocalAppTheme.current == "liquid_glass") 16.dp else AppRadius.sm
    val coverShape = AppRoundedCornerShape(coverCorner)
    Column(
        modifier = Modifier.clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(coverShape)
                .background(AppColors.PageBg),
            contentAlignment = Alignment.Center
        ) {
            // 虚线边框（用 Canvas 绘制）
            val dividerColor = AppColors.Divider
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pw = 2.dp.toPx()
                val dashW = 8.dp.toPx()
                val dashGap = 6.dp.toPx()
                drawAppShape(
                    shape = coverShape,
                    color = dividerColor,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = pw,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashW, dashGap))
                    )
                )
            }
            ControlIcon(
                AppIcons.Plus,
                contentDescription = stringResource(R.string.import_books),
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.height(AppSpace.sm))
        Text(
            text = stringResource(R.string.import_book_label),
            fontSize = AppType.Caption,
            color = AppColors.TextSecondary
        )
    }
}

private val listReorderKey: (Book) -> String = { "list_${it.id}" }

/** Sizes a still long press grows a book to before its menu opens. */
private const val HOLD_GROW_GRID_SCALE = 1.12f
private const val HOLD_GROW_LIST_SCALE = 1.04f

/** Outward speed (scale per second) a held cover carries into its menu: the overshoot. */
internal const val HOLD_POP_VELOCITY = 0.6f

/** [books] with the dragged group replaced by its draft order (the other group stays put). */
private fun mergeDraftGroup(books: List<Book>, draft: List<Book>): List<Book> {
    if (draft.isEmpty()) return books
    val ids = draft.mapTo(HashSet()) { it.id }
    val first = books.indexOfFirst { it.id in ids }
    if (first < 0) return books
    val rest = books.filterNot { it.id in ids }
    return rest.take(first) + draft + rest.drop(first)
}

/** Hands a finished drag to [onReorder] when it changed the order of [books]. */
private fun commitBookOrder(
    books: List<Book>,
    draft: List<Book>?,
    onReorder: ((List<String>) -> Unit)?
) {
    if (draft == null || onReorder == null) return
    val order = mergeDraftGroup(books, draft).map { it.id }
    if (order != books.map { it.id }) onReorder(order)
}
