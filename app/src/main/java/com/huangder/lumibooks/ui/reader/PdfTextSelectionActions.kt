package com.huangder.lumibooks.ui.reader

import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.ui.excerpt.ExcerptRequest
import com.huangder.lumibooks.ui.excerpt.ExcerptSheet
import com.huangder.lumibooks.ui.theme.AppColors
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal val PdfSelectionSupportedActions = com.huangder.lumibooks.domain.model.SelectionMenuAction.entries
    .filterNot { it == com.huangder.lumibooks.domain.model.SelectionMenuAction.REPLACE }.toSet()

@Stable
internal class PdfSelectionActions {
    var excerpt by mutableStateOf<ExcerptRequest?>(null)
    var dictionary by mutableStateOf<String?>(null)
    var webQuery by mutableStateOf<String?>(null)
    var externalDictionary by mutableStateOf<DictionaryLookupRequest?>(null)
    var searchVisible by mutableStateOf(false)
    var query by mutableStateOf("")
        private set
    var submittedQuery by mutableStateOf("")
        private set
    var revision by mutableIntStateOf(0)
        private set
    val searchResults = ReaderSearchResults()
    val sheetOpen get() = excerpt != null || dictionary != null || webQuery != null || searchVisible

    fun excerpt(book: Book, text: String, note: String, pageTitle: String) {
        excerpt = ExcerptRequest(book.title, book.author, pageTitle, text, note, book.coverPath)
    }

    fun search(text: String) {
        query = text
        submitSearch()
        searchVisible = true
    }

    fun updateQuery(text: String) {
        if (query == text) return
        query = text
        submittedQuery = ""
        searchResults.replace()
        revision++
    }

    fun submitSearch() {
        submittedQuery = query.trim()
        searchResults.replace()
        revision++
    }

    fun closeSearch() {
        searchVisible = false
        updateQuery("")
    }
}

/** Selection actions use the same sheets and dictionary integrations as the text reader. */
@Composable
internal fun PdfSelectionActionSheets(
    actions: PdfSelectionActions, controller: PdfTextAnnotationController, pageCount: Int,
    backdrop: Backdrop?, showSearchNavigation: Boolean, searchNavigationModifier: Modifier,
    solidSearchNavigation: Boolean, onJump: (Note) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var jumpJob by remember(controller) { mutableStateOf<Job?>(null) }
    var searching by remember(controller, actions.revision) { mutableStateOf(false) }
    var searched by remember(controller, actions.revision) { mutableStateOf(false) }
    LaunchedEffect(actions, actions.revision, pageCount) {
        val query = actions.submittedQuery
        if (query.isEmpty() || pageCount <= 0) return@LaunchedEffect
        searching = true
        try {
            val results = searchPdfText(controller.session, pageCount, query, pageTitle = { page ->
                context.getString(R.string.pdf_page_number, page + 1)
            })
            actions.searchResults.replace(results)
            searched = true
        } finally { searching = false }
    }
    fun openResult(index: Int) {
        actions.searchResults.open(index) { result ->
            val query = actions.submittedQuery
            jumpJob?.cancel()
            jumpJob = scope.launch {
                val model = try { controller.session.page(result.chapterIndex) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { null }
                val locator = model?.locator(result.charOffset, result.charOffset + result.matchLength)
                onJump(Note(bookId = "", chapterIndex = result.chapterIndex,
                    startPosition = locator?.start ?: result.charOffset,
                    endPosition = locator?.end ?: (result.charOffset + result.matchLength),
                    selectedText = locator?.quote ?: query,
                    startLocatorJson = locator?.encode(), endLocatorJson = locator?.encode(),
                    note = "", color = DefaultReaderHighlightColorWithAlpha, createdAt = System.currentTimeMillis()))
            }
            actions.searchVisible = false
            true
        }
    }
    if (showSearchNavigation && !actions.sheetOpen) {
        ReaderSearchNavigation(
            results = actions.searchResults,
            backgroundColor = if (solidSearchNavigation) Color.White else AppColors.CardBg,
            contentColor = if (solidSearchNavigation) Color.Black else AppColors.TextPrimary,
            backdrop = backdrop,
            forceSolid = solidSearchNavigation || backdrop == null,
            modifier = searchNavigationModifier,
            onShowResults = { actions.searchVisible = true },
            onResultClick = ::openResult,
            onClose = actions::closeSearch
        )
    }
    SearchSheet(
        visible = actions.searchVisible,
        query = actions.query,
        results = actions.searchResults.matches,
        selectedIndex = actions.searchResults.selectedIndex,
        isSearching = searching,
        hasSearched = searched,
        onQueryChange = actions::updateQuery,
        onSearch = actions::submitSearch,
        onResultClick = ::openResult,
        onDismiss = {
            if (actions.searchResults.selectedIndex >= 0) actions.searchVisible = false else actions.closeSearch()
        }
    )
    LocalDictionarySheet(query = actions.dictionary, glassBackdrop = backdrop, forceSolid = false,
        onDismiss = { actions.dictionary = null; controller.clear() },
        onExternal = {
            val request = prepareDictionaryLookup(context, actions.dictionary.orEmpty())
            if (request == null || request.apps.isEmpty()) {
                Toast.makeText(context, R.string.dictionary_no_app, Toast.LENGTH_SHORT).show()
            } else { actions.externalDictionary = request; actions.dictionary = null }
        },
        onWebSearch = { actions.webQuery = actions.dictionary; actions.dictionary = null; controller.clear() })
    NetworkSearchSheet(visible = actions.webQuery != null, initialQuery = actions.webQuery.orEmpty(),
        onDismiss = { actions.webQuery = null })
    actions.excerpt?.let { ExcerptSheet(it, onClose = { actions.excerpt = null }, glassBackdrop = backdrop) }
}

/** Explicit searches scan lazily and stop on cancellation or the result limit. */
internal suspend fun searchPdfText(
    session: PdfTextSession, pageCount: Int, query: String, pageTitle: (Int) -> String,
    limit: Int = 200
): List<ReaderViewModel.SearchResult> {
    if (query.isBlank() || limit <= 0) return emptyList()
    val results = mutableListOf<ReaderViewModel.SearchResult>()
    for (page in 0 until pageCount) {
        currentCoroutineContext().ensureActive()
        val model = try { session.page(page) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null } ?: continue
        var offset = model.text.indexOf(query, ignoreCase = true)
        while (offset >= 0) {
            results += ReaderViewModel.SearchResult(page, pageTitle(page), offset,
                model.text.substring((offset - 35).coerceAtLeast(0),
                    (offset + query.length + 35).coerceAtMost(model.text.length)), query.length)
            if (results.size >= limit) return results
            offset = model.text.indexOf(query, offset + query.length, ignoreCase = true)
        }
    }
    return results
}
