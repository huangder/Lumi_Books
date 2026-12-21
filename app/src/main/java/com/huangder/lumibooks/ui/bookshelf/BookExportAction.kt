package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.remote.RemoteBookFiles
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.ui.components.AppBottomSheet
import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import com.huangder.lumibooks.ui.components.AppDialogActions
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.components.appSheetMaxHeight
import com.huangder.lumibooks.ui.components.appSheetPadding
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.util.BookFileAccess
import com.huangder.lumibooks.util.FileUtils
import com.huangder.lumibooks.util.markdown.MarkdownSnapshotStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.OutputStream
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun rememberBookExportAction(): (List<Book>) -> Unit {
    val viewModel: BookExportViewModel = hiltViewModel()
    val discovery = discovery()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result -> viewModel.save(result.data?.data.takeIf { result.resultCode == Activity.RESULT_OK }) }

    if (viewModel.showDestinationSheet) {
        BookExportDestinationSheet(
            onDismiss = viewModel::dismissDestinationSheet,
            onSave = {
                scope.launch { viewModel.export(share = false) { launcher.launch(it) } }
            },
            onShare = {
                scope.launch { viewModel.export(share = true) { context.startActivity(it) } }
            }
        )
    }
    return { books ->
        discovery.read(NewFeature.BOOK_EXPORT)
        viewModel.requestDestination(books)
    }
}

@Composable
private fun BookExportDestinationSheet(
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        val buttonTint = if (LocalAppTheme.current == "liquid_glass") null else AppColors.BgGray
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = appSheetMaxHeight())
                .verticalScroll(rememberScrollState())
                .padding(appSheetPadding()),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            AppSheetHeader(title = stringResource(R.string.book_export_action), onClose = onDismiss)
            AppDialogActions(
                listOf(
                    AppDialogAction(
                        text = stringResource(R.string.book_export_save_to_file),
                        onClick = onSave,
                        role = AppDialogActionRole.Secondary,
                        tintedColor = buttonTint,
                        contentColor = AppColors.TextPrimary
                    ),
                    AppDialogAction(
                        text = stringResource(R.string.book_export_share),
                        onClick = onShare,
                        role = AppDialogActionRole.Secondary,
                        tintedColor = buttonTint,
                        contentColor = AppColors.TextPrimary
                    )
                )
            )
        }
    }
}

