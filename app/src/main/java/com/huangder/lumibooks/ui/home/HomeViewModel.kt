package com.huangder.lumibooks.ui.home

import android.app.Application
import android.graphics.BitmapFactory
import java.io.File
import android.content.Context
import android.net.Uri
import android.content.Intent
import android.provider.DocumentsContract
import android.util.Log
import androidx.room.withTransaction
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.util.AuthorizedFolderRenamePlan
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.ui.bookshelf.BookshelfListingInput
import com.huangder.lumibooks.ui.bookshelf.BookshelfSelection
import com.huangder.lumibooks.ui.bookshelf.PreparedBookshelf
import com.huangder.lumibooks.ui.bookshelf.prepare
import com.huangder.lumibooks.ui.bookshelf.savedBookshelfSelection
import com.huangder.lumibooks.ui.bookshelf.spine.SpineArrangement
import com.huangder.lumibooks.ui.reader.resolveOpeningPaperColor
import com.huangder.lumibooks.data.sync.BookDownloadState
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookDeleteMode
import com.huangder.lumibooks.domain.model.BookFolderLink
import com.huangder.lumibooks.domain.model.BookTagLink
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.BookshelfLayout
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.domain.model.FolderNameValidator
import com.huangder.lumibooks.domain.model.FolderMoveResult
import com.huangder.lumibooks.domain.model.FolderPreviewPlanner
import com.huangder.lumibooks.domain.model.LibraryFolder
import com.huangder.lumibooks.domain.model.LibraryTag
import com.huangder.lumibooks.domain.model.TagNameValidator
import com.huangder.lumibooks.domain.repository.BookRepository
import com.huangder.lumibooks.domain.repository.FolderRepository
import com.huangder.lumibooks.domain.repository.ReadingRepository
import com.huangder.lumibooks.domain.repository.TagRepository
import com.huangder.lumibooks.util.FileUtils
import com.huangder.lumibooks.util.TimeUtils
import com.huangder.lumibooks.util.localDateChanges
import com.huangder.lumibooks.util.AuthorizedFolderDocumentSnapshot
import com.huangder.lumibooks.util.AuthorizedFolderSnapshot
import com.huangder.lumibooks.util.AuthorizedFolderSnapshotStore
import com.huangder.lumibooks.util.AuthorizedStorageManager
import com.huangder.lumibooks.util.toSnapshot
import com.huangder.lumibooks.util.parser.BookParserFactory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import com.huangder.lumibooks.util.performance.tracePerformance
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** 每日阅读数据 */
data class DailyReading(val date: String, val duration: Long, val dayLabel: String)

data class BookImportCandidate(
    val uri: Uri,
    val name: String,
    val sourceDirectoryUri: String? = null,
    val sourceDirectoryName: String? = null,
    /** Directory path relative to the authorized root, separated by '/'. */
    val sourceRelativeDirectory: String? = null,
    val sourceDirectoryDocumentUri: String? = null,
    val sourceDocumentKey: String? = null,
    val sourceLastModified: Long = 0L,
    val sourceSize: Long = 0L,
    val sourceDirectoryBindings: List<FolderRepository.StorageBinding> = emptyList()
) {
    val lastModified: Long get() = sourceLastModified
    val documentKey: String? get() = sourceDocumentKey
    val physicalParentUri: String? get() = sourceDirectoryDocumentUri
}

/**
 * One remembered book file of an authorized folder, as shown on the folder-books page.
 * It carries everything the existing import pipeline needs, so selecting a row can reuse
 * the regular destination/import flow unchanged.
 */
data class AuthorizedFolderFile(
    val uri: Uri,
    val name: String,
    val treeUri: String,
    val folderName: String,
    val relativeDirectory: String?,
    val parentDocumentUri: String?,
    val documentKey: String?,
    val size: Long,
    val lastModified: Long,
    val bindings: List<FolderRepository.StorageBinding> = emptyList(),
    val isImported: Boolean = false,
    val importedCoverPath: String? = null
)

/** One remembered directory of an authorized folder, used by the folder books browser. */
data class AuthorizedFolderFolder(
    val treeUri: String,
    val name: String,
    /** Null for the authorized root itself; otherwise a '/'-separated relative path. */
    val relativePath: String?
)

