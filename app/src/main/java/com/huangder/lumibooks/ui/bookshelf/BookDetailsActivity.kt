package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.ui.icons.ControlIcon

import com.huangder.lumibooks.ui.components.LocalCollapsingPageTopInset
import com.huangder.lumibooks.ui.components.CollapsingPageScaffold

import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole

import com.huangder.lumibooks.domain.model.ActivityDuration
import com.huangder.lumibooks.ui.icons.AppIcons

import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.core.content.FileProvider
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.MainActivity
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookDeleteMode
import com.huangder.lumibooks.domain.model.DEFAULT_APP_ACCENT_HEX
import com.huangder.lumibooks.ui.components.ConfigurableActivityBack
import com.huangder.lumibooks.ui.components.CloudAwareBookDeleteDialog
import com.huangder.lumibooks.ui.components.EditInputDialog
import com.huangder.lumibooks.ui.components.LiquidGlassDialog
import com.huangder.lumibooks.ui.components.LiquidGlassDialogHost
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LiquidGlassTextButton
import com.huangder.lumibooks.ui.components.ProvideLiquidGlassBackdrop
import com.huangder.lumibooks.ui.home.HomeViewModel
import com.huangder.lumibooks.ui.home.needsBackupFile
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.effectiveAppTheme
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import com.huangder.lumibooks.ui.theme.rememberLiquidGlassCapability
import com.huangder.lumibooks.util.FileUtils
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import androidx.lifecycle.viewModelScope
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import com.huangder.lumibooks.ui.animation.finishWithPush

@AndroidEntryPoint
class BookDetailsActivity : ComponentActivity() {
    companion object {
        const val EXTRA_BOOK_ID = "bookId"
        fun start(context: Context, bookId: String) =
            context.startActivity(Intent(context, BookDetailsActivity::class.java).putExtra(EXTRA_BOOK_ID, bookId))
    }

    @Inject lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.huangder.lumibooks.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val bookId = intent.getStringExtra(EXTRA_BOOK_ID).orEmpty()
        val launchTheme = com.huangder.lumibooks.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val accent by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val font by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val transparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val hdr by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val eInk by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBack by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInk) false else when (darkMode) { "dark" -> true; "light" -> false; else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES }
            val capability = rememberLiquidGlassCapability(eInk, LocalView.current)
            val resolvedTheme = effectiveAppTheme(appTheme, capability)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = com.huangder.lumibooks.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                motionPreference = com.huangder.lumibooks.ui.theme.MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = resolvedTheme == "material3",
                appTheme = appTheme,
                lumiBackgroundScene = com.huangder.lumibooks.ui.theme.LumiBackgroundScene.SECONDARY,
                themePageGroup = com.huangder.lumibooks.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = accent,
                liquidGlassTransparency = transparency,
                liquidGlassHdrHighlightEnabled = hdr && !eInk,
                eInkMode = eInk,
                appFontSize = appFontSize,
                globalFontMode = font
            ) {
                ConfigurableActivityBack(predictiveBackEnabled = predictiveBack, onBack = { finishWithPush() })
                val dialogBackdrop = rememberLayerBackdrop()
                val controlsBackdrop = rememberLayerBackdrop()
                val activeDialogBackdrop = dialogBackdrop.takeIf { resolvedTheme == "liquid_glass" }
                val activeControlsBackdrop = controlsBackdrop.takeIf { resolvedTheme == "liquid_glass" }
                LiquidGlassDialogHost(modifier = Modifier.fillMaxSize(), backdrop = activeDialogBackdrop) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .then(activeDialogBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .then(activeControlsBackdrop?.let { Modifier.layerBackdrop(it) } ?: Modifier)
                                .background(AppColors.PageBg)
                        )
                        ProvideLiquidGlassBackdrop(activeControlsBackdrop) {
                            BookDetailsScreen(bookId = bookId, onBack = { finishWithPush() }, onOpenReader = { id ->
                                startActivity(Intent(this@BookDetailsActivity, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_BOOK_ID, id))
                                finish()
                            })
                        }
                    }
                }
            }
        }
    }
}