@HiltViewModel
internal class BookExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val savedState: SavedStateHandle
) : ViewModel() {
    private var busy = false
    private var booksToExport by mutableStateOf<List<Book>>(emptyList())
    val showDestinationSheet: Boolean get() = booksToExport.isNotEmpty()

    fun requestDestination(books: List<Book>) {
        if (busy || savedState.contains(PENDING_FILES) || books.isEmpty() || showDestinationSheet) return
        if (books.any { it.isCloudOnly }) {
            message(R.string.book_export_download_first)
            return
        }
        if (books.any { it.isMissing || it.filePath.isBlank() }) {
            message(R.string.book_export_unavailable)
            return
        }
        booksToExport = books.distinctBy(Book::id)
    }

    fun dismissDestinationSheet() {
        booksToExport = emptyList()
    }

    suspend fun export(share: Boolean, launch: (Intent) -> Unit) {
        val books = booksToExport
        if (busy || books.isEmpty()) return
        busy = true
        dismissDestinationSheet()
        try {
            val files = withContext(Dispatchers.IO) {
                books.map { book ->
                    val snapshot = File(book.filePath).takeIf {
                        book.format == BookFormat.MARKDOWN && it.name == "document.md"
                    }
                    val manifest = snapshot?.let(MarkdownSnapshotStore::manifest)
                    val sourceName = book.sourceDisplayName
                        ?: manifest?.optString("originalName")
                        ?: book.remoteFileName
                    val storedName = manifest?.optString("originalName")
                        ?.takeIf { FileUtils.getFileExtension(it) in listOf("md", "markdown") }
                        ?: BookFileAccess.displayName(context, book.filePath)
                    BookExportFile(
                        name = bookExportFileName(
                            book.format,
                            book.title,
                            storedName,
                            sourceName
                        ),
                        location = book.filePath,
                        hasMarkdownAssets = (manifest?.optJSONObject("assets")?.length() ?: 0) > 0
                    )
                }
            }
            val single = files.singleOrNull()
            val archive = single == null || single.hasMarkdownAssets
            val name = when {
                single == null -> context.getString(R.string.book_export_archive_name) + ".zip"
                archive -> single.name.substringBeforeLast('.') + ".zip"
                else -> single.name
            }
            val extension = name.substringAfterLast('.')
            val mimeType = when (extension) {
                "zip" -> "application/zip"
                "mdpack" -> "application/octet-stream"
                else -> RemoteBookFiles.mimeTypeForExtension(extension)
            }
            if (share) {
                shareFiles(files, name, mimeType, launch)
                return
            }
            savedState[PENDING_FILES] = ArrayList(files.map { file ->
                Bundle().apply {
                    putString("name", file.name)
                    putString("location", file.location)
                    putBoolean("hasMarkdownAssets", file.hasMarkdownAssets)
                }
            })
            launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mimeType
                putExtra(Intent.EXTRA_TITLE, name)
            })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            savedState.remove<ArrayList<Bundle>>(PENDING_FILES)
            message(R.string.book_export_failed)
        } finally {
            busy = false
        }
    }

    private suspend fun shareFiles(
        files: List<BookExportFile>,
        name: String,
        mimeType: String,
        launch: (Intent) -> Unit
    ) {
        message(R.string.book_export_preparing_share)
        var shareDirectory: File? = null
        var handedOff = false
        try {
            val uri = withContext(Dispatchers.IO) {
                val root = Files.createDirectories(File(context.cacheDir, "book-exports").toPath())
                val expiry = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
                root.toFile().listFiles()?.forEach { cached ->
                    if (cached.lastModified() < expiry) cached.deleteRecursively()
                }
                val directory = Files.createTempDirectory(root, "share-").toFile()
                shareDirectory = directory
                val file = File(directory, name)
                file.outputStream().buffered().use { writeExport(files, it) }
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            launch(Intent.createChooser(send, null))
            handedOff = true
        } finally {
            if (!handedOff) {
                withContext(NonCancellable + Dispatchers.IO) { shareDirectory?.deleteRecursively() }
            }
        }
    }

    fun save(destination: Uri?) {
        val pending = savedState.remove<ArrayList<Bundle>>(PENDING_FILES) ?: return
        if (destination == null) return
        val files = pending.map { bundle ->
            BookExportFile(
                name = requireNotNull(bundle.getString("name")),
                location = requireNotNull(bundle.getString("location")),
                hasMarkdownAssets = bundle.getBoolean("hasMarkdownAssets")
            )
        }
        busy = true
        message(R.string.book_export_saving)
        viewModelScope.launch {
            var completed = false
            try {
                withContext(Dispatchers.IO) {
                    val output = requireNotNull(context.contentResolver.openOutputStream(destination, "wt"))
                    output.buffered().use { writeExport(files, it) }
                    completed = true
                }
                message(R.string.book_export_success)
            } catch (failure: Exception) {
                if (!completed) {
                    withContext(NonCancellable) {
                        val removed = withContext(Dispatchers.IO) {
                            runCatching {
                                DocumentsContract.deleteDocument(context.contentResolver, destination)
                            }.getOrDefault(false)
                        }
                        message(if (removed) R.string.book_export_failed else R.string.book_export_incomplete)
                    }
                }
                if (failure is CancellationException) throw failure
            } finally {
                busy = false
            }
        }
    }

    private suspend fun writeExport(files: List<BookExportFile>, output: OutputStream) {
        writeBookExport(
            files,
            output,
            openBook = { location -> BookFileAccess.openInputStream(context, location) },
            markdownAssets = { location ->
                val document = File(location)
                val assets = MarkdownSnapshotStore.assets(document)
                val expected = MarkdownSnapshotStore.manifest(document)?.optJSONObject("assets")
                check(expected != null && assets.size == expected.length())
                assets
            }
        )
    }

    private fun message(@StringRes text: Int) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private companion object {
        const val PENDING_FILES = "pending_book_export_files"
    }
}