data class HomeUiState(
    /** Visible books only; everything that lists books reads this. */
    val books: List<Book> = emptyList(),
    /** Books of the hidden library, shown only behind the passcode. */
    val hiddenBooks: List<Book> = emptyList(),
    val archivedBooks: List<Book> = emptyList(),
    val todayReadingTime: Long = 0,
    val dailyGoal: Int = 30, // 分钟
    val avatarUri: String? = null,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val sortBy: SortBy = SortBy.DATE_ADDED,
    val bookshelfCustomOrder: List<String>? = null,
    val spineRowsByScene: Map<String, Map<String, Int>> = emptyMap(),
    /** Per spine scene: items stacked on the flat book before them. */
    val spineStackedByScene: Map<String, Set<String>> = emptyMap(),
    /** Spine placement chosen per book ("upright", "leaning", "flat"); absent means automatic. */
    val spinePoses: Map<String, String> = emptyMap(),
    /** Bookshelf filter and folder last used, restored once when the bookshelf opens. */
    val bookshelfLastFilter: String = "all",
    val bookshelfLastFolderId: String? = null,
    val bookshelfLocationLoaded: Boolean = false,
    /** True once the tag and folder lists reflect the database, not the empty initial state. */
    val tagsLoaded: Boolean = false,
    val foldersLoaded: Boolean = false,
    val isLoading: Boolean = true,
    val bookshelfLayoutMode: Int = 2,
    val bookshelfLayoutModeLoaded: Boolean = false,
    val bookshelfSortLoaded: Boolean = false,
    val spineSharpCovers: Boolean = false,
    val importBooksLayoutMode: Int = 2,
    val importMessage: String? = null,
    /** [importMessage] is an archive confirmation; the banner adds where to find the book. */
    val archiveNoticePending: Boolean = false,
    val authorizedBookDirectories: List<String> = emptyList(),
    /** Files remembered from the last scan of every authorized folder. */
    val authorizedFolderFiles: List<AuthorizedFolderFile> = emptyList(),
    /** Directories remembered from the last scan of every authorized folder. */
    val authorizedFolderFolders: List<AuthorizedFolderFolder> = emptyList(),
    /** Folder books page layout: 1 = one row per item, 2/3 = 2/3-column grid. */
    val folderBooksLayoutMode: Int = 1,
    /** Folder books page sorting. */
    val folderBooksSortMode: FolderBooksSortMode = FolderBooksSortMode.NAME,
    val folderBooksSortAscending: Boolean = true,
    /** True while an authorized folder scan is running in the background. */
    val authorizedFolderScanning: Boolean = false,
    /** One-shot toast text produced by the folder-books page. */
    val authorizedFolderMessage: String? = null,
    val tagMessage: String? = null,
    val error: String? = null,
    val tags: List<LibraryTag> = emptyList(),
    val bookTagLinks: List<BookTagLink> = emptyList(),
    val folders: List<LibraryFolder> = emptyList(),
    val bookFolderLinks: List<BookFolderLink> = emptyList(),
    val folderMessage: String? = null,
    /** 当前日历周的阅读数据（周日至周六） */
    val weeklyData: List<DailyReading> = emptyList(),
    /** 连胜天数 */
    val streakDays: Int = 0,
    /** WebDAV 同步已完成的书籍 ID 集合，用于在书架标题旁显示云图标 */
    val syncedBookIds: Set<String> = emptySet(),
    val isWebdavSyncing: Boolean = false,
    val downloadStates: Map<String, BookDownloadState> = emptyMap(),
    val isBookDeleteInProgress: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val bookRepository: BookRepository,
    private val tagRepository: TagRepository,
    private val folderRepository: FolderRepository,
    private val readingRepository: ReadingRepository,
    private val dataStoreManager: DataStoreManager,
    private val application: Application,
    private val webdavSyncManager: com.huangder.lumibooks.data.sync.WebdavSyncManager,
    private val authorizedStorageManager: AuthorizedStorageManager,
    private val authorizedFolderSnapshotStore: AuthorizedFolderSnapshotStore,
    private val database: AppDatabase,
    private val importPipeline: BookImportPipeline,
    private val openingSnapshotStore: com.huangder.lumibooks.ui.reader.ReaderOpeningSnapshotStore
) : ViewModel() {
    /** True while LUMI Space is the home page; the home tab is then labelled "Space". */
    val spaceHomeChoice: StateFlow<Boolean?> = dataStoreManager.spaceHomeEnabled
        .map<Boolean, Boolean?> { it }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val spaceHomeEnabled: StateFlow<Boolean> = spaceHomeChoice.map { it == true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Live WebDAV sync progress for the bookshelf banner and status sheet. */
    val webdavSyncStatus: StateFlow<com.huangder.lumibooks.data.sync.WebdavSyncStatus>
        get() = webdavSyncManager.status
    val webdavConfig: kotlinx.coroutines.flow.Flow<com.huangder.lumibooks.domain.model.WebdavConfig>
        get() = dataStoreManager.webdavConfig

    /** finishedAt of the failed sync whose banner the user closed. */
    private val _dismissedSyncFailureAt = MutableStateFlow(0L)
    val dismissedSyncFailureAt: StateFlow<Long> = _dismissedSyncFailureAt.asStateFlow()

    fun dismissSyncFailure(finishedAt: Long) {
        _dismissedSyncFailureAt.value = finishedAt
    }

    private val _webdavOverview = MutableStateFlow<WebdavOverviewState>(WebdavOverviewState.Idle)
    val webdavOverview: StateFlow<WebdavOverviewState> = _webdavOverview.asStateFlow()
    private val _isDownloadingAllCloudBooks = MutableStateFlow(false)
    val isDownloadingAllCloudBooks: StateFlow<Boolean> = _isDownloadingAllCloudBooks.asStateFlow()

    fun loadWebdavOverview() {
        _webdavOverview.value = WebdavOverviewState.Loading
        viewModelScope.launch {
            _webdavOverview.value = webdavSyncManager.libraryOverview().fold(
                onSuccess = { WebdavOverviewState.Loaded(it) },
                onFailure = { WebdavOverviewState.Failed(it.message.orEmpty()) }
            )
        }
    }

    fun resetWebdavOverview() {
        if (!_isDownloadingAllCloudBooks.value) _webdavOverview.value = WebdavOverviewState.Idle
    }

    private val _supersededCloudCopies = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Cloud-only copies left behind by earlier edits, mapped to the local book that replaced them. */
    val supersededCloudCopies: StateFlow<Map<String, String>> = _supersededCloudCopies.asStateFlow()
    private val _blockedUploadIds = MutableStateFlow<Set<String>>(emptySet())
    /** Local books that stay off the cloud because their cloud copy was deleted. */
    val blockedUploadIds: StateFlow<Set<String>> = _blockedUploadIds.asStateFlow()

    fun loadCloudCopyState() {
        viewModelScope.launch {
            _supersededCloudCopies.value = runCatching { webdavSyncManager.supersededCloudCopies() }.getOrDefault(emptyMap())
            _blockedUploadIds.value = runCatching { webdavSyncManager.blockedUploadIds() }.getOrDefault(emptySet())
        }
    }

    fun cleanUpSupersededCloudCopies() {
        val owners = _supersededCloudCopies.value
        if (owners.isEmpty() || _uiState.value.isBookDeleteInProgress) return
        viewModelScope.launch {
            val copies = owners.keys.mapNotNull { bookRepository.getBookById(it) }
                .filter { it.isCloudOnly && it.filePath.isBlank() }
            webdavSyncManager.mergeSupersededCloudCopies(owners.filterKeys { id -> copies.any { it.id == id } })
            deleteBooks(copies, BookDeleteMode.LOCAL_AND_CLOUD) {
                loadCloudCopyState()
                if (_webdavOverview.value !is WebdavOverviewState.Idle) loadWebdavOverview()
            }
        }
    }

    fun reuploadBook(book: Book) {
        viewModelScope.launch {
            webdavSyncManager.requestReupload(listOf(book.id))
            _blockedUploadIds.value = _blockedUploadIds.value - book.id
            webdavSyncManager.fullSync()
            loadCloudCopyState()
        }
    }

    fun downloadAllCloudBooks() {
        val overview = (_webdavOverview.value as? WebdavOverviewState.Loaded)?.overview ?: return
        if (_isDownloadingAllCloudBooks.value || overview.remoteOnlyBookIds.isEmpty()) return
        _isDownloadingAllCloudBooks.value = true
        viewModelScope.launch {
            var failure: String? = null
            try {
                for (bookId in overview.remoteOnlyBookIds) {
                    val result = webdavSyncManager.downloadBook(bookId)
                    if (!result.success && failure == null) failure = result.message
                }
            } finally {
                _isDownloadingAllCloudBooks.value = false
            }
            failure?.let { _uiState.value = _uiState.value.copy(error = it) }
            loadWebdavOverview()
        }
    }


    /**
     * Paper color plus the key of the page this book was closed on, from one preferences read.
     * Hidden books never get a stored page.
     */
    internal suspend fun openingAppearance(
        book: Book,
        appIsDark: Boolean,
        display: com.huangder.lumibooks.ui.reader.ReaderOpeningDisplay?
    ): Pair<Int, com.huangder.lumibooks.ui.reader.ReaderOpeningSnapshotKey?> = withContext(Dispatchers.IO) {
        val preferences = dataStoreManager.readerPreferences(book.id).first()
        // The shelf item can lag the last progress write for a frame. Build the key from the
        // persisted row that saveOpeningSnapshot used, or a valid page is rejected by position.
        val snapshotBook = bookRepository.getBookById(book.id)
        val keyBook = snapshotBook ?: book
        val paperColor = preferences.resolveOpeningPaperColor(keyBook, appIsDark)
        val pageKey = display?.takeUnless { keyBook.isHidden || keyBook.isArchived || snapshotBook == null }
            ?.let { openingSnapshotStore.keyFor(keyBook, preferences, it) }
        com.huangder.lumibooks.ui.reader.traceOpeningSnapshot(
            when {
                display == null -> "open_key_skipped_display_unavailable"
                book.isHidden || book.isArchived -> "open_key_skipped_book_unavailable"
                pageKey == null -> "open_key_unavailable"
                else -> "open_key_ready"
            }
        )
        paperColor to pageKey
    }

    internal suspend fun loadOpeningPage(
        bookId: String,
        key: com.huangder.lumibooks.ui.reader.ReaderOpeningSnapshotKey
    ): android.graphics.Bitmap? = openingSnapshotStore.load(bookId, key).also {
        com.huangder.lumibooks.ui.reader.traceOpeningSnapshot(if (it == null) "open_page_miss" else "open_page_ready")
    }

    internal suspend fun warmRecentOpeningPage(
        bookId: String,
        display: com.huangder.lumibooks.ui.reader.ReaderOpeningDisplay
    ) = withContext(Dispatchers.IO) {
        val book = bookRepository.getBookById(bookId) ?: return@withContext
        if (book.isHidden || book.isArchived || book.isMissing) return@withContext
        val preferences = dataStoreManager.readerPreferences(bookId).first()
        if (preferences.renderMode != com.huangder.lumibooks.util.epub.EpubRenderMode.BOOK_LAYOUT) {
            return@withContext
        }
        com.huangder.lumibooks.ui.reader.EpubWebViewStartup.prepare(application, includeUiTasks = true)
        val key = openingSnapshotStore.keyFor(book, preferences, display) ?: return@withContext
        if (openingSnapshotStore.load(bookId, key) != null) {
            com.huangder.lumibooks.ui.reader.traceOpeningSnapshot("warm_page_ready")
        }
    }

    private companion object {
        const val READING_HISTORY_START_DATE = "1970-01-01"
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    private val initialLibraryValidationReady = MutableStateFlow(false)
    private val bookshelfSelection = MutableStateFlow<BookshelfSelection?>(null)
    internal val preparedBookshelf = combine(uiState, bookshelfSelection) { state, selection ->
        if (state.isLoading || !state.bookshelfLocationLoaded || !state.bookshelfLayoutModeLoaded ||
            !state.bookshelfSortLoaded ||
            !state.foldersLoaded || !state.tagsLoaded
        ) return@combine null
        val location = selection ?: state.savedBookshelfSelection()
        BookshelfListingInput(
            state.books, state.folders, state.bookFolderLinks, state.tags, state.bookTagLinks,
            location.folderId, location.filter
        ) to state.hiddenBooks
    }.filterNotNull()
        .distinctUntilChanged()
        .map { (input, hiddenBooks) ->
            PreparedBookshelf(
                BookshelfSelection(input.folderId, input.filter),
                hiddenBooks,
                tracePerformance("Lumi.library.shelf_listing") { input.prepare() }
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal fun setBookshelfSelection(selection: BookshelfSelection) {
        bookshelfSelection.value = selection
    }

    internal suspend fun warmInitialGridCovers(windowWidthPx: Int, homeIsVisible: () -> Boolean) {
        val shelf = preparedBookshelf.filterNotNull().first().listing
        warmGridCovers(shelf, windowWidthPx, homeIsVisible)
    }

    private suspend fun warmGridCovers(
        shelf: com.huangder.lumibooks.ui.bookshelf.BookshelfListing,
        windowWidthPx: Int,
        shouldContinue: () -> Boolean
    ) {
        val columns = uiState.value.bookshelfLayoutMode
        if (columns !in BookshelfLayout.Grid..BookshelfLayout.CompactGrid) return
        // Cover only the first two rows and let Coil reuse these decoded thumbnails in the grid.
        val width = windowWidthPx / columns
        if (width <= 0) return
        val firstBooks = (columns * 2 - shelf.folders.size).coerceAtLeast(0)
        for (book in shelf.books.take(firstBooks)) {
            if (!shouldContinue()) break
            val path = book.coverPath?.takeIf { it.isNotBlank() } ?: continue
            application.imageLoader.execute(
                ImageRequest.Builder(application)
                    .data(path)
                    .memoryCacheKey(bookCoverMemoryCacheKey(book.id, path))
                    .size(width, width * 4 / 3)
                    .scale(Scale.FILL)
                    .precision(Precision.INEXACT)
                    .build()
            )
        }
    }

    internal suspend fun prepareForFirstInteraction(
        windowWidthPx: Int,
        warmBookshelfCovers: Boolean
    ) {
        onStartupFrameDrawn()
        initialLibraryValidationReady.first { it }
        if (warmBookshelfCovers) {
            // A rendered error has no prepared listing to warm.
            val shelf = preparedBookshelf.value?.listing ?: return
            warmGridCovers(shelf, windowWidthPx) { true }
        }
    }

    internal val homeScreenState = flow {
        var overview = prepareHomeReadingOverview(emptyList())
        uiState.collect { state ->
            if (overview.books !== state.books) {
                overview = prepareHomeReadingOverview(state.books)
            }
            emit(state to overview)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState() to prepareHomeReadingOverview(emptyList()))
    private val libraryMaintenanceReady = MutableStateFlow(true)
    private var startupFrameDrawn = false
    private val folderPreviewInput = MutableStateFlow<FolderPreviewInput?>(null)
    private val _downloadedBooks = MutableSharedFlow<Book>(extraBufferCapacity = 1)
    private val coverRepairAttempted = mutableSetOf<String>()
    private val validatedCovers = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val pendingCoverRepairs = ArrayDeque<Book>()
    private var coverRepairJob: Job? = null
    /** The one collector feeding [HomeUiState.books]: the full library or the current search. */
    private var booksJob: Job? = null
    val downloadedBooks: SharedFlow<Book> = _downloadedBooks.asSharedFlow()

    // Importing several documents writes books and folder links one at a time. Defer preview
    // refreshes until the whole batch is complete so the cover collage is computed once.
    private var folderPreviewInitializationSuspended = false
    private val authorizedStorageMutex = authorizedStorageManager.operationMutex
    private var authorizedFolderSnapshotJob: Job? = null
    private var authorizedFolderRefreshJob: Job? = null

    private val dayLabels = listOf(
        application.getString(R.string.day_sunday),
        application.getString(R.string.day_monday),
        application.getString(R.string.day_tuesday),
        application.getString(R.string.day_wednesday),
        application.getString(R.string.day_thursday),
        application.getString(R.string.day_friday),
        application.getString(R.string.day_saturday)
    )

    init {
        observeFolderPreviewUpdates()
        loadBooks()
        loadTags()
        loadFolders()
        loadTodayReadingTime()
        loadAvatar()
        loadWeeklyData()
        loadWebdavSyncStatus()
        loadBookshelfLayoutMode()
        loadBookshelfSortMode()
        loadImportBooksLayoutMode()
        loadFolderBooksLayoutMode()
        loadFolderBooksSort()
        loadAuthorizedBookDirectories()
    }

    internal fun deferLibraryMaintenanceUntilFirstFrame() {
        if (!startupFrameDrawn) libraryMaintenanceReady.value = false
    }

    internal fun onStartupFrameDrawn() {
        startupFrameDrawn = true
        libraryMaintenanceReady.value = true
    }

    fun loadBooks() {
        // Each call used to add a collector without stopping the previous one, so every closed
        // search left another full-library pass running on each database change.
        booksJob?.cancel()
        booksJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                bookRepository.getAllBooks().collectLatest { books ->
                    val sortState = _uiState.value
                    val library = withContext(Dispatchers.Default) {
                        tracePerformance("Lumi.library.first_visible_books") {
                            val ordered = sortBooksForLibrary(books, sortState.sortBy, sortState.bookshelfCustomOrder.orEmpty())
                            val (hiddenBooks, visibleBooks) = ordered.partition { it.isHidden }
                            val (archivedBooks, sortedBooks) = visibleBooks.partition { it.isArchived }
                            LibrarySplit(
                                books = sortedBooks,
                                hiddenBooks = hiddenBooks,
                                archivedBooks = archivedBooks,
                                syncedBookIds = books.asSequence()
                                    .filter { it.remoteFileName != null }
                                    .mapTo(mutableSetOf()) { it.id }
                            )
                        }
                    }
                    val current = _uiState.value
                    // A saved sort or a drag can arrive while the library is being sorted off-main.
                    val sortChanged = current.sortBy != sortState.sortBy ||
                        current.bookshelfCustomOrder != sortState.bookshelfCustomOrder
                    val sortedBooks = if (sortChanged) sortBooks(library.books, current.sortBy) else library.books
                    _uiState.value = current.copy(
                        books = sortedBooks,
                        hiddenBooks = if (sortChanged) sortBooks(library.hiddenBooks, current.sortBy) else library.hiddenBooks,
                        archivedBooks = if (sortChanged) sortBooks(library.archivedBooks, current.sortBy) else library.archivedBooks,
                        syncedBookIds = library.syncedBookIds,
                        isLoading = false,
                        error = null
                    )
                    scheduleFolderPreviewInitialization(
                        books = sortedBooks,
                        folders = _uiState.value.folders,
                        links = _uiState.value.bookFolderLinks
                    )
                    libraryMaintenanceReady.first { it }
                    val missingCovers = withContext(Dispatchers.IO) {
                        tracePerformance("Lumi.library.cover_validation") {
                            books.filter { book ->
                                if (!book.format.supportsEpubFeatures || book.isMissing ||
                                    FileUtils.isCustomCover(book.coverPath)) return@filter false
                                // The library re-emits on every progress save; a cover file
                                // that decoded once is not opened again for the same path.
                                val coverKey = book.id + "|" + book.coverPath
                                if (coverKey in validatedCovers) return@filter false
                                val broken = book.coverPath.isNullOrBlank() || !File(book.coverPath).isFile ||
                                    BitmapFactory.Options().apply { inJustDecodeBounds = true }.let { options ->
                                        BitmapFactory.decodeFile(book.coverPath, options)
                                        options.outWidth <= 0 || options.outHeight <= 0
                                    }
                                if (!broken) validatedCovers.add(coverKey)
                                broken
                            }
                        }
                    }.filter { coverRepairAttempted.add(it.id) }
                    initialLibraryValidationReady.value = true
                    if (missingCovers.isNotEmpty()) {
                        pendingCoverRepairs.addAll(missingCovers)
                        if (coverRepairJob?.isActive != true) coverRepairJob = viewModelScope.launch {
                            while (pendingCoverRepairs.isNotEmpty()) {
                                val book = pendingCoverRepairs.removeFirst()
                                val path = try {
                                    extractOriginalCover(application, book)
                                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    null
                                } ?: continue
                                database.bookDao().updateCoverIfUnchanged(book.id, book.coverPath, path)
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                initialLibraryValidationReady.value = true
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    private fun loadTags() {
        viewModelScope.launch {
            combine(
                tagRepository.getAllTags(),
                tagRepository.getAllBookTagLinks()
            ) { tags, links ->
                tags to links
            }.collectLatest { (tags, links) ->
                _uiState.value = _uiState.value.copy(
                    tags = tags,
                    bookTagLinks = links,
                    tagsLoaded = true
                )
            }
        }
    }

    private fun loadFolders() {
        viewModelScope.launch {
            combine(
                folderRepository.getAllFolders(),
                folderRepository.getAllBookFolderLinks()
            ) { folders, links -> folders to links }
                .collectLatest { (folders, links) ->
                    _uiState.value = _uiState.value.copy(
                        folders = folders,
                        bookFolderLinks = links,
                        foldersLoaded = true
                    )
                    scheduleFolderPreviewInitialization(
                        books = _uiState.value.books,
                        folders = folders,
                        links = links
                    )
                }
        }
    }

    private data class FolderPreviewInput(
        val books: List<Book>,
        val folders: List<LibraryFolder>,
        val links: List<BookFolderLink>
    )

    /** Refreshes each folder's four-book cover snapshot after books or links change. */
    private fun scheduleFolderPreviewInitialization(
        books: List<Book>,
        folders: List<LibraryFolder>,
        links: List<BookFolderLink>
    ) {
        if (folderPreviewInitializationSuspended || _uiState.value.isLoading) return
        folderPreviewInput.value = FolderPreviewInput(books, folders, links)
    }

    private fun observeFolderPreviewUpdates() {
        viewModelScope.launch {
            folderPreviewInput.filterNotNull().collect { (books, folders, links) ->
                if (folders.isEmpty()) return@collect
                // Give the host a chance to close the gate if the repositories emit immediately.
                yield()
                libraryMaintenanceReady.first { it }
                val previews = withContext(Dispatchers.Default) {
                    FolderPreviewPlanner.selectBookIdsByFolder(books, folders, links)
                }
                for (folder in folders) {
                    if (folderPreviewInitializationSuspended) break
                    val previewIds = previews.getValue(folder.id)
                    if (previewIds != folder.previewBookIds.orEmpty()) {
                        folderRepository.refreshFolderPreview(folder.id, previewIds)
                    }
                }
            }
        }
    }

    private fun loadTodayReadingTime() {
        viewModelScope.launch {
            localDateChanges().collectLatest { today ->
                readingRepository.getTotalDurationByDate(today.toString()).collectLatest { duration ->
                    _uiState.value = _uiState.value.copy(todayReadingTime = duration ?: 0L)
                }
            }
        }
    }

    private fun loadAvatar() {
        viewModelScope.launch {
            dataStoreManager.avatarUri.collectLatest { uri ->
                _uiState.value = _uiState.value.copy(avatarUri = uri)
            }
        }
    }

    private fun loadAuthorizedBookDirectories() {
        viewModelScope.launch {
            dataStoreManager.authorizedBookDirectories.collectLatest { directories ->
                _uiState.value = _uiState.value.copy(authorizedBookDirectories = directories)
            }
        }
    }

    private fun loadWeeklyData() {
        viewModelScope.launch {
            localDateChanges().collectLatest { today ->
                combine(
                    dataStoreManager.dailyGoal,
                    readingRepository.getDailyTotalsBetween(READING_HISTORY_START_DATE, today.toString())
                ) { goal, dailyTotals ->
                    goal to dailyTotals
                }.map { (goal, dailyTotals) ->
                    val durationMap = dailyTotals.associate { it.date to it.totalDuration }
                    val startOfWeek = today.minusDays((today.dayOfWeek.value % 7).toLong())
                    val zone = ZoneId.systemDefault()
                    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                    val weeklyData = (0..6).map { i ->
                        val day = startOfWeek.plusDays(i.toLong())
                        val date = dateFormat.format(Date.from(day.atStartOfDay(zone).toInstant()))
                        DailyReading(date, durationMap[date] ?: 0L, dayLabels[i])
                    }
                    val streak = ReadingStreakCalculator.calculate(
                        dailyDurations = durationMap,
                        today = today,
                        goalDurationMs = goal * 60 * 1000L
                    )

                    Triple(goal, weeklyData, streak)
                }.flowOn(Dispatchers.Default).collectLatest { (goal, weeklyData, streak) ->
                    _uiState.value = _uiState.value.copy(
                        dailyGoal = goal,
                        weeklyData = weeklyData,
                        streakDays = streak
                    )
                }
            }
        }
    }

    private fun loadBookshelfLayoutMode() {
        viewModelScope.launch {
            // Read once: afterwards the bookshelf itself owns the live location.
            val location = dataStoreManager.bookshelfLocation.first()
            _uiState.value = _uiState.value.copy(
                bookshelfLastFilter = location.filter,
                bookshelfLastFolderId = location.folderId,
                bookshelfLocationLoaded = true
            )
        }
        viewModelScope.launch {
            dataStoreManager.spineItemPoses.collectLatest { poses ->
                _uiState.value = _uiState.value.copy(spinePoses = poses)
            }
        }
        viewModelScope.launch {
            dataStoreManager.spineSharpCovers.collectLatest { sharp ->
                _uiState.value = _uiState.value.copy(spineSharpCovers = sharp)
            }
        }
        viewModelScope.launch {
            dataStoreManager.bookshelfLayoutMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(
                    bookshelfLayoutMode = mode,
                    bookshelfLayoutModeLoaded = true
                )
            }
        }
    }

    fun saveBookshelfFilter(filter: String) {
        viewModelScope.launch { dataStoreManager.saveBookshelfFilter(filter) }
    }

    fun saveBookshelfFolder(folderId: String?) {
        viewModelScope.launch { dataStoreManager.saveBookshelfFolder(folderId) }
    }

    /** [pose] is "upright", "leaning" or "flat"; null returns the book to its automatic pose. */
    fun setSpinePose(itemId: String, pose: String?) {
        val poses = _uiState.value.spinePoses
        _uiState.value = _uiState.value.copy(spinePoses = if (pose == null) poses - itemId else poses + (itemId to pose))
        viewModelScope.launch { dataStoreManager.saveSpineItemPose(itemId, pose) }
    }

    fun setSpineSharpCovers(sharp: Boolean) {
        _uiState.value = _uiState.value.copy(spineSharpCovers = sharp)
        viewModelScope.launch { dataStoreManager.saveSpineSharpCovers(sharp) }
    }

    fun setBookshelfLayoutMode(mode: Int) {
        val normalizedMode = com.huangder.lumibooks.domain.model.BookshelfLayout.normalize(mode)
        _uiState.value = _uiState.value.copy(bookshelfLayoutMode = normalizedMode)
        viewModelScope.launch {
            dataStoreManager.saveBookshelfLayoutMode(normalizedMode)
        }
    }

    private fun loadImportBooksLayoutMode() {
        viewModelScope.launch {
            dataStoreManager.importBooksLayoutMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(importBooksLayoutMode = mode)
            }
        }
    }

    private fun loadFolderBooksLayoutMode() {
        viewModelScope.launch {
            dataStoreManager.folderBooksLayoutMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(folderBooksLayoutMode = mode)
            }
        }
    }

    fun setFolderBooksLayoutMode(mode: Int) {
        val normalizedMode = mode.coerceIn(1, 3)
        _uiState.value = _uiState.value.copy(folderBooksLayoutMode = normalizedMode)
        viewModelScope.launch {
            dataStoreManager.saveFolderBooksLayoutMode(normalizedMode)
        }
    }

    private fun loadFolderBooksSort() {
        viewModelScope.launch {
            dataStoreManager.folderBooksSortMode.collectLatest { stored ->
                val mode = FolderBooksSortMode.entries.firstOrNull { it.name == stored }
                    ?: FolderBooksSortMode.NAME
                _uiState.value = _uiState.value.copy(folderBooksSortMode = mode)
            }
        }
        viewModelScope.launch {
            dataStoreManager.folderBooksSortAscending.collectLatest { ascending ->
                _uiState.value = _uiState.value.copy(folderBooksSortAscending = ascending)
            }
        }
    }

    /** Switching the field adopts that field's natural direction (name/format asc, size/time desc). */
    fun setFolderBooksSortMode(mode: FolderBooksSortMode) {
        val ascending = mode.defaultAscending
        _uiState.value = _uiState.value.copy(
            folderBooksSortMode = mode,
            folderBooksSortAscending = ascending
        )
        viewModelScope.launch {
            dataStoreManager.saveFolderBooksSortMode(mode.name)
            dataStoreManager.saveFolderBooksSortAscending(ascending)
        }
    }

    fun setFolderBooksSortAscending(ascending: Boolean) {
        _uiState.value = _uiState.value.copy(folderBooksSortAscending = ascending)
        viewModelScope.launch {
            dataStoreManager.saveFolderBooksSortAscending(ascending)
        }
    }

    fun setImportBooksLayoutMode(mode: Int) {
        val normalizedMode = mode.coerceIn(1, 3)
        _uiState.value = _uiState.value.copy(importBooksLayoutMode = normalizedMode)
        viewModelScope.launch {
            dataStoreManager.saveImportBooksLayoutMode(normalizedMode)
        }
    }

    private fun loadWebdavSyncStatus() {
        viewModelScope.launch {
            webdavSyncManager.isSyncing.collectLatest { syncing ->
                _uiState.value = _uiState.value.copy(isWebdavSyncing = syncing)
            }
        }
        viewModelScope.launch {
            webdavSyncManager.downloadStates.collectLatest { states ->
                _uiState.value = _uiState.value.copy(downloadStates = states)
            }
        }
    }

    private fun loadBookshelfSortMode() {
        viewModelScope.launch {
            dataStoreManager.bookshelfSort.collectLatest { (stored, order, rowsByScene, stackedByScene) ->
                val sort = runCatching { SortBy.valueOf(stored) }.getOrDefault(SortBy.DATE_ADDED)
                val state = _uiState.value
                if (sort == state.sortBy && order == state.bookshelfCustomOrder &&
                    rowsByScene == state.spineRowsByScene && stackedByScene == state.spineStackedByScene
                ) {
                    if (!state.bookshelfSortLoaded) _uiState.value = state.copy(bookshelfSortLoaded = true)
                    return@collectLatest
                }
                _uiState.value = state.copy(
                    sortBy = sort,
                    bookshelfSortLoaded = true,
                    bookshelfCustomOrder = order,
                    spineRowsByScene = rowsByScene,
                    spineStackedByScene = stackedByScene,
                    books = sortBooksForLibrary(state.books, sort, order),
                    hiddenBooks = sortBooksForLibrary(state.hiddenBooks, sort, order),
                    archivedBooks = sortBooksForLibrary(state.archivedBooks, sort, order)
                )
            }
        }
    }

    fun downloadCloudBook(bookId: String) {
        viewModelScope.launch {
            val result = webdavSyncManager.downloadBook(bookId)
            if (result.success && result.book != null) {
                _downloadedBooks.emit(result.book)
            } else {
                _uiState.value = _uiState.value.copy(error = result.message)
            }
        }
    }

    /** Progress and the result are shown by the bookshelf sync banner, not a transient message. */
    fun syncWebdavNow() {
        viewModelScope.launch {
            webdavSyncManager.fullSync()
            if (_webdavOverview.value !is WebdavOverviewState.Idle) loadWebdavOverview()
        }
    }

    fun saveDailyGoal(minutes: Int) {
        viewModelScope.launch {
            dataStoreManager.saveDailyGoal(minutes)
            _uiState.value = _uiState.value.copy(dailyGoal = minutes)
        }
    }

    fun searchBooks(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
        if (query.isBlank()) {
            loadBooks()
        } else {
            // Typing replaces the previous query's collector instead of stacking another one.
            booksJob?.cancel()
            booksJob = viewModelScope.launch {
                bookRepository.searchBooks(query).collectLatest { books ->
                    val sortBy = _uiState.value.sortBy
                    val sortedBooks = withContext(Dispatchers.Default) {
                        sortBooks(books.filterNot { it.isHidden || it.isArchived }, sortBy)
                    }
                    _uiState.value = _uiState.value.copy(
                        books = sortedBooks,
                        isSearchActive = true
                    )
                }
            }
        }
    }

    fun setSearchActive(active: Boolean) {
        _uiState.value = _uiState.value.copy(isSearchActive = active)
        if (!active) {
            _uiState.value = _uiState.value.copy(searchQuery = "")
            loadBooks()
        }
    }

    fun setSortBy(sortBy: SortBy) {
        val sortedBooks = sortBooks(_uiState.value.books, sortBy)
        _uiState.value = _uiState.value.copy(
            sortBy = sortBy,
            books = sortedBooks,
            hiddenBooks = sortBooks(_uiState.value.hiddenBooks, sortBy),
            archivedBooks = sortBooks(_uiState.value.archivedBooks, sortBy)
        )
        scheduleFolderPreviewInitialization(
            books = sortedBooks,
            folders = _uiState.value.folders,
            links = _uiState.value.bookFolderLinks
        )
        viewModelScope.launch { dataStoreManager.saveBookshelfSortMode(sortBy.name) }
    }

    private fun sortBooks(books: List<Book>, sortBy: SortBy): List<Book> =
        sortBooksForLibrary(books, sortBy, _uiState.value.bookshelfCustomOrder.orEmpty())

    fun reorderBooks(orderedIds: List<String>) {
        val reordered = orderedIds.toHashSet()
        val rows = _uiState.value.spineRowsByScene.mapValues { (_, starts) -> starts - reordered }
        saveShelfOrder(orderedIds, rows.filterValues { it.isNotEmpty() })
    }

    internal fun reorderSpines(scene: String, arrangement: SpineArrangement) {
        val rows = _uiState.value.spineRowsByScene
        val visibleRows = rows[scene].orEmpty() + arrangement.rowsByItem
        val stacked = _uiState.value.spineStackedByScene
        // Items of this scene not on screen keep their stacking; visible ones take the new set.
        val sceneStacked = stacked[scene].orEmpty().filterNot { it in arrangement.order }.toSet() + arrangement.stacked
        val newStacked = (stacked + (scene to sceneStacked)).filterValues { it.isNotEmpty() }
        saveShelfOrder(arrangement.order, rows + (scene to visibleRows), newStacked)
    }

    private fun saveShelfOrder(
        orderedIds: List<String>,
        spineRowsByScene: Map<String, Map<String, Int>>,
        spineStackedByScene: Map<String, Set<String>>? = null
    ) {
        if (orderedIds.isEmpty()) return
        val state = _uiState.value
        val base = if (state.sortBy == SortBy.CUSTOM) {
            state.bookshelfCustomOrder.orEmpty()
        } else {
            (state.books + state.hiddenBooks + state.archivedBooks).map { it.id }
        }
        val order = mergeCustomOrder(base, orderedIds)
        val sortedBooks = sortBooksForLibrary(state.books, SortBy.CUSTOM, order)
        _uiState.value = state.copy(
            bookshelfCustomOrder = order,
            spineRowsByScene = spineRowsByScene,
            spineStackedByScene = spineStackedByScene ?: state.spineStackedByScene,
            sortBy = SortBy.CUSTOM,
            books = sortedBooks,
            hiddenBooks = sortBooksForLibrary(state.hiddenBooks, SortBy.CUSTOM, order),
            archivedBooks = sortBooksForLibrary(state.archivedBooks, SortBy.CUSTOM, order)
        )
        scheduleFolderPreviewInitialization(
            books = sortedBooks,
            folders = state.folders,
            links = state.bookFolderLinks
        )
        viewModelScope.launch {
            dataStoreManager.saveBookshelfCustomOrderAndSort(order, SortBy.CUSTOM.name, spineRowsByScene, spineStackedByScene)
        }
    }

    private class LibrarySplit(
        val books: List<Book>,
        val hiddenBooks: List<Book>,
        val archivedBooks: List<Book>,
        val syncedBookIds: Set<String>
    )

    fun insertBook(book: Book) {
        viewModelScope.launch {
            try {
                bookRepository.insertBook(book)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    /**
     * 异步导入书籍：文件复制 + EPUB/PDF/TXT解析 + 数据库插入
     * 全部在 Dispatchers.IO 上执行，不阻塞主线程
     */
    fun importBook(context: Context, uri: Uri, targetFolderId: String? = null) {
        importBooks(context, listOf(uri), targetFolderId)
    }

    fun importBooks(context: Context, uris: List<Uri>, targetFolderId: String? = null) {
        importDocumentsAsync(
            context = context,
            documents = uris.mapNotNull { uri ->
                val name = FileUtils.getBookImportName(context, uri) ?: return@mapNotNull null
                BookDocument(
                    uri = uri,
                    name = name,
                    sourceDocumentKey = authorizedStorageManager.documentKey(uri),
                    sourceLastModified = authorizedStorageManager.queryLastModified(context, uri),
                    sourceSize = runCatching { com.huangder.lumibooks.util.BookFileAccess.size(context, uri.toString()) }.getOrDefault(0L)
                )
            },
            copyIntoApp = true,
            targetFolderId = targetFolderId,
            groupByAuthorizedSource = false
        )
    }

    fun importAuthorizedBooks(
        context: Context,
        candidates: List<BookImportCandidate>,
        groupBySourceFolder: Boolean
    ) {
        importDocumentsAsync(
            context = context,
            documents = candidates.map { candidate ->
                BookDocument(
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
            },
            copyIntoApp = false,
            targetFolderId = null,
            groupByAuthorizedSource = groupBySourceFolder
        )
    }

    private fun importDocumentsAsync(
        context: Context,
        documents: List<BookDocument>,
        copyIntoApp: Boolean,
        targetFolderId: String?,
        groupByAuthorizedSource: Boolean
    ) {
        if (documents.isEmpty()) return
        folderPreviewInitializationSuspended = true
        viewModelScope.launch {
            val result = try {
                _uiState.value = _uiState.value.copy(importMessage = context.getString(R.string.importing))
                withContext(Dispatchers.IO) {
                    importDocuments(
                        context = context,
                        documents = documents,
                        copyIntoApp = copyIntoApp,
                        targetFolderId = targetFolderId,
                        groupByAuthorizedSource = groupByAuthorizedSource
                    )
                }
            } finally {
                folderPreviewInitializationSuspended = false
            }

            // The Room collectors may still be processing the per-document emissions. Read the
            // final persisted state so the one-time snapshot sees every book in this batch.
            val (books, folders, links) = withContext(Dispatchers.IO) {
                Triple(
                    bookRepository.getAllBooks().first(),
                    folderRepository.getAllFolders().first(),
                    folderRepository.getAllBookFolderLinks().first()
                )
            }
            scheduleFolderPreviewInitialization(
                books = sortBooks(books, _uiState.value.sortBy),
                folders = folders,
                links = links
            )
            _uiState.value = _uiState.value.copy(importMessage = result.toMessage(context))
        }
    }

    fun authorizeBookDirectory(
        context: Context,
        treeUri: Uri,
        onDiscovered: (List<BookImportCandidate>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                dataStoreManager.addAuthorizedBookDirectory(treeUri.toString())
                withContext(Dispatchers.IO) { discoverNewBooks(context, listOf(treeUri)) }
            }
            result.fold(
                onSuccess = { discovery ->
                    onDiscovered(discovery.documents.map { it.toCandidate() })
                    _uiState.value = _uiState.value.copy(
                        importMessage = discovery.messageWhenEmpty(context)
                    )
                },
                onFailure = { error ->
                    onDiscovered(emptyList())
                    _uiState.value = _uiState.value.copy(
                        importMessage = context.getString(R.string.import_failed, error.message.orEmpty())
                    )
                }
            )
        }
    }

    fun scanAuthorizedBookDirectories(
        context: Context,
        onDiscovered: (List<BookImportCandidate>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                val directories = dataStoreManager.authorizedBookDirectories.first().map(Uri::parse)
                if (directories.isEmpty()) {
                    return@runCatching BookDiscoveryResult(noAuthorizedDirectories = true)
                }
                withContext(Dispatchers.IO) { reconcileAuthorizedBooks(context, directories) }
            }
            result.fold(
                onSuccess = { discovery ->
                    onDiscovered(discovery.documents.map { it.toCandidate() })
                    _uiState.value = _uiState.value.copy(
                        importMessage = discovery.messageWhenEmpty(context)
                    )
                },
                onFailure = { error ->
                    onDiscovered(emptyList())
                    _uiState.value = _uiState.value.copy(
                        importMessage = context.getString(R.string.import_failed, error.message.orEmpty())
                    )
                }
            )
        }
    }

    /**
     * Starts observing the remembered content of the authorized folders so the folder-books page
     * can render without scanning. Existing installs have authorized folders but no snapshot yet,
     * so that single gap is filled with one background scan.
     */
    fun startAuthorizedFolderSnapshot(context: Context) {
        if (authorizedFolderSnapshotJob == null) {
            authorizedFolderSnapshotJob = viewModelScope.launch {
                withContext(Dispatchers.IO) { authorizedFolderSnapshotStore.load() }
                combine(
                    authorizedFolderSnapshotStore.snapshot,
                    bookRepository.getAllBooks(),
                    dataStoreManager.authorizedBookDirectories
                ) { snapshot, books, directories ->
                    // A revoked root must stay hidden even if an in-flight scan finishes later.
                    snapshot.copy(trees = snapshot.trees.filterKeys { it in directories }) to books
                }
                    .collectLatest { (snapshot, books) ->
                        _uiState.value = _uiState.value.copy(
                            authorizedFolderFiles = buildAuthorizedFolderFiles(snapshot, books),
                            authorizedFolderFolders = buildAuthorizedFolderFolders(snapshot)
                        )
                    }
            }
        }
        if (authorizedFolderRefreshJob?.isActive == true) return
        viewModelScope.launch {
            val snapshot = withContext(Dispatchers.IO) { authorizedFolderSnapshotStore.load() }
            val directories = runCatching { dataStoreManager.authorizedBookDirectories.first() }
                .getOrDefault(emptyList())
            if (directories.isNotEmpty() && directories.any { it !in snapshot.trees }) {
                refreshAuthorizedFolders(context)
            }
        }
    }

    /**
     * Re-runs the full authorized folder reconciliation in the background and remembers the new
     * content. The page keeps its current list and only reports the outcome through a toast.
     */
    fun refreshAuthorizedFolders(context: Context) {
        if (authorizedFolderRefreshJob?.isActive == true) return
        _uiState.value = _uiState.value.copy(
            authorizedFolderScanning = true,
            authorizedFolderMessage = null
        )
        authorizedFolderRefreshJob = viewModelScope.launch {
            val result = runCatching {
                val directories = dataStoreManager.authorizedBookDirectories.first().map(Uri::parse)
                if (directories.isEmpty()) {
                    null
                } else {
                    withContext(Dispatchers.IO) { reconcileAuthorizedBooks(context, directories) }
                }
            }
            val message = result.fold(
                onSuccess = { discovery ->
                    when {
                        discovery == null -> application.getString(
                            R.string.import_no_authorized_directory
                        )
                        discovery.linkedCount > 0 -> application.getString(
                            R.string.backup_linked_count, discovery.linkedCount, discovery.unresolvedCount
                        )
                        discovery.newFileCount > 0 -> application.getString(
                            R.string.import_folder_books_new_found,
                            discovery.newFileCount
                        )
                        discovery.inaccessibleDirectories > 0 -> application.getString(
                            R.string.import_directory_permission_lost
                        )
                        else -> application.getString(R.string.import_no_new_books)
                    }
                },
                onFailure = { error ->
                    application.getString(R.string.import_failed, error.message.orEmpty())
                }
            )
            _uiState.value = _uiState.value.copy(
                authorizedFolderScanning = false,
                authorizedFolderMessage = message
            )
        }
    }

    fun clearAuthorizedFolderMessage() {
        _uiState.value = _uiState.value.copy(authorizedFolderMessage = null)
    }

    /**
     * Resolves the books returned by the folder books page so the caller can continue into the
     * regular destination/import flow. Reads the remembered snapshot instead of scanning.
     */
    fun resolveAuthorizedFolderFiles(
        uris: Set<String>,
        onResolved: (List<AuthorizedFolderFile>) -> Unit
    ) {
        if (uris.isEmpty()) {
            onResolved(emptyList())
            return
        }
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                val snapshot = authorizedFolderSnapshotStore.load()
                val books = runCatching { bookRepository.getAllBooks().first() }
                    .getOrDefault(emptyList())
                buildAuthorizedFolderFiles(snapshot, books)
                    .filter { it.uri.toString() in uris }
            }
            onResolved(files)
        }
    }

    private fun buildAuthorizedFolderFiles(
        snapshot: AuthorizedFolderSnapshot,
        books: List<Book>
    ): List<AuthorizedFolderFile> {
        val result = mutableListOf<AuthorizedFolderFile>()
        val seen = mutableSetOf<String>()
        snapshot.trees.values.forEach { tree ->
            val bindingsByPath = authorizedStorageBindingsByPath(tree.treeUri, tree.directories)
            tree.documents.forEach { document: AuthorizedFolderDocumentSnapshot ->
                if (!seen.add(document.identity)) return@forEach
                val match = findMatchingAuthorizedBook(
                    documentKey = document.documentKey,
                    uri = document.documentUri,
                    sha256 = null,
                    books = books
                )
                result += AuthorizedFolderFile(
                    uri = Uri.parse(document.documentUri),
                    name = document.displayName,
                    treeUri = tree.treeUri,
                    folderName = tree.rootName,
                    relativeDirectory = document.relativeDirectory,
                    parentDocumentUri = document.parentDocumentUri,
                    documentKey = document.documentKey,
                    size = document.size,
                    lastModified = document.lastModified,
                    bindings = bindingsByPath[document.relativeDirectory.orEmpty()].orEmpty(),
                    isImported = match != null,
                    importedCoverPath = match?.coverPath
                )
            }
        }
        return result
    }

    private fun buildAuthorizedFolderFolders(
        snapshot: AuthorizedFolderSnapshot
    ): List<AuthorizedFolderFolder> {
        val result = mutableListOf<AuthorizedFolderFolder>()
        val seen = mutableSetOf<String>()
        for (tree in snapshot.trees.values) {
            for (directory in tree.directories) {
                val key = "${tree.treeUri}|${directory.relativePath.orEmpty()}"
                if (!seen.add(key)) continue
                result += AuthorizedFolderFolder(
                    treeUri = tree.treeUri,
                    name = directory.name.takeIf { it.isNotBlank() }
                        ?: directory.relativePath?.substringAfterLast('/').orEmpty(),
                    relativePath = directory.relativePath
                )
            }
        }
        return result
    }

    private suspend fun discoverNewBooks(
        context: Context,
        directories: List<Uri>
    ): BookDiscoveryResult {
        val documents = mutableListOf<BookDocument>()
        var inaccessibleDirectories = 0
        directories.forEach { treeUri ->
            runCatching {
                val scan = scanAuthorizedTree(context, treeUri)
                authorizedFolderSnapshotStore.replaceTree(
                    treeUri = treeUri,
                    scan = scan,
                    rootName = authorizedRootName(context, scan, treeUri)
                )
                documents += discoverBooks(context, treeUri, scan)
            }
                .onFailure {
                    inaccessibleDirectories++
                }
        }
        var existing = bookRepository.getAllBooks().first()
        var missingHashesChecked = false
        val newDocuments = mutableListOf<BookDocument>()
        documents.distinctBy {
            authorizedDocumentIdentity(it.sourceDocumentKey, it.uri.toString())
        }.forEach { document ->
            val uri = document.uri.toString()
            val directMatch = findMatchingAuthorizedBook(
                documentKey = document.sourceDocumentKey,
                uri = uri,
                sha256 = null,
                books = existing
            )
            if (directMatch != null) return@forEach

            val hash = runCatching { authorizedStorageManager.sha256(context, uri) }.getOrNull()
            if (hash != null && !missingHashesChecked) {
                existing = repairMissingSourceHashes(context, existing)
                missingHashesChecked = true
            }
            if (findMatchingAuthorizedBook(document.sourceDocumentKey, uri, hash, existing) == null) {
                newDocuments += document
            }
        }
        return BookDiscoveryResult(
            documents = newDocuments,
            inaccessibleDirectories = inaccessibleDirectories
        )
    }

    private suspend fun repairMissingSourceHashes(
        context: Context,
        books: List<Book>
    ): List<Book> = importPipeline.repairMissingSourceHashes(context, books)

    private fun discoverBooks(
        context: Context,
        treeUri: Uri,
        scan: AuthorizedStorageManager.ScanResult = authorizedStorageManager.scan(context, treeUri)
    ): List<BookDocument> {
        val sourceDirectoryName = authorizedRootName(context, scan, treeUri)
        val bindingsByPath = authorizedStorageBindingsByPath(
            treeUri = treeUri.toString(),
            directories = scan.directories.map { it.toSnapshot() }
        )
        return scan.documents.map { item ->
            BookDocument(
                uri = item.uri,
                name = item.name,
                sourceDirectoryUri = treeUri.toString(),
                sourceDirectoryName = sourceDirectoryName,
                sourceRelativeDirectory = item.relativeDirectory,
                sourceDirectoryDocumentUri = item.parentUri.toString(),
                sourceDocumentKey = item.documentKey,
                sourceLastModified = item.lastModified,
                sourceSize = item.size,
                sourceDirectoryBindings = bindingsByPath[item.relativeDirectory.orEmpty()].orEmpty()
            )
        }
    }

    private suspend fun scanAuthorizedTree(context: Context, treeUri: Uri): AuthorizedStorageManager.ScanResult {
        val scan = authorizedStorageManager.scan(context, treeUri)
        // Keep a granted root's library label when refreshing its physical contents.
        val rootFolder = folderRepository.getAllFolders().first().firstOrNull {
            it.storageDocumentUri == scan.rootUri.toString()
        } ?: return scan
        return scan.copy(directories = scan.directories.map {
            if (it.uri == scan.rootUri) it.copy(name = rootFolder.name) else it
        })
    }

    private fun authorizedRootName(
        context: Context,
        scan: AuthorizedStorageManager.ScanResult,
        treeUri: Uri
    ): String = scan.directories
        .firstOrNull { it.relativePath == null }
        ?.name
        ?.takeIf { it.isNotBlank() }
        ?: resolveAuthorizedDirectoryName(context, treeUri)

    /** Reconciles authorized documents with existing records without deleting user data. */
    private suspend fun reconcileAuthorizedBooks(
        context: Context,
        directories: List<Uri>
    ): BookDiscoveryResult = authorizedStorageMutex.withLock {
        val allDocuments = mutableListOf<BookDocument>()
        val allDirectories = mutableListOf<AuthorizedStorageManager.ScannedDirectory>()
        val scannedTreeUris = mutableSetOf<String>()
        var inaccessibleDirectories = 0
        var newFileCount = 0
        directories.forEach { treeUri ->
            runCatching {
                val scan = scanAuthorizedTree(context, treeUri)
                newFileCount += authorizedFolderSnapshotStore.replaceTree(
                    treeUri = treeUri,
                    scan = scan,
                    rootName = authorizedRootName(context, scan, treeUri)
                )
                allDirectories += scan.directories
                scannedTreeUris += treeUri.toString()
                ensureStorageFolders(scan)
                allDocuments += discoverBooks(context, treeUri, scan)
            }
                .onFailure { inaccessibleDirectories++ }
        }
        var existing = bookRepository.getAllBooks().first()
        val folders = folderRepository.getAllFolders().first()
        val foldersByStorageUri = folders.mapNotNull { folder ->
            folder.storageDocumentUri?.let { it to folder }
        }.toMap()

        // Rebind physical folders first so subsequent book reconciliation can resolve ownership.
        allDirectories.forEach { directory ->
            val folder = foldersByStorageUri[directory.uri.toString()] ?: return@forEach
            val parentFolderId = directory.parentUri?.toString()
                ?.let { parentUri -> foldersByStorageUri[parentUri]?.id }
            folderRepository.reconcileStorageFolder(
                folderId = folder.id,
                name = directory.name,
                storageTreeUri = directory.treeUri.toString(),
                storageDocumentUri = directory.uri.toString(),
                storageParentUri = directory.parentUri?.toString(),
                storageMissing = false
            )
            if (folder.parentId != parentFolderId) {
                folderRepository.reconcileFolderParent(
                    folderId = folder.id,
                    parentId = parentFolderId,
                    storageParentUri = directory.parentUri?.toString()
                )
            }
        }
        val scannedDocumentUris = allDirectories.mapTo(mutableSetOf()) { it.uri.toString() }
        folders.filter { it.storageTreeUri in scannedTreeUris && it.storageDocumentUri != null }
            .filter { it.storageDocumentUri !in scannedDocumentUris }
            .forEach { folderRepository.markStorageMissing(it.id, true) }
        folders.filter { it.storageTreeUri != null && it.storageTreeUri !in scannedTreeUris }
            .forEach { folderRepository.markStorageMissing(it.id, true) }
        val matchedIds = mutableSetOf<String>()
        var updatedCount = 0
        val newDocuments = mutableListOf<BookDocument>()
        val pendingLinks = mutableListOf<BookImportPipeline.Document>()
        var missingHashesChecked = false

        for (document in allDocuments.distinctBy {
            authorizedDocumentIdentity(it.sourceDocumentKey, it.uri.toString())
        }) {
            val uri = document.uri.toString()
            val directMatch = findMatchingAuthorizedBook(
                documentKey = document.sourceDocumentKey,
                uri = uri,
                sha256 = null,
                books = existing,
                claimedBookIds = matchedIds
            )
            val hash = if (directMatch == null ||
                shouldRefreshAuthorizedHash(directMatch, document.sourceLastModified)
            ) {
                runCatching { authorizedStorageManager.sha256(context, uri) }.getOrNull()
            } else {
                directMatch.sourceSha256
            }
            if (directMatch == null && hash != null && !missingHashesChecked) {
                existing = repairMissingSourceHashes(context, existing)
                missingHashesChecked = true
            }
            val match = directMatch ?: findMatchingAuthorizedBook(
                documentKey = document.sourceDocumentKey,
                uri = uri,
                sha256 = hash,
                books = existing,
                claimedBookIds = matchedIds
            )
            if (match == null) {
                val format = BookFormat.fromExtension(FileUtils.getFileExtension(document.name))
                val placeholder = format?.let { findCloudBookForImport(hash, it, existing) }
                if (placeholder?.needsBackupFile == true && matchedIds.add(placeholder.id)) {
                    pendingLinks += document.toPipelineDocument()
                    continue
                }
                newDocuments += document
                continue
            }

            matchedIds += match.id
            val oldDefaultTitle = match.sourceDisplayName
                ?.substringBeforeLast('.', match.sourceDisplayName)
                .orEmpty()
            val shouldUpdateTitle = oldDefaultTitle.isNotBlank() &&
                match.title == oldDefaultTitle
            val updated = match.copy(
                title = if (shouldUpdateTitle) document.name.substringBeforeLast('.') else match.title,
                filePath = if (match.format == BookFormat.MARKDOWN) match.filePath else document.uri.toString(),
                sourceUri = if (match.format == BookFormat.MARKDOWN) document.uri.toString() else match.sourceUri ?: document.uri.toString(),
                sourceDocumentKey = document.sourceDocumentKey,
                sourceParentUri = document.sourceDirectoryDocumentUri,
                sourceSha256 = if (match.format == BookFormat.MARKDOWN) match.sourceSha256 else hash ?: match.sourceSha256,
                sourceDisplayName = document.name,
                sourceLastModified = if (match.format == BookFormat.MARKDOWN) match.sourceLastModified else document.sourceLastModified,
                isMissing = false
            )
            if (updated != match) {
                bookRepository.updateBook(updated)
                updatedCount++
            }
            val physicalFolder = folders.firstOrNull {
                !it.storageDocumentUri.isNullOrBlank() &&
                    it.storageDocumentUri == document.sourceDirectoryDocumentUri
            }
            if (physicalFolder != null) {
                runCatching { folderRepository.moveBooks(setOf(match.id), physicalFolder.id) }
            }
        }

        val linked = if (pendingLinks.isEmpty()) 0 else importPipeline.import(
            context, pendingLinks, copyIntoApp = false, targetFolderId = null,
            groupByAuthorizedSource = false, attachMissingOnly = true
        ).imported
        var missingCount = 0
        existing.filter { it.id !in matchedIds && it.sourceParentUri != null }.forEach { book ->
            if (!book.isMissing && book.format != BookFormat.MARKDOWN) {
                bookRepository.updateBook(book.copy(isMissing = true))
                missingCount++
            }
        }
        BookDiscoveryResult(
            documents = newDocuments,
            inaccessibleDirectories = inaccessibleDirectories,
            updatedCount = updatedCount,
            missingCount = missingCount,
            newFileCount = newFileCount,
            linkedCount = linked,
            unresolvedCount = (existing.count { it.needsBackupFile } - linked).coerceAtLeast(0)
        )
    }

    private suspend fun ensureStorageFolders(scan: AuthorizedStorageManager.ScanResult) {
        val root = scan.directories.firstOrNull { it.relativePath == null } ?: return
        val byPath = scan.directories.associateBy { it.relativePath.orEmpty() }
        val rootBinding = FolderRepository.StorageBinding(
            name = root.name,
            treeUri = root.treeUri.toString(),
            documentUri = root.uri.toString(),
            parentUri = root.parentUri?.toString()
        )

        // Providers are free to return children in any order. Creating shallow paths first
        // makes the parent relationship deterministic and also ensures empty directories are
        // represented even when they contain no supported book files.
        scan.directories
            .sortedBy { it.relativePath?.count { ch -> ch == '/' } ?: -1 }
            .forEach { directory ->
                val bindings = directory.relativePath.orEmpty()
                    .split('/')
                    .filter(String::isNotBlank)
                    .runningFold("") { path, segment ->
                        if (path.isBlank()) segment else "$path/$segment"
                    }
                    .drop(1)
                    .mapNotNull { byPath[it] }
                    .map { item ->
                        FolderRepository.StorageBinding(
                            name = item.name,
                            treeUri = item.treeUri.toString(),
                            documentUri = item.uri.toString(),
                            parentUri = item.parentUri?.toString()
                        )
                    }
                // One malformed provider row must not prevent all other physical folders from
                // being reconciled. The associated book scan will still report the directory as
                // inaccessible if its contents cannot be read.
                runCatching {
                    val folder = folderRepository.getOrCreateFolderPath(
                        rootName = root.name,
                        relativeDirectory = directory.relativePath,
                        storageBindings = listOf(rootBinding) + bindings
                    )
                    check(
                        folderRepository.reconcileStorageFolder(
                            folderId = folder.id,
                            name = directory.name,
                            storageTreeUri = directory.treeUri.toString(),
                            storageDocumentUri = directory.uri.toString(),
                            storageParentUri = directory.parentUri?.toString(),
                            storageMissing = false
                        )
                    ) { "Unable to persist physical folder binding" }
                }.onFailure { error ->
                    Log.w(
                        "AuthorizedStorage",
                        "Unable to reconcile physical folder ${directory.relativePath ?: root.name}",
                        error
                    )
                }
            }
    }

    private fun resolveAuthorizedDirectoryName(context: Context, treeUri: Uri): String {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocument = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId)
        val displayName = runCatching {
            resolver.query(
                rootDocument,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
        return displayName ?: Uri.decode(treeId)
            .substringAfter(':', treeId)
            .trim('/')
            .substringAfterLast('/')
            .ifBlank { context.getString(R.string.bookshelf_title) }
    }

    suspend fun attachBackupFile(bookId: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val name = FileUtils.getBookImportName(application, uri) ?: return@withContext false
        importPipeline.import(
            context = application,
            documents = listOf(BookImportPipeline.Document(uri, name)),
            copyIntoApp = true,
            targetFolderId = null,
            groupByAuthorizedSource = false,
            manualBackupBookId = bookId
        ).imported == 1
    }

    private suspend fun importDocuments(
        context: Context,
        documents: List<BookDocument>,
        copyIntoApp: Boolean,
        targetFolderId: String?,
        groupByAuthorizedSource: Boolean
    ): ImportResult {
        val result = importPipeline.import(
            context = context,
            documents = documents.map { it.toPipelineDocument() },
            copyIntoApp = copyIntoApp,
            targetFolderId = targetFolderId,
            groupByAuthorizedSource = groupByAuthorizedSource
        )
        return ImportResult(imported = result.imported, skipped = result.skipped, failed = result.failed,
            failureMessage = result.outcomes.firstNotNullOfOrNull { it.failureMessage })
    }

    private data class BookDocument(
        val uri: Uri,
        val name: String,
        val sourceDirectoryUri: String? = null,
        val sourceDirectoryName: String? = null,
        val sourceRelativeDirectory: String? = null,
        val sourceDirectoryDocumentUri: String? = null,
        val sourceDocumentKey: String? = null,
        val sourceLastModified: Long = 0L,
        val sourceSize: Long = 0L,
        val sourceDirectoryBindings: List<FolderRepository.StorageBinding> = emptyList()
    ) {
        fun toCandidate() = BookImportCandidate(
            uri = uri,
            name = name,
            sourceDirectoryUri = sourceDirectoryUri,
            sourceDirectoryName = sourceDirectoryName,
            sourceRelativeDirectory = sourceRelativeDirectory,
            sourceDirectoryDocumentUri = sourceDirectoryDocumentUri,
            sourceDocumentKey = sourceDocumentKey,
            sourceLastModified = sourceLastModified,
            sourceSize = sourceSize,
            sourceDirectoryBindings = sourceDirectoryBindings
        )

        fun toPipelineDocument() = BookImportPipeline.Document(
            uri = uri,
            name = name,
            sourceDirectoryUri = sourceDirectoryUri,
            sourceDirectoryName = sourceDirectoryName,
            sourceRelativeDirectory = sourceRelativeDirectory,
            sourceDirectoryDocumentUri = sourceDirectoryDocumentUri,
            sourceDocumentKey = sourceDocumentKey,
            sourceLastModified = sourceLastModified,
            sourceSize = sourceSize,
            sourceDirectoryBindings = sourceDirectoryBindings
        )
    }

    private data class PendingAuthorizedDirectory(
        val documentId: String,
        val relativeDirectory: String?
    )

    private data class BookDiscoveryResult(
        val documents: List<BookDocument> = emptyList(),
        val inaccessibleDirectories: Int = 0,
        val noAuthorizedDirectories: Boolean = false,
        val updatedCount: Int = 0,
        val missingCount: Int = 0,
        /** Book files that appeared in the authorized folders compared with the last snapshot. */
        val linkedCount: Int = 0,
        val unresolvedCount: Int = 0,
        val newFileCount: Int = 0
    ) {
        fun messageWhenEmpty(context: Context): String? {
            if (documents.isNotEmpty()) return null
            return when {
                noAuthorizedDirectories -> context.getString(R.string.import_no_authorized_directory)
                inaccessibleDirectories > 0 -> context.getString(R.string.import_directory_permission_lost)
                updatedCount > 0 || missingCount > 0 -> context.getString(
                    R.string.import_refresh_summary,
                    updatedCount,
                    missingCount
                )
                else -> context.getString(R.string.import_no_new_books)
            }
        }
    }

    private data class ImportResult(
        val imported: Int = 0,
        val skipped: Int = 0,
        val failed: Int = 0,
        val inaccessibleDirectories: Int = 0,
        val noAuthorizedDirectories: Boolean = false,
        val failureMessage: String? = null
    ) {
        fun toMessage(context: Context): String = when {
            noAuthorizedDirectories -> context.getString(R.string.import_no_authorized_directory)
            failed > 0 -> listOfNotNull(context.getString(R.string.import_summary_with_failures, imported, failed), failureMessage).joinToString("\n")
            imported > 0 -> context.getString(R.string.import_summary, imported)
            inaccessibleDirectories > 0 -> context.getString(R.string.import_directory_permission_lost)
            else -> context.getString(R.string.import_no_new_books)
        }
    }

    fun clearImportMessage() {
        _uiState.value = _uiState.value.copy(importMessage = null, archiveNoticePending = false)
    }

    fun clearArchiveNotice() {
        _uiState.value = _uiState.value.copy(archiveNoticePending = false)
    }

    fun createAndAssignTag(bookId: String, rawName: String, parentId: String? = null) {
        if (!validateTagName(rawName)) return
        viewModelScope.launch {
            runCatching { tagRepository.createAndAssignTag(bookId, rawName, parentId) }
                .onSuccess { tag ->
                    if (tag == null) showTagMessage(application.getString(R.string.tag_name_exists))
                }
                .onFailure { showTagMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun setBookTag(bookId: String, tagId: String, isAssigned: Boolean) {
        viewModelScope.launch {
            runCatching {
                if (isAssigned) {
                    tagRepository.assignTag(bookId, tagId)
                } else {
                    tagRepository.removeTagFromBook(bookId, tagId)
                }
            }.onFailure { showTagMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun addTagToBooks(bookIds: Set<String>, tagId: String) {
        if (bookIds.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                bookIds.forEach { bookId -> tagRepository.assignTag(bookId, tagId) }
            }.onFailure { showTagMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun createAndAssignTagToBooks(bookIds: Set<String>, rawName: String) {
        if (bookIds.isEmpty() || !validateTagName(rawName)) return
        viewModelScope.launch {
            runCatching {
                val firstBookId = bookIds.first()
                val tag = tagRepository.createAndAssignTag(firstBookId, rawName)
                    ?: return@runCatching
                bookIds.asSequence()
                    .filterNot { it == firstBookId }
                    .forEach { bookId -> tagRepository.assignTag(bookId, tag.id) }
            }.onFailure { showTagMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun renameTag(tagId: String, rawName: String) {
        if (!validateTagName(rawName)) return
        viewModelScope.launch {
            runCatching { tagRepository.renameTag(tagId, rawName) }
                .onSuccess { renamed ->
                    if (!renamed) showTagMessage(application.getString(R.string.tag_name_exists))
                }
                .onFailure { showTagMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun deleteTag(tagId: String, deleteChildren: Boolean = false) {
        viewModelScope.launch {
            runCatching { tagRepository.deleteTag(tagId, deleteChildren) }
                .onFailure { showTagMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun clearTagMessage() {
        _uiState.value = _uiState.value.copy(tagMessage = null)
    }

    fun createFolder(
        rawName: String,
        parentId: String?,
        storageTreeUri: String? = null,
        onResult: (LibraryFolder?) -> Unit = {}
    ) {
        if (!validateFolderName(rawName)) {
            onResult(null)
            return
        }
        viewModelScope.launch {
            runCatching {
                authorizedStorageMutex.withLock {
                val folders = folderRepository.getAllFolders().first()
                val parent = parentId?.let { id -> folders.firstOrNull { it.id == id } }
                val explicitVirtual = storageTreeUri == ""
                val treeUri = if (explicitVirtual) null else storageTreeUri ?: parent?.storageTreeUri
                val physicalParentUri: Uri? = if (explicitVirtual) null else {
                    if (storageTreeUri != null) {
                        treeUri?.let { authorizedStorageManager.treeRootUri(Uri.parse(it)) }
                    } else {
                        parent?.storageDocumentUri?.let(Uri::parse)
                            ?: treeUri?.let { authorizedStorageManager.treeRootUri(Uri.parse(it)) }
                    }
                }
                if (physicalParentUri == null) {
                    folderRepository.createFolder(rawName, parentId)
                } else {
                    val createdUri = withContext(Dispatchers.IO) {
                        authorizedStorageManager.createDirectory(application, physicalParentUri, FolderNameValidator.clean(rawName))
                    }
                    val storedDocumentUri = authorizedStorageManager.documentUriUsingTree(
                        treeUri?.let(Uri::parse) ?: error("Missing authorized tree URI"),
                        createdUri
                    )
                    runCatching {
                        folderRepository.createFolder(
                            rawName = rawName,
                            parentId = parentId,
                            storageTreeUri = treeUri,
                            storageDocumentUri = storedDocumentUri.toString(),
                            storageParentUri = physicalParentUri.toString()
                        ) ?: error(application.getString(R.string.folder_name_exists))
                    }.onFailure {
                        // Do not leave an orphaned physical directory when Room rejects the name.
                        runCatching { DocumentsContract.deleteDocument(application.contentResolver, createdUri) }
                        throw it
                    }.getOrThrow()
                }
                }
            }
                .onSuccess { folder ->
                    if (folder == null) showFolderMessage(application.getString(R.string.folder_name_exists))
                    onResult(folder)
                }
                .onFailure {
                    showFolderMessage(it.message ?: application.getString(R.string.error))
                    onResult(null)
                }
        }
    }

    fun renameFolder(folderId: String, rawName: String, onResult: (Boolean) -> Unit = {}) {
        if (!validateFolderName(rawName)) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            runCatching {
                authorizedStorageMutex.withLock {
                    val folders = folderRepository.getAllFolders().first()
                    val folder = folders.firstOrNull { it.id == folderId }
                        ?: return@withLock false
                    val cleanName = FolderNameValidator.clean(rawName)
                    if (cleanName == folder.name) return@withLock true
                    // Reject conflicts before changing anything on disk.
                    if (folders.any {
                        it.id != folderId && it.parentId == folder.parentId &&
                            FolderNameValidator.normalized(it.name) == FolderNameValidator.normalized(cleanName)
                    }) return@withLock false
                    val documentUri = folder.storageDocumentUri?.let(Uri::parse)
                        ?: return@withLock folderRepository.renameFolder(folderId, cleanName)
                    val treeUri = folder.storageTreeUri?.let(Uri::parse)
                        ?: error("Missing authorized tree URI")
                    if (authorizedStorageManager.isTreeRoot(treeUri, documentUri)) {
                        // Keep the persisted SAF grant valid; only rename the library label.
                        return@withLock folderRepository.renameFolder(folderId, cleanName)
                    }
                    val before = withContext(Dispatchers.IO) {
                        authorizedStorageManager.scan(application, treeUri, documentUri)
                    }
                    val renamedUri = withContext(Dispatchers.IO) {
                        authorizedStorageManager.rename(application, documentUri, cleanName)
                    }
                    try {
                        val after = withContext(Dispatchers.IO) {
                            authorizedStorageManager.scan(application, treeUri, renamedUri)
                        }
                        val plan = AuthorizedFolderRenamePlan(before, after)
                        database.withTransaction {
                            check(folderRepository.renameFolder(folderId, cleanName)) {
                                application.getString(R.string.folder_name_exists)
                            }
                            folderRepository.getAllFolders().first().forEach { current ->
                                val updated = plan.rebind(current)
                                if (updated != current) {
                                    check(folderRepository.reconcileStorageFolder(
                                        folderId = current.id,
                                        name = updated.name,
                                        storageTreeUri = updated.storageTreeUri,
                                        storageDocumentUri = updated.storageDocumentUri,
                                        storageParentUri = updated.storageParentUri,
                                        storageMissing = updated.storageMissing
                                    )) { "Folder no longer exists" }
                                }
                            }
                            bookRepository.getAllBooks().first().forEach { current ->
                                val updated = plan.rebind(current)
                                if (updated != current) bookRepository.updateBook(updated)
                            }
                        }
                    } catch (error: Throwable) {
                        // Room rolls back all references together; restore the physical name too.
                        withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                            runCatching { authorizedStorageManager.rename(application, renamedUri, folder.name) }
                                .onFailure { error.addSuppressed(it) }
                        }
                        throw error
                    }
                    // Refresh the picker cache only after all book/folder bindings are current.
                    // Cache failure must never undo a committed rename.
                    runCatching {
                        withContext(Dispatchers.IO) {
                            val scan = scanAuthorizedTree(application, treeUri)
                            authorizedFolderSnapshotStore.replaceTree(
                                treeUri, scan, authorizedRootName(application, scan, treeUri)
                            )
                        }
                    }.onFailure { Log.w("AuthorizedStorage", "Unable to refresh renamed folder snapshot", it) }
                    true
                }
            }
                .onSuccess { renamed ->
                    if (!renamed) showFolderMessage(application.getString(R.string.folder_name_exists))
                    onResult(renamed)
                }
                .onFailure {
                    showFolderMessage(it.message ?: application.getString(R.string.error))
                    onResult(false)
                }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            runCatching { folderRepository.deleteFolderTree(folderId) }
                .onSuccess { coverPaths ->
                    withContext(Dispatchers.IO) {
                        FileUtils.deleteFolderCoverPaths(application, coverPaths)
                    }
                }
                .onFailure { showFolderMessage(it.message ?: application.getString(R.string.error)) }
        }
    }

    fun updateFolderCover(
        folder: LibraryFolder,
        uri: Uri,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            var newCoverPath: String? = null
            runCatching {
                newCoverPath = withContext(Dispatchers.IO) {
                    FileUtils.copyFolderCoverImage(application, uri, folder.id)
                } ?: error("Unable to copy the selected folder cover")
                check(folderRepository.updateFolderCover(folder.id, newCoverPath)) {
                    "Folder no longer exists"
                }
                withContext(Dispatchers.IO) {
                    FileUtils.deleteOtherFolderCustomCovers(application, folder.id, newCoverPath)
                }
            }.onSuccess {
                showFolderMessage(application.getString(R.string.folder_cover_updated))
                onResult(true)
            }.onFailure { error ->
                newCoverPath?.let { failedCover ->
                    withContext(Dispatchers.IO) {
                        FileUtils.deleteAppOwnedFile(application, failedCover)
                    }
                }
                showFolderMessage(error.message ?: application.getString(R.string.error))
                onResult(false)
            }
        }
    }

    fun removeFolderCover(folder: LibraryFolder, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                check(folderRepository.updateFolderCover(folder.id, null)) {
                    "Folder no longer exists"
                }
                withContext(Dispatchers.IO) {
                    FileUtils.deleteFolderCustomCover(application, folder.id)
                }
            }.onSuccess {
                showFolderMessage(application.getString(R.string.folder_cover_removed))
                onResult(true)
            }.onFailure { error ->
                showFolderMessage(error.message ?: application.getString(R.string.error))
                onResult(false)
            }
        }
    }

    fun moveFolder(
        folderId: String,
        targetParentId: String?,
        onResult: (FolderMoveResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                authorizedStorageMutex.withLock {
                val folders = folderRepository.getAllFolders().first()
                val source = folders.firstOrNull { it.id == folderId }
                    ?: return@runCatching FolderMoveResult.SourceNotFound
                val target = targetParentId?.let { id -> folders.firstOrNull { it.id == id } }
                if (source.storageDocumentUri != null) {
                    if (targetParentId != null && target?.storageDocumentUri == null) {
                        showFolderMessage(application.getString(R.string.folder_physical_move_blocked))
                        return@runCatching FolderMoveResult.InvalidTarget
                    }
                    val targetParentUri: Uri? = target?.storageDocumentUri?.let(Uri::parse)
                        ?: source.storageTreeUri?.let { authorizedStorageManager.treeRootUri(Uri.parse(it)) }
                    if (targetParentUri == null || source.storageParentUri.isNullOrBlank()) {
                        showFolderMessage(application.getString(R.string.folder_physical_move_blocked))
                        return@runCatching FolderMoveResult.InvalidTarget
                    }
                    val movedUri = withContext(Dispatchers.IO) {
                        authorizedStorageManager.move(
                            application,
                            Uri.parse(source.storageDocumentUri),
                            Uri.parse(source.storageParentUri),
                            targetParentUri
                        )
                    }
                    val result = folderRepository.moveFolder(folderId, targetParentId)
                    if (result != FolderMoveResult.Success) {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                authorizedStorageManager.move(application, movedUri, targetParentUri, Uri.parse(source.storageParentUri))
                            }
                        }
                    } else {
                        folderRepository.reconcileStorageFolder(
                            folderId = folderId,
                            name = source.name,
                            storageTreeUri = source.storageTreeUri,
                            storageDocumentUri = movedUri.toString(),
                            storageParentUri = targetParentUri.toString(),
                            storageMissing = false
                        )
                    }
                    result
                } else if (target?.storageDocumentUri != null) {
                    showFolderMessage(application.getString(R.string.folder_physical_move_blocked))
                    FolderMoveResult.InvalidTarget
                } else {
                    folderRepository.moveFolder(folderId, targetParentId)
                }
                }
            }
                .onSuccess { result ->
                    val message = when (result) {
                        FolderMoveResult.Success -> R.string.folder_relocation_success
                        FolderMoveResult.NoChange -> R.string.folder_relocation_no_change
                        FolderMoveResult.SourceNotFound -> R.string.folder_source_missing
                        FolderMoveResult.TargetNotFound -> R.string.folder_target_missing
                        FolderMoveResult.InvalidTarget -> R.string.folder_invalid_target
                        FolderMoveResult.DuplicateName -> R.string.folder_name_exists
                    }
                    showFolderMessage(application.getString(message))
                    onResult(result)
                }
                .onFailure { error ->
                    showFolderMessage(error.message ?: application.getString(R.string.error))
                }
        }
    }

    fun moveBooksToFolder(
        bookIds: Set<String>,
        targetFolderId: String?,
        allowCrossStorageMove: Boolean = false,
        onResult: (Boolean) -> Unit = {}
    ) {
        if (bookIds.isEmpty()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            runCatching {
                authorizedStorageMutex.withLock {
                val folders = folderRepository.getAllFolders().first()
                val books = bookRepository.getAllBooks().first().filter { it.id in bookIds }
                val target = targetFolderId?.let { id -> folders.firstOrNull { it.id == id } }
                val failures = mutableListOf<String>()
                var movedCount = 0
                books.forEach { book ->
                    try {
                        if (target == null) {
                            if (book.sourceParentUri != null) {
                                error(application.getString(R.string.folder_physical_move_blocked))
                            }
                            folderRepository.moveBooks(setOf(book.id), null)
                        } else if (target.storageDocumentUri == null) {
                            if (book.sourceParentUri != null) {
                                error(application.getString(R.string.folder_physical_move_blocked))
                            }
                            folderRepository.moveBooks(setOf(book.id), target.id)
                        } else {
                            val targetParent = Uri.parse(target.storageDocumentUri).let { documentUri ->
                                target.storageTreeUri
                                    ?.let { treeUri ->
                                        authorizedStorageManager.documentUriUsingTree(
                                            Uri.parse(treeUri),
                                            documentUri
                                        )
                                    }
                                    ?: documentUri
                            }
                            val isMarkdown = book.format == BookFormat.MARKDOWN
                            val sourceLocation = if (isMarkdown && book.sourceParentUri != null) book.sourceUri ?: book.filePath else book.filePath
                            val sourceIsAuthorized = book.sourceParentUri != null && sourceLocation.startsWith("content://")
                            if (!sourceIsAuthorized && !allowCrossStorageMove) {
                                error(application.getString(R.string.folder_cross_storage_confirmation))
                            }
                            val movedUri: Uri
                            val hash: String
                            if (sourceIsAuthorized) {
                                val sourceParent = Uri.parse(book.sourceParentUri).let { documentUri ->
                                    val treeUri = target.storageTreeUri?.let(Uri::parse)
                                    val sameTree = treeUri != null &&
                                        treeUri.authority == documentUri.authority &&
                                        runCatching {
                                            DocumentsContract.getTreeDocumentId(treeUri) ==
                                                DocumentsContract.getTreeDocumentId(documentUri)
                                        }.getOrDefault(false)
                                    if (sameTree) {
                                        authorizedStorageManager.documentUriUsingTree(treeUri, documentUri)
                                    } else {
                                        documentUri
                                    }
                                }
                                if (sourceParent == targetParent) {
                                    movedUri = Uri.parse(sourceLocation)
                                    hash = book.sourceSha256 ?: withContext(Dispatchers.IO) {
                                        authorizedStorageManager.sha256(application, sourceLocation)
                                    }
                                } else {
                                    movedUri = withContext(Dispatchers.IO) {
                                        runCatching {
                                            authorizedStorageManager.move(application, Uri.parse(sourceLocation), sourceParent, targetParent)
                                        }.getOrElse {
                                            authorizedStorageManager.copyThenDelete(
                                                application,
                                                sourceLocation,
                                                targetParent,
                                                book.sourceDisplayName ?: Uri.parse(sourceLocation).lastPathSegment.orEmpty(),
                                                expectedSha256 = runCatching {
                                                    authorizedStorageManager.sha256(application, sourceLocation)
                                                }.getOrNull()
                                            ).destinationUri
                                        }
                                    }
                                    hash = withContext(Dispatchers.IO) {
                                        authorizedStorageManager.sha256(application, movedUri.toString())
                                    }
                                }
                            } else {
                                check(FileUtils.isAppManagedBookLocation(application, book.filePath)) {
                                    application.getString(R.string.folder_physical_move_blocked)
                                }
                                val result = withContext(Dispatchers.IO) {
                                    val currentHash = authorizedStorageManager.sha256(application, book.filePath)
                                    authorizedStorageManager.copyThenDelete(
                                        application,
                                        book.filePath,
                                        targetParent,
                                        book.sourceDisplayName ?: FileUtils.getFileNameFromUri(application, Uri.parse(book.filePath))
                                            ?: java.io.File(book.filePath).name.takeIf { it.isNotBlank() }
                                            ?: book.title,
                                        expectedSha256 = currentHash,
                                        deleteSource = !isMarkdown
                                    )
                                }
                                movedUri = result.destinationUri
                                hash = result.sha256
                            }
                            val movedBook = book.copy(
                                filePath = if (isMarkdown) book.filePath else movedUri.toString(),
                                sourceUri = if (isMarkdown) movedUri.toString() else book.sourceUri,
                                sourceDocumentKey = authorizedStorageManager.documentKey(movedUri),
                                sourceParentUri = target.storageDocumentUri,
                                sourceSha256 = if (isMarkdown) book.sourceSha256 else hash,
                                sourceDisplayName = withContext(Dispatchers.IO) {
                                    authorizedStorageManager.queryDisplayName(application, movedUri)
                                } ?: book.sourceDisplayName,
                                isMissing = false
                            )
                            bookRepository.updateBook(movedBook)
                            folderRepository.moveBooks(setOf(book.id), target.id)
                        }
                        movedCount++
                    } catch (error: Throwable) {
                        failures += error.message ?: book.title
                    }
                }
                if (failures.isNotEmpty()) {
                    showFolderMessage(application.getString(R.string.folder_move_partial, movedCount, failures.size))
                }
                check(failures.isEmpty()) { failures.joinToString("; ") }
                }
            }.onSuccess {
                    scheduleFolderPreviewInitialization(
                        books = _uiState.value.books,
                        folders = _uiState.value.folders,
                        links = _uiState.value.bookFolderLinks
                    )
                    onResult(true)
                }
                .onFailure {
                    showFolderMessage(it.message ?: application.getString(R.string.error))
                    onResult(false)
                }
        }
    }

    /**
     * Returns whether moving these books to the target would copy files out of the app-managed
     * books directory. The UI uses this to show an explicit confirmation before the destructive
     * copy-and-delete operation begins.
     */
    fun requiresCrossStorageMoveConfirmation(bookIds: Set<String>, targetFolderId: String?): Boolean {
        val target = targetFolderId?.let { id -> _uiState.value.folders.firstOrNull { it.id == id } }
        if (target?.storageDocumentUri == null) return false
        return _uiState.value.books.any { book ->
            book.id in bookIds &&
                book.sourceParentUri == null &&
                FileUtils.isAppManagedBookLocation(application, book.filePath)
        }
    }

    /** Compatibility overload for existing callers that pass the completion lambda third. */
    fun moveBooksToFolder(
        bookIds: Set<String>,
        targetFolderId: String?,
        onResult: (Boolean) -> Unit
    ) = moveBooksToFolder(bookIds, targetFolderId, false, onResult)

    fun clearFolderMessage() {
        _uiState.value = _uiState.value.copy(folderMessage = null)
    }

    private fun validateFolderName(rawName: String): Boolean {
        if (FolderNameValidator.isValid(rawName)) return true
        val message = if (FolderNameValidator.clean(rawName).isEmpty()) {
            application.getString(R.string.folder_name_required)
        } else {
            application.getString(R.string.folder_name_too_long, FolderNameValidator.MAX_LENGTH)
        }
        showFolderMessage(message)
        return false
    }

    private fun showFolderMessage(message: String) {
        _uiState.value = _uiState.value.copy(folderMessage = message)
    }

    private fun validateTagName(rawName: String): Boolean {
        if (TagNameValidator.isValid(rawName)) return true
        val message = if (TagNameValidator.clean(rawName).isEmpty()) {
            application.getString(R.string.tag_name_required)
        } else {
            application.getString(R.string.tag_name_too_long, TagNameValidator.MAX_LENGTH)
        }
        showTagMessage(message)
        return false
    }

    private fun showTagMessage(message: String) {
        _uiState.value = _uiState.value.copy(tagMessage = message)
    }

    /**
     * 重新提取原始封面（用于移除自定义封面后恢复）
     * 在 Dispatchers.IO 上执行 parse，不阻塞主线程
     */
    fun updateCustomCover(book: Book, uri: Uri) {
        viewModelScope.launch {
            var newCoverPath: String? = null
            try {
                newCoverPath = withContext(Dispatchers.IO) {
                    FileUtils.copyCoverImage(application, uri, book.id)
                } ?: error("Unable to copy the selected cover image")

                bookRepository.updateBookMetadata(book.copy(coverPath = newCoverPath))
                withContext(Dispatchers.IO) {
                    FileUtils.deleteOtherCustomCovers(application, book.id, newCoverPath)
                }
            } catch (error: Exception) {
                newCoverPath?.let { failedCover ->
                    withContext(Dispatchers.IO) {
                        FileUtils.deleteAppOwnedFile(application, failedCover)
                    }
                }
                _uiState.value = _uiState.value.copy(error = error.message)
            }
        }
    }

    fun removeCustomCover(book: Book) {
        viewModelScope.launch {
            try {
                val originalCover = extractOriginalCover(application, book)
                bookRepository.updateBookMetadata(book.copy(coverPath = originalCover))
                withContext(Dispatchers.IO) {
                    FileUtils.deleteCustomCover(application, book.id)
                }
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(error = error.message)
            }
        }
    }

    fun reExtractCover(context: Context, book: Book) {
        viewModelScope.launch {
            try {
                val originalCover = extractOriginalCover(context.applicationContext, book)
                bookRepository.updateBookMetadata(book.copy(coverPath = originalCover))
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(error = error.message)
            }
        }
    }

    private suspend fun extractOriginalCover(context: Context, book: Book): String? {
        return withContext(Dispatchers.IO) {
            val parser = BookParserFactory.createParser(book.format, context)
            try {
                parser.extractCoverPath(book.filePath)
            } finally {
                runCatching { parser.close() }
            }
        }
    }

    fun deleteBook(
        book: Book,
        mode: BookDeleteMode = BookDeleteMode.LOCAL_ONLY,
        onFinished: ((removed: Boolean, message: String?) -> Unit)? = null
    ) {
        deleteBooks(listOf(book), mode) { message ->
            if (onFinished != null) {
                val removed = (message == null && !mode.keepsLocalBook) || bookRepository.getBookById(book.id) == null
                onFinished(removed, message)
            }
        }
    }

    fun deleteBooks(
        books: List<Book>,
        mode: BookDeleteMode = BookDeleteMode.LOCAL_ONLY,
        onFinished: (suspend (String?) -> Unit)? = null
    ) {
        val booksToDelete = books.distinctBy { it.id }
        if (booksToDelete.isEmpty() || _uiState.value.isBookDeleteInProgress) return
        if (!mode.keepsLocalBook) openingSnapshotStore.delete(booksToDelete.map { it.id })
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isBookDeleteInProgress = true)
            try {
                val failures = when (mode) {
                    BookDeleteMode.CLOUD_ONLY -> {
                        val uploaded = booksToDelete.filter { it.remoteFileName != null && !it.isCloudOnly }
                        val result = if (uploaded.isEmpty()) null else {
                            webdavSyncManager.deleteRemoteBooks(uploaded, detachLocal = true)
                        }
                        if (result == null || result.success) emptyList() else listOf(result.message)
                    }
                    BookDeleteMode.LOCAL_ONLY -> deleteBooksAndManagedData(booksToDelete, mode)
                    BookDeleteMode.LOCAL_AND_CLOUD -> {
                        val remoteBooks = booksToDelete.filter { it.remoteFileName != null }
                        val result = if (remoteBooks.isEmpty()) null else webdavSyncManager.deleteRemoteBooks(remoteBooks)
                        if (result == null || result.success) {
                            deleteBooksAndManagedData(booksToDelete, mode)
                        } else {
                            listOf(result.message)
                        }
                    }
                    BookDeleteMode.FORCE_LOCAL_AND_CLOUD -> {
                        var localFailures: List<String>? = null
                        val result = webdavSyncManager.deleteRemoteBooks(booksToDelete) {
                            localFailures = deleteBooksAndManagedData(booksToDelete, mode)
                        }
                        val failures = localFailures
                        when {
                            result.success -> failures.orEmpty()
                            failures == null -> listOf(result.message)
                            else -> failures + application.getString(R.string.force_delete_cloud_failed, result.message)
                        }
                    }
                }
                val message = failures.takeIf { it.isNotEmpty() }?.joinToString(separator = "\n")
                if (message != null) _uiState.value = _uiState.value.copy(error = message)
                onFinished?.invoke(message)
            } finally {
                _uiState.value = _uiState.value.copy(isBookDeleteInProgress = false)
            }
        }
    }

    private suspend fun deleteBooksAndManagedData(
        books: List<Book>,
        mode: BookDeleteMode
    ): List<String> {
        // Hidden books still own their files and covers; never delete what they share.
        val librarySnapshot = _uiState.value.books + _uiState.value.hiddenBooks + _uiState.value.archivedBooks
        val requestedIds = books.mapTo(mutableSetOf()) { it.id }
        val pathsUsedByRemainingBooks = librarySnapshot.asSequence()
            .filterNot { it.id in requestedIds }
            .map { it.filePath }
            .toSet()
        val deletedIds = mutableSetOf<String>()
        val failures = mutableListOf<String>()

        books.forEach { book ->
            val keepCloudPlaceholder = mode == BookDeleteMode.LOCAL_ONLY &&
                book.remoteFileName != null
            if (keepCloudPlaceholder && book.isCloudOnly) return@forEach
            try {
                val shouldDeletePhysicalFile = book.filePath.isNotBlank() &&
                    book.filePath !in pathsUsedByRemainingBooks
                if (shouldDeletePhysicalFile) {
                    val fileDeleted = if (mode.forcesLocalDelete) {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                FileUtils.deleteAppManagedBookFile(application, book.filePath)
                            }
                        }.getOrDefault(false)
                    } else {
                        withContext(Dispatchers.IO) {
                            FileUtils.deleteAppManagedBookFile(application, book.filePath)
                        }
                    }
                    if (!fileDeleted) {
                        if (mode.forcesLocalDelete) {
                            failures += application.getString(
                                R.string.force_delete_file_cleanup_failed,
                                book.title
                            )
                        } else {
                            error("Unable to delete the local file for ${book.title}")
                        }
                    }
                }

                if (keepCloudPlaceholder) {
                    bookRepository.markBookCloudOnly(book.id)
                    withContext(Dispatchers.IO) {
                        FileUtils.deleteTxtIndexCache(application, book.filePath)
                    }
                } else {
                    bookRepository.deleteBook(book)
                    deletedIds += book.id
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                failures += error.message ?: "Unable to delete ${book.title}"
            }
        }

        if (deletedIds.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                books.filter { it.id in deletedIds }.forEach { book ->
                    FileUtils.deleteCustomCover(application, book.id)
                    FileUtils.deleteTxtIndexCache(application, book.filePath)
                }

                books.asSequence()
                    .filter { it.id in deletedIds }
                    .mapNotNull { it.coverPath }
                    .distinct()
                    .filter { coverPath ->
                        librarySnapshot.none { it.id !in deletedIds && it.coverPath == coverPath }
                    }
                    .forEach { coverPath ->
                        FileUtils.deleteAppOwnedFile(application, coverPath)
                    }
            }

        }

        return failures
    }

    internal suspend fun previewBookMetadataRepairs(bookIds: Set<String>): List<BookMetadataSuggestion> =
        withContext(Dispatchers.IO) {
            bookIds.mapNotNull { id ->
                bookRepository.getBookById(id)?.let { previewBookMetadataRepair(application, it) }
            }
        }

    internal suspend fun applyBookMetadataRepairs(suggestions: List<BookMetadataSuggestion>): BookMetadataRepairResult =
        withContext(Dispatchers.IO) {
            var updated = 0
            var skipped = 0
            var failed = 0
            suggestions.forEach { suggestion ->
                try {
                    if (bookRepository.compareAndSetBookMetadata(suggestion.book, suggestion.title, suggestion.author)) {
                        updated++
                    } else {
                        skipped++
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.util.Log.w("BookMetadataRepair", "Unable to apply suggestion", error)
                    failed++
                }
            }
            BookMetadataRepairResult(updated, skipped, failed)
        }

    fun updateBook(book: Book) {
        viewModelScope.launch {
            try {
                bookRepository.updateBookMetadata(book)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
            }
        }
    }

    /**
     * Moves books into or out of the hidden library and reports the result as a snackbar.
     * [onDone] runs after the book lists reflect the change, or after a failure.
     */
    fun setBooksHidden(bookIds: Set<String>, hidden: Boolean, onDone: () -> Unit = {}) {
        if (bookIds.isEmpty()) return
        if (hidden) openingSnapshotStore.delete(bookIds)
        viewModelScope.launch {
            runCatching { bookRepository.setBooksHidden(bookIds, hidden) }
                .onSuccess {
                    val message = application.resources.getQuantityString(
                        if (hidden) R.plurals.hidden_library_hidden_message else R.plurals.hidden_library_unhidden_message,
                        bookIds.size,
                        bookIds.size
                    )
                    _uiState.value = _uiState.value.copy(importMessage = message)
                    // Room emits the new lists shortly after the write; wait so callers can
                    // drop their exit animation without the books reappearing in between.
                    kotlinx.coroutines.withTimeoutOrNull(1_000L) {
                        uiState.first { state ->
                            val stillOnOtherSide = if (hidden) state.books else state.hiddenBooks
                            stillOnOtherSide.none { it.id in bookIds }
                        }
                    }
                }
                .onFailure { _uiState.value = _uiState.value.copy(error = it.message) }
            onDone()
        }
    }

    fun archiveBook(bookId: String) {
        openingSnapshotStore.delete(setOf(bookId))
        viewModelScope.launch {
            try {
                bookRepository.setBooksArchived(listOf(bookId), true)
                _uiState.value = _uiState.value.copy(
                    importMessage = application.getString(R.string.archive_book_success),
                    archiveNoticePending = true
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(error = application.getString(R.string.archive_book_failed))
            }
        }
    }

    /** Adds the book to the to-read list, or takes it off when it is already there. */
    fun toggleWantToRead(book: Book) {
        val adding = !book.isWantToRead
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                database.bookDao().setWantToRead(book.id, if (adding) now else 0L, now)
                _uiState.value = _uiState.value.copy(
                    importMessage = application.getString(
                        if (adding) R.string.book_want_to_read_added else R.string.book_want_to_read_removed
                    )
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(error = error.message)
            }
        }
    }

    suspend fun latestBook(bookId: String): Book? = bookRepository.getBookById(bookId)

    /** Looks a book up across shelf, hidden and archived libraries. */
    fun findBook(bookId: String): Book? =
        _uiState.value.books.firstOrNull { it.id == bookId }
            ?: _uiState.value.hiddenBooks.firstOrNull { it.id == bookId }
            ?: _uiState.value.archivedBooks.firstOrNull { it.id == bookId }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

}

sealed interface WebdavOverviewState {
    data object Idle : WebdavOverviewState
    data object Loading : WebdavOverviewState
    data class Loaded(val overview: com.huangder.lumibooks.data.sync.WebdavLibraryOverview) : WebdavOverviewState
    data class Failed(val message: String) : WebdavOverviewState
}