data class BookDetailsUiState(
    val book: Book? = null,
    val totalReadingTime: Long = 0L,
    val activeDays: Int = 0,
    val bookmarkCount: Int = 0,
    val noteCount: Int = 0,
    val isLoading: Boolean = true,
    val review: String = "",
    val reviewRating: Float = 0f,
    val activityDuration: ActivityDuration = ActivityDuration()
)

@dagger.hilt.android.lifecycle.HiltViewModel
class BookDetailsViewModel @Inject constructor(
    private val bookRepository: com.huangder.lumibooks.domain.repository.BookRepository,
    private val readingRepository: com.huangder.lumibooks.domain.repository.ReadingRepository,
    private val dataStoreManager: DataStoreManager
) : androidx.lifecycle.ViewModel() {
    private val _uiState = kotlinx.coroutines.flow.MutableStateFlow(BookDetailsUiState())
    val uiState = _uiState.asStateFlow()
    fun load(bookId: String) {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                kotlinx.coroutines.flow.combine(
                    bookRepository.getAllBooks(),
                    readingRepository.getActivityDurationByBookId(bookId),
                    readingRepository.getActiveDaysByBookId(bookId),
                    readingRepository.getBookmarksByBookId(bookId),
                    readingRepository.getNotesByBookId(bookId)
                ) { books, duration, days, bookmarks, notes -> BookDetailsUiState(books.firstOrNull { it.id == bookId }, duration.totalDuration, days, bookmarks.size, notes.count { !it.isInkStroke }, false, activityDuration = duration) },
                dataStoreManager.bookReview(bookId),
                dataStoreManager.bookReviewRating(bookId)
            ) { state, review, rating -> state.copy(review = review, reviewRating = rating) }
                .collect { _uiState.value = it }
        }
    }
}

@Composable
fun BookDetailsScreen(
    bookId: String,
    onBack: () -> Unit,
    onOpenReader: (String) -> Unit,
    detailsViewModel: BookDetailsViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel()
) {
    val details by detailsViewModel.uiState.collectAsState()
    val library by homeViewModel.uiState.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var tagsOpen by remember { mutableStateOf(false) }
    var moveOpen by remember { mutableStateOf(false) }
    var coverOpen by remember { mutableStateOf(false) }
    var deleteOpen by remember { mutableStateOf(false) }
    val blockedUploads by homeViewModel.blockedUploadIds.collectAsState()
    LaunchedEffect(bookId, details.book?.remoteFileName) { homeViewModel.loadCloudCopyState() }
    val context = LocalContext.current
    LaunchedEffect(bookId) { detailsViewModel.load(bookId) }
    val book = details.book ?: return
    val currentFolderId = library.bookFolderLinks.firstOrNull { it.bookId == book.id }?.folderId
    val folderName = currentFolderId?.let { id -> folderPath(library.folders, id).joinToString(" / ") { it.name } }
        ?: stringResource(R.string.library_root)
    val tags = library.bookTagLinks.filter { it.bookId == book.id }.mapNotNull { link -> library.tags.firstOrNull { it.id == link.tagId } }
    var coverTarget by remember { mutableStateOf<Book?>(null) }
    var pendingCrossStorageMove by remember { mutableStateOf<PendingCrossStorageBookMove?>(null) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        coverTarget?.let { target -> if (uri != null) homeViewModel.updateCustomCover(target, uri) }
        coverTarget = null
    }

    LaunchedEffect(library.folderMessage) {
        val message = library.folderMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        homeViewModel.clearFolderMessage()
    }

    fun completeBookMove(request: PendingCrossStorageBookMove, allowCrossStorageMove: Boolean) {
        homeViewModel.moveBooksToFolder(
            bookIds = request.bookIds,
            targetFolderId = request.targetFolderId,
            allowCrossStorageMove = allowCrossStorageMove
        ) { success ->
            if (success) {
                moveOpen = false
                Toast.makeText(
                    context,
                    context.getString(R.string.folder_move_success, request.bookIds.size, request.targetName),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    fun requestBookMove(targetFolderId: String?) {
        val targetName = targetFolderId
            ?.let { id -> library.folders.firstOrNull { it.id == id }?.name }
            ?: context.getString(R.string.library_root)
        val request = PendingCrossStorageBookMove(setOf(book.id), targetFolderId, false, targetName)
        if (homeViewModel.requiresCrossStorageMoveConfirmation(setOf(book.id), targetFolderId)) {
            pendingCrossStorageMove = request
        } else {
            completeBookMove(request, allowCrossStorageMove = false)
        }
    }

    CollapsingPageScaffold(
        title = stringResource(R.string.book_details),
        drawContentBehindHeader = true,
        bottomBarOverlay = true,
        bottomBarOverlayBackground = false,
        onBack = onBack,
        modifier = Modifier.fillMaxSize().background(AppColors.PageBg),
        bottomBar = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                FloatingDetailTag(
                    modifier = Modifier.navigationBarsPadding().padding(bottom = 12.dp),
                    onDelete = { if (!library.isBookDeleteInProgress) deleteOpen = true },
                    onEdit = { editing = true }, onMove = { moveOpen = true },
                    onNotes = { context.startActivity(Intent(context, BookNotesActivity::class.java).putExtra(BookNotesActivity.EXTRA_BOOK_ID, book.id)) },
                    onRead = { onOpenReader(book.id) }
                )
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = AppSpace.md, end = AppSpace.md, top = LocalCollapsingPageTopInset.current + 10.dp,
                bottom = com.huangder.lumibooks.ui.components.LocalCollapsingPageBottomInset.current + AppSpace.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpace.md)
        ) {
            item { BookHero(book, folderName, onCover = { coverOpen = true }) }
            item {
                MetricGrid(book, details.totalReadingTime, details.activeDays, details.bookmarkCount, details.noteCount)
                Text(stringResource(R.string.activity_duration_breakdown,
                    com.huangder.lumibooks.ui.components.activityDurationText(details.activityDuration.readingDuration),
                    com.huangder.lumibooks.ui.components.activityDurationText(details.activityDuration.listeningDuration)),
                    fontSize = AppType.Caption, color = AppColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpace.sm, vertical = AppSpace.sm), textAlign = TextAlign.Center)
            }
            item {
                ReviewEntryCard(details.review, details.reviewRating) {
                    BookReviewActivity.start(context, book.id, book.title, book.author, book.coverPath)
                }
            }
            item { com.huangder.lumibooks.ui.statistics.BookReadingArchive(book.id) }
            if (com.huangder.lumibooks.edition.editionHasReadingJournal) {
                item { com.huangder.lumibooks.edition.EditionBookJournalEntry(book.id) }
            }
            if (com.huangder.lumibooks.edition.editionHasForeignLanguageMode) {
                item { com.huangder.lumibooks.edition.EditionBookVocabularyEntry(book.id) }
            }
            item {
                InfoCard(
                    book,
                    folderName,
                    tags.joinToString { it.name },
                    onEdit = { editing = true },
                    onTags = { tagsOpen = true },
                    onMove = { moveOpen = true },
                    cloudRemoved = book.id in blockedUploads,
                    onReupload = { homeViewModel.reuploadBook(book) }
                )
            }
        }
    }

    if (editing) EditBookDialog(book, homeViewModel) { editing = false }
    if (tagsOpen) BookTagBottomSheet(library.tags, library.bookTagLinks.filter { it.bookId == book.id }.map { it.tagId }.toSet(), { tagsOpen = false }, { tag, checked -> homeViewModel.setBookTag(book.id, tag.id, checked) }, { name, parent -> homeViewModel.createAndAssignTag(book.id, name, parent) }, { tag, children -> homeViewModel.deleteTag(tag.id, children) }, bookId = book.id)
    if (moveOpen) FolderMoveSheet(library.folders, 1, currentFolderId, { moveOpen = false }, { name, parent -> homeViewModel.createFolder(name, parent) }) { target -> requestBookMove(target) }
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
    if (coverOpen) CustomCoverSourceSheet(book, { coverOpen = false }, { coverOpen = false; coverTarget = book; coverPicker.launch("image/*") }, { coverOpen = false; CoverSearchActivity.start(context, book.id, book.title) })
    if (deleteOpen) CloudAwareBookDeleteDialog(
        bookCount = 1,
        hasRemoteBooks = book.remoteFileName != null,
        hasLocalCopies = !book.isCloudOnly,
        onDismiss = { deleteOpen = false },
        onDelete = { mode: BookDeleteMode ->
            deleteOpen = false
            homeViewModel.deleteBook(book, mode) { removed, message ->
                if (message != null) {
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    homeViewModel.clearError()
                }
                if (removed) onBack()
            }
        }
    )
}

@Composable private fun BookHero(book: Book, folder: String, onCover: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(104.dp, 148.dp).clip(AppRoundedCornerShape(AppRadius.md)).clickable(onClick = onCover)) {
            if (book.coverPath != null) AsyncImage(ImageRequest.Builder(LocalContext.current).data(book.coverPath).build(), book.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(AppColors.BgGray), Alignment.Center) { Text(book.title.take(6), color = AppColors.TextSecondary, modifier = Modifier.padding(8.dp)) }
        }
        Spacer(Modifier.width(AppSpace.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(book.title, fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("${book.format.name} · ${book.author}", fontSize = AppType.Body, color = AppColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(folder, fontSize = AppType.Caption, color = AppColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(progress = { book.readingProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(AppRoundedCornerShape(3.dp)), color = AppColors.Accent, trackColor = AppColors.Divider)
            Text("${(book.readingProgress * 100).toInt()}%", fontSize = AppType.Caption, color = AppColors.Accent)
        }
    }
}

@Composable private fun MetricGrid(book: Book, duration: Long, days: Int, bookmarks: Int, notes: Int) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val metrics = listOf(
        stringResource(R.string.book_detail_progress) to AnnotatedString("${(book.readingProgress * 100).toInt()}%"),
        stringResource(R.string.book_detail_reading_time) to compactReadingDuration(duration, AppColors.TextSecondary),
        stringResource(R.string.book_detail_notes) to AnnotatedString(notes.toString()),
        stringResource(R.string.book_detail_bookmarks) to AnnotatedString(bookmarks.toString()),
        stringResource(R.string.book_detail_active_days) to AnnotatedString(days.toString()),
        stringResource(R.string.book_detail_file_size) to AnnotatedString(
            remember(book.filePath, book.remoteFileSize, locale) { fileSize(context, book, locale) }
        )
    )
    LiquidGlassSurface(AppRoundedCornerShape(AppRadius.lg), AppColors.CardBg, Modifier.fillMaxWidth(), contentScrimColor = Color.Transparent) {
        Column(Modifier.padding(AppSpace.sm)) { metrics.chunked(3).forEach { row -> Row(Modifier.fillMaxWidth()) { row.forEach { (label, value) -> Column(Modifier.weight(1f).padding(AppSpace.sm), horizontalAlignment = Alignment.CenterHorizontally) { Text(value, fontSize = AppType.Section, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary); Text(label, fontSize = AppType.Caption, color = AppColors.TextSecondary) } } } } }
    }
}

@Composable private fun InfoCard(
    book: Book, folder: String, tags: String, onEdit: () -> Unit, onTags: () -> Unit, onMove: () -> Unit,
    cloudRemoved: Boolean, onReupload: () -> Unit
) {
    val context = LocalContext.current
    LiquidGlassSurface(AppRoundedCornerShape(AppRadius.lg), AppColors.CardBg, Modifier.fillMaxWidth(), contentScrimColor = Color.Transparent) {
        Column {
            DetailRow(
                stringResource(R.string.book_detail_file_name),
                remember(book.filePath, book.remoteFileName, book.sourceDisplayName) {
                    fileName(context, book)
                },
                false
            )
            DetailRow(stringResource(R.string.book_title_label), book.title, true, onEdit)
            DetailRow(stringResource(R.string.book_author_label), book.author, true, onEdit)
            DetailRow(stringResource(R.string.book_detail_format), book.format.name, false)
            DetailRow(stringResource(R.string.book_detail_folder), folder, true, onMove)
            DetailRow(stringResource(R.string.add_tag), tags.ifBlank { stringResource(R.string.book_detail_none) }, true, onTags)
            DetailRow(
                stringResource(R.string.book_detail_storage),
                when {
                    book.needsBackupFile -> stringResource(R.string.backup_file_missing)
                    book.isCloudOnly -> stringResource(R.string.book_detail_cloud_only)
                    book.remoteFileName != null -> stringResource(R.string.book_detail_synced)
                    cloudRemoved -> stringResource(R.string.book_detail_cloud_removed)
                    else -> stringResource(R.string.book_detail_local)
                },
                cloudRemoved && !book.isCloudOnly && book.remoteFileName == null,
                onReupload
            )
            DetailRow(stringResource(R.string.book_detail_imported), dateText(book.createdAt), false)
            DetailRow(stringResource(R.string.book_detail_last_read), dateText(book.lastReadTime), false)
            LocationDetailRow(book.filePath)
            if (book.format.isWord && !book.isCloudOnly && !book.isMissing && book.filePath.isNotBlank()) {
                DetailRow(stringResource(R.string.word_share_original), book.format.name, true) {
                    shareWordOriginal(context, book)
                }
            }
        }
    }
}

private fun shareWordOriginal(context: Context, book: Book) {
    val location = book.filePath
    val mime = if (book.format == com.huangder.lumibooks.domain.model.BookFormat.DOCX) {
        com.huangder.lumibooks.domain.model.BookFormat.DOCX_MIME
    } else com.huangder.lumibooks.domain.model.BookFormat.DOC_MIME
    runCatching {
        val uri = if (com.huangder.lumibooks.util.BookFileAccess.isContentUri(location)) Uri.parse(location)
        else FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(location))
        val share = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, book.sourceDisplayName ?: book.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(share, context.getString(R.string.word_share_original)))
    }.onFailure {
        Toast.makeText(context, R.string.word_error_io, Toast.LENGTH_SHORT).show()
    }
}

/**
 * A card of its own so the review stands out. A written review shows three lines and tapping the card
 * expands it in place; the edit button opens the editor. With nothing written, the whole card opens it.
 */
@Composable internal fun ReviewEntryCard(review: String, rating: Float, onEdit: () -> Unit) {
    val shape = AppRoundedCornerShape(AppRadius.lg)
    val (actionColor, onActionColor) = reviewActionColors()
    val hasReview = review.isNotBlank() || rating > 0f
    val fullText = remember(review) { review.trim() }
    val preview = remember(review) { reviewPreviewText(review) }
    var expanded by rememberSaveable(review) { mutableStateOf(false) }
    var truncated by remember(review) { mutableStateOf(false) }
    // The collapsed preview joins paragraphs, so a multi-paragraph review can expand even when it fits.
    val canExpand = truncated || expanded || preview != fullText
    val tint = when {
        hasReview || LocalEInkMode.current -> Color.Transparent
        LocalIsDarkTheme.current -> actionColor.copy(alpha = 0.12f)
        else -> actionColor.copy(alpha = 0.07f)
    }
    val onCardClick: (() -> Unit)? = when {
        preview.isEmpty() -> onEdit
        canExpand -> ({ expanded = !expanded })
        else -> null
    }
    LiquidGlassSurface(shape, AppColors.CardBg, Modifier.fillMaxWidth(), contentScrimColor = Color.Transparent,
        onClick = onCardClick, interactive = false, pressFeedbackEnabled = false) {
        Column(
            Modifier
                .fillMaxWidth()
                // Expanding long reviews in one layout pass avoids resizing the
                // glass render target and relaying out the page on every spring frame.
                .clip(shape)
                .background(tint)
                .padding(AppSpace.md),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.book_review), Modifier.weight(1f), fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = AppColors.TextPrimary)
                ReviewEditButton(hasReview, actionColor, onActionColor, onEdit)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { index ->
                    ReviewStar((rating - index).coerceIn(0f, 1f), reviewStarEmptyColor, reviewStarFillColor, Modifier.size(18.dp))
                    if (index < 4) Spacer(Modifier.width(2.dp))
                }
                if (hasReview) {
                    Spacer(Modifier.width(AppSpace.sm))
                    val label = reviewRatingLabel(rating)
                    val primary = AppColors.TextPrimary
                    val secondary = AppColors.TextSecondary
                    val unrated = stringResource(R.string.book_review_unrated)
                    Text(
                        buildAnnotatedString {
                            if (label == null) {
                                withStyle(SpanStyle(color = secondary)) { append(unrated) }
                            } else {
                                withStyle(SpanStyle(color = primary, fontWeight = FontWeight.SemiBold)) { append(formatReviewScore(rating)) }
                                withStyle(SpanStyle(color = secondary)) { append(" · $label") }
                            }
                        },
                        fontSize = AppType.BodySmall
                    )
                }
            }
            if (preview.isNotEmpty()) {
                ReviewExcerpt(if (expanded) fullText else preview, expanded, actionColor) { truncated = true }
            } else {
                Text(
                    stringResource(if (hasReview) R.string.book_review_hint else R.string.book_review_subtitle),
                    fontSize = AppType.Caption,
                    color = AppColors.TextSecondary
                )
            }
        }
    }
}

@Composable private fun ReviewEditButton(hasReview: Boolean, actionColor: Color, onActionColor: Color, onClick: () -> Unit) {
    // Solid before the first review, quieter once there is one to edit. Glass keeps a neutral
    // pill for the quiet state: tinting glass at low alpha would wash out the accent text.
    val container = when {
        !hasReview -> actionColor
        LocalAppTheme.current == "liquid_glass" -> null
        else -> actionColor.copy(alpha = 0.12f)
    }
    val content = if (hasReview) actionColor else onActionColor
    LiquidGlassButton(onClick = onClick, tintedColor = container, contentColor = content) {
        ControlIcon(AppIcons.PencilSimple, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(AppSpace.xs))
        Text(
            stringResource(if (hasReview) R.string.book_review_edit else R.string.book_review_write),
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable private fun ReviewExcerpt(text: String, expanded: Boolean, accent: Color, onTruncated: () -> Unit) {
    val barColor = accent.copy(alpha = 0.6f)
    Text(
        text,
        onTextLayout = { if (!expanded && it.hasVisualOverflow) onTruncated() },
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val barWidth = 3.dp.toPx()
                val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) size.width - barWidth else 0f
                drawRoundRect(barColor, Offset(x, 0f), Size(barWidth, size.height), CornerRadius(barWidth / 2f))
            }
            .padding(start = 3.dp + AppSpace.sm),
        fontSize = AppType.BodySmall,
        lineHeight = AppType.BodySmall * 1.6f,
        fontFamily = resolveAppFontFamily(KaiTi),
        color = AppColors.TextPrimary,
        maxLines = if (expanded) Int.MAX_VALUE else 3,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable private fun LocationDetailRow(filePath: String) {
    val location = readableBookLocation(
        filePath = filePath,
        internalStorageLabel = stringResource(R.string.book_detail_internal_storage),
        unknownLabel = stringResource(R.string.book_detail_unknown)
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpace.md, vertical = 14.dp)
    ) {
        Text(
            stringResource(R.string.book_detail_location),
            fontSize = AppType.Body,
            color = AppColors.TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            location,
            modifier = Modifier.fillMaxWidth(),
            fontSize = AppType.BodySmall,
            color = AppColors.TextSecondary
        )
    }
}

@Composable internal fun DetailRow(label: String, value: String, clickable: Boolean, onClick: () -> Unit = {}) {
    val textMeasurer = rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val labelStyle = TextStyle(fontSize = AppType.Body)
    val valueStyle = TextStyle(fontSize = AppType.BodySmall)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = AppSpace.md, vertical = 14.dp)
    ) {
        val gap = 16.dp
        val availableWidthPx = with(density) { maxWidth.toPx() }
        val labelWidthPx = remember(label, labelStyle) {
            textMeasurer.measure(label, style = labelStyle, maxLines = 1).size.width.toFloat()
        }
        val valueWidthPx = remember(value, valueStyle) {
            textMeasurer.measure(value, style = valueStyle, maxLines = 1).size.width.toFloat()
        }
        val stack = shouldStackDetailRow(
            labelWidthPx = labelWidthPx,
            valueWidthPx = valueWidthPx,
            availableWidthPx = availableWidthPx,
            gapWidthPx = with(density) { gap.toPx() }
        )
        if (stack) {
            Column(Modifier.fillMaxWidth()) {
                Text(label, style = labelStyle, color = AppColors.TextPrimary)
                Spacer(Modifier.height(6.dp))
                Text(
                    value,
                    style = valueStyle,
                    color = AppColors.TextSecondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = labelStyle, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(gap))
                Text(
                    value,
                    style = valueStyle,
                    color = AppColors.TextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

internal fun shouldStackDetailRow(
    labelWidthPx: Float,
    valueWidthPx: Float,
    availableWidthPx: Float,
    gapWidthPx: Float
): Boolean = labelWidthPx + valueWidthPx + gapWidthPx > availableWidthPx

@Composable private fun FloatingDetailTag(modifier: Modifier, onDelete: () -> Unit, onEdit: () -> Unit, onMove: () -> Unit, onNotes: () -> Unit, onRead: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val shape = AppRoundedCornerShape(32.dp)
    LiquidGlassSurface(
        shape,
        AppColors.CardBg,
        modifier.clip(shape),
        controlEdge = true,
        contentScrimColor = if (isDark) Color.Black.copy(alpha = .22f) else Color.White.copy(alpha = .28f)
    ) {
        Row(
            Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TagIcon(AppIcons.Trash, stringResource(R.string.delete), onDelete)
            TagIcon(AppIcons.PencilSimple, stringResource(R.string.book_detail_edit), onEdit)
            TagIcon(AppIcons.FolderSimple, stringResource(R.string.move_to_folder), onMove)
            TagIcon(AppIcons.Bookmark.regular, stringResource(R.string.bookmarks_notes), onNotes)
            ReadTagAction(onRead)
        }
    }
}

@Composable private fun TagIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    LiquidGlassIconButton(
        icon,
        description,
        onClick,
        size = 46.dp,
        iconSize = 21.dp,
        contentColor = if (isDark) Color.White else Color.Black,
        normalContainerColor = if (isDark) Color(0xFF202023) else Color(0xFFF6F6F8),
        liquidContainerColor = if (isDark) Color(0xFF171719) else Color(0xFFF7F7F9),
        liquidScrimColor = if (isDark) Color.Black.copy(alpha = .34f) else Color.White.copy(alpha = .62f)
    )
}

@Composable private fun ReadTagAction(onClick: () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    LiquidGlassSurface(
        controlEdge = true,
        shape = AppRoundedCornerShape(23.dp),
        fallbackColor = if (isDark) Color(0xFF202023) else Color(0xFFF6F6F8),
        contentScrimColor = if (isDark) Color.Black.copy(alpha = .34f) else Color.White.copy(alpha = .62f),
        onClick = onClick,
        modifier = Modifier.width(92.dp).height(46.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            ControlIcon(
                AppIcons.BookOpen,
                contentDescription = null,
                tint = if (isDark) Color.White else Color.Black,
                modifier = Modifier.size(20.dp)
            )
            Text(
                stringResource(R.string.book_detail_read),
                color = if (isDark) Color.White else Color.Black,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable private fun EditBookDialog(book: Book, viewModel: HomeViewModel, onDismiss: () -> Unit) {
    LiquidGlassDialog(onDismissRequest = onDismiss, backgroundScrimColor = Color.Transparent) {
        EditInputDialog(stringResource(R.string.edit_book_info), listOf(Triple(stringResource(R.string.book_title_label), "", book.title), Triple(stringResource(R.string.book_author_label), "", book.author)), onDismiss, { values -> viewModel.updateBook(book.copy(title = values.getOrElse(0) { book.title }, author = values.getOrElse(1) { book.author })); onDismiss() })
    }
}

private fun fileSize(context: Context, book: Book, locale: Locale): String {
    val sizeBytes = when {
        book.remoteFileSize > 0 -> book.remoteFileSize
        book.filePath.startsWith("content://") -> queryOpenable(context, book.filePath, OpenableColumns.SIZE)?.toLongOrNull()
        else -> runCatching { File(book.filePath).length() }.getOrNull()?.takeIf { it > 0 }
    }
    return sizeBytes?.let { FileUtils.formatFileSize(it, decimalPlaces = 2, locale = locale) } ?: "?"
}

private fun fileName(context: Context, book: Book): String {
    book.remoteFileName?.takeIf { book.isCloudOnly }?.let { return cleanDisplayName(it) }

    // Authorized-folder scans already read the provider's real display name. Prefer this
    // persisted value because some DocumentsProviders return an inconsistent/garbled name
    // when queried again from the detail page.
    book.sourceDisplayName
        ?.takeIf { it.isNotBlank() }
        ?.let { return cleanDisplayName(it) }

    if (!book.filePath.startsWith("content://")) {
        return File(book.filePath).name.ifBlank { book.title }
    }

    queryOpenable(context, book.filePath, OpenableColumns.DISPLAY_NAME)
        ?.takeIf { it.isNotBlank() }
        ?.let { return cleanDisplayName(it) }

    // Never expose the raw content URI as a user-facing file name. A readable title is
    // preferable when a provider temporarily refuses metadata access.
    return book.title.ifBlank { "book" }
}

private fun cleanDisplayName(value: String): String {
    val decoded = runCatching { Uri.decode(value) }.getOrDefault(value)
    return decoded.substringAfterLast('/').substringAfterLast('\\').ifBlank { value }
}

private fun queryOpenable(context: Context, uriString: String, column: String): String? = runCatching {
    context.contentResolver.query(Uri.parse(uriString), arrayOf(column), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
    }
}.getOrNull()

private fun dateText(timestamp: Long): String = if (timestamp <= 0) "-" else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))

private fun readableBookLocation(filePath: String, internalStorageLabel: String, unknownLabel: String): String {
    if (filePath.isBlank()) return unknownLabel

    val decodedPath = Uri.decode(filePath).replace('\\', '/')
    if (decodedPath.startsWith("content://com.android.externalstorage.documents/")) {
        val documentId = decodedPath.substringAfter("/document/", missingDelimiterValue = "")
        if (documentId.startsWith("primary:")) {
            return "$internalStorageLabel/${documentId.substringAfter(':').trimStart('/')}"
        }
    }

    val normalizedPath = decodedPath.removePrefix("file://")
    val storageRoot = listOf("/storage/emulated/0", "/mnt/sdcard", "/sdcard")
        .firstOrNull { normalizedPath == it || normalizedPath.startsWith("$it/") }
    return if (storageRoot != null) {
        internalStorageLabel + normalizedPath.removePrefix(storageRoot)
    } else {
        normalizedPath
    }
}

internal fun compactReadingDuration(durationMillis: Long, unitColor: Color): AnnotatedString {
    val totalMinutes = java.util.concurrent.TimeUnit.MILLISECONDS.toMinutes(durationMillis)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val values = when {
        hours > 0 -> listOf(hours to "H", minutes to "M")
        minutes > 0 -> listOf(minutes to "M")
        else -> listOf(java.util.concurrent.TimeUnit.MILLISECONDS.toSeconds(durationMillis) to "S")
    }
    return buildAnnotatedString {
        values.forEachIndexed { index, (value, unit) ->
            if (index > 0) append(' ')
            append(value.toString())
            withStyle(SpanStyle(fontSize = 10.sp, color = unitColor, fontWeight = FontWeight.Medium)) {
                append(unit)
            }
        }
    }
}
