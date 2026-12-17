package com.huangder.lumibooks.ui.reader

import android.app.Application
import com.huangder.lumibooks.R
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Bookmark
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.domain.model.TxtAnnotationMigrationPlanner
import com.huangder.lumibooks.domain.model.bookmarkPositionForCharacterOffset
import com.huangder.lumibooks.domain.repository.BookRepository
import com.huangder.lumibooks.domain.repository.ReadingRepository
import com.huangder.lumibooks.util.parser.TxtEditOperation
import com.huangder.lumibooks.util.parser.TxtRewriteResult
import com.huangder.lumibooks.util.parser.TxtEncoding
import com.huangder.lumibooks.util.parser.TxtParser
import com.huangder.lumibooks.util.parser.TxtReplaceRange
import com.huangder.lumibooks.util.parser.TxtReplaceText
import com.huangder.lumibooks.util.parser.TxtSetChapterText
import com.huangder.lumibooks.util.parser.TxtChapterStructure
import com.huangder.lumibooks.util.parser.TxtOffsetMigrationStep
import com.huangder.lumibooks.util.parser.TxtTextMatch
import com.huangder.lumibooks.util.parser.applyTxtEditOperations
import com.huangder.lumibooks.util.parser.computeMinimalTxtReplacement
import com.huangder.lumibooks.util.parser.findTxtLiteralMatches
import com.huangder.lumibooks.util.parser.mapTxtOffsetThroughSteps
import com.huangder.lumibooks.util.parser.replaceTxtLiteral
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class TxtEditorSheetMode { SEARCH, REPLACE }

enum class TxtSearchScope { CHAPTER, BOOK }

private val TXT_ENTRY_SENTENCE_ENDINGS = setOf(
    '.', '!', '?',
    '\u3002', '\uff01', '\uff1f', '\u2026'
)

private val TXT_ENTRY_SENTENCE_CLOSERS = setOf(
    '"', '\'',
    '\u201d', '\u2019', '\u300d', '\u300f', '\u300b', '\uff09', '\u3011', ')', ']'
)

internal fun findTxtEntrySentenceRange(text: String, charOffset: Int): IntRange? {
    if (text.isEmpty()) return null
    var start = charOffset.coerceIn(0, text.length)
    while (start < text.length && text[start].isWhitespace()) start++
    if (start >= text.length) return null

    var endExclusive = start
    while (endExclusive < text.length) {
        val character = text[endExclusive]
        if (character == '\n' || character == '\r') break
        endExclusive++

        val decimalPoint = character == '.' &&
            endExclusive - 2 >= start && text[endExclusive - 2].isDigit() &&
            endExclusive < text.length && text[endExclusive].isDigit()
        if (character in TXT_ENTRY_SENTENCE_ENDINGS && !decimalPoint) {
            while (endExclusive < text.length && text[endExclusive] == character) {
                endExclusive++
            }
            while (endExclusive < text.length && text[endExclusive] in TXT_ENTRY_SENTENCE_CLOSERS) {
                endExclusive++
            }
            break
        }
    }
    while (endExclusive > start && text[endExclusive - 1].isWhitespace()) endExclusive--
    return if (endExclusive > start) start until endExclusive else null
}

internal enum class TxtEditorSearchDirection { NEXT, PREVIOUS }

internal data class TxtEditorSearchScanResult(
    val match: TxtEditorMatch?,
    val ordinal: Int,
    val total: Int
)

internal suspend fun scanTxtEditorMatches(
    chapterCount: Int,
    activeChapter: Int,
    scope: TxtSearchScope,
    query: String,
    ignoreCase: Boolean,
    direction: TxtEditorSearchDirection,
    anchorChapter: Int,
    anchorOffset: Int,
    readChapter: suspend (Int) -> String,
    onProgress: suspend (Float) -> Unit = {}
): TxtEditorSearchScanResult {
    if (query.isEmpty() || chapterCount <= 0) {
        return TxtEditorSearchScanResult(null, 0, 0)
    }
    val chapterIndices = if (scope == TxtSearchScope.CHAPTER) {
        listOf(activeChapter.coerceIn(0, chapterCount - 1))
    } else {
        (0 until chapterCount).toList()
    }
    var total = 0
    var first: TxtEditorMatch? = null
    var firstOrdinal = 0
    var last: TxtEditorMatch? = null
    var lastOrdinal = 0
    var forward: TxtEditorMatch? = null
    var forwardOrdinal = 0
    var backward: TxtEditorMatch? = null
    var backwardOrdinal = 0

    chapterIndices.forEachIndexed { position, chapterIndex ->
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        val text = readChapter(chapterIndex)
        findTxtLiteralMatches(text, query, ignoreCase).forEach { match ->
            total++
            val editorMatch = TxtEditorMatch(chapterIndex, match.start, match.endExclusive)
            if (first == null) {
                first = editorMatch
                firstOrdinal = total
            }
            last = editorMatch
            lastOrdinal = total
            val isAtOrAfterAnchor = chapterIndex > anchorChapter ||
                (chapterIndex == anchorChapter && match.start >= anchorOffset)
            if (isAtOrAfterAnchor && forward == null) {
                forward = editorMatch
                forwardOrdinal = total
            }
            val isBeforeAnchor = chapterIndex < anchorChapter ||
                (chapterIndex == anchorChapter && match.start < anchorOffset)
            if (isBeforeAnchor) {
                backward = editorMatch
                backwardOrdinal = total
            }
        }
        onProgress((position + 1).toFloat() / chapterIndices.size.coerceAtLeast(1))
    }

    val selected = when (direction) {
        TxtEditorSearchDirection.NEXT -> forward ?: first
        TxtEditorSearchDirection.PREVIOUS -> backward ?: last
    }
    val ordinal = when {
        selected == null -> 0
        selected == forward -> forwardOrdinal
        selected == backward -> backwardOrdinal
        selected == last -> lastOrdinal
        else -> firstOrdinal
    }
    return TxtEditorSearchScanResult(selected, ordinal, total)
}

data class TxtEditorMatch(
    val chapterIndex: Int,
    val start: Int,
    val endExclusive: Int
)

data class TxtEditorUiState(
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val bookTitle: String = "",
    val chapterTitle: String = "",
    val chapterIndex: Int = 0,
    val chapterCount: Int = 0,
    val chapterText: String = "",
    val chapterRevision: Int = 0,
    val targetSelectionStart: Int = 0,
    val targetSelectionEnd: Int = 0,
    val initialRevealRange: IntRange? = null,
    val restoreScrollPosition: Int = 0,
    val sheetMode: TxtEditorSheetMode? = null,
    val searchQuery: String = "",
    val replacementText: String = "",
    val searchScope: TxtSearchScope = TxtSearchScope.CHAPTER,
    val matchCase: Boolean = false,
    val isSearching: Boolean = false,
    val searchProgress: Float = 0f,
    val searchFailed: Boolean = false,
    val currentMatch: TxtEditorMatch? = null,
    val currentMatchOrdinal: Int = 0,
    val totalMatches: Int = 0,
    val lastReplaceCount: Int? = null,
    val fatalErrorMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class TxtEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val readingRepository: ReadingRepository,
    private val dataStoreManager: DataStoreManager,
    private val application: Application
) : ViewModel() {

    private companion object {
        const val MAX_FINE_GRAINED_OPERATIONS = 200
        const val MAX_FINE_GRAINED_CHANGE_RATIO = 0.6
    }

    private val bookId: String = savedStateHandle.get<String>("bookId") ?: ""
    private val initialChapterIndex: Int = savedStateHandle.get<Int>("chapterIndex") ?: 0
    private val initialCharOffset: Int = savedStateHandle.get<Int>("charOffset") ?: 0
    private val initialByteOffset: Long? = savedStateHandle.get<Long>(TxtEditorActivity.EXTRA_SOURCE_BYTE_OFFSET)
    private val revealReadingPosition: Boolean =
        savedStateHandle.get<Boolean>("revealReadingPosition") ?: false

    private val _uiState = MutableStateFlow(TxtEditorUiState())
    val uiState: StateFlow<TxtEditorUiState> = _uiState.asStateFlow()

    private var parser: TxtParser? = null
    private var readingPosition: Pair<Int, Int>? = null
    private var chapterTitles: List<String> = emptyList()
    private val operations = mutableListOf<TxtEditOperation>()
    private val structureChangedChapters = mutableSetOf<Int>()
    private val cursorPositions = mutableMapOf<Int, Int>()
    private val scrollPositions = mutableMapOf<Int, Int>()
    private var searchJob: Job? = null
    private var searchGeneration = 0

    init {
        loadBook()
    }

    private fun loadBook() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val book = bookRepository.getBookById(bookId) ?: error("Book not found")
                    val encoding = TxtEncoding.fromStorage(dataStoreManager.txtEncoding(bookId).first())
                    val txtParser = TxtParser(application).apply {
                        selectedEncoding = encoding
                        selectedTocRule = dataStoreManager.resolveTxtTocRule(bookId)
                        customTocRules = dataStoreManager.txtTocCustomRules().first()
                        thirdPartyTocRules = dataStoreManager.txtTocThirdPartyRules().first()
                        autoRuleSalt = dataStoreManager.txtTocThirdPartyRulesSalt()
                    }
                    val content = txtParser.parse(book.filePath)
                    Triple(book, txtParser, content)
                }
                val (book, txtParser, content) = loaded
                parser = txtParser
                chapterTitles = content.chapters.map { it.title }
                val chapterCount = chapterTitles.size
                require(chapterCount > 0) { "TXT has no editable chapters" }
                val (position, text) = withContext(Dispatchers.IO) {
                    val position = initialByteOffset?.let(txtParser::byteToCharacterPosition)
                        ?: (initialChapterIndex.coerceIn(0, chapterCount - 1) to initialCharOffset)
                    position to txtParser.getChapterContent(position.first).toString()
                }
                val chapterIndex = position.first
                val cursor = position.second.coerceIn(0, text.length)
                if (revealReadingPosition) readingPosition = chapterIndex to cursor
                val initialRevealRange = if (revealReadingPosition) {
                    findTxtEntrySentenceRange(text, cursor)
                } else {
                    null
                }
                cursorPositions[chapterIndex] = cursor
                _uiState.value = TxtEditorUiState(
                    isLoading = false,
                    bookTitle = book.title,
                    chapterTitle = chapterTitles.getOrElse(chapterIndex) { "" },
                    chapterIndex = chapterIndex,
                    chapterCount = chapterCount,
                    chapterText = text,
                    chapterRevision = 1,
                    targetSelectionStart = cursor,
                    targetSelectionEnd = cursor,
                    initialRevealRange = initialRevealRange
                )
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    fatalErrorMessage = application.getString(
                        R.string.error_load_failed_detail,
                        error.message.orEmpty()
                    )
                )
            }
        }
    }

    fun openSheet(mode: TxtEditorSheetMode) {
        _uiState.value = _uiState.value.copy(sheetMode = mode)
    }

    fun closeSheet() {
        cancelSearch(clearResult = false)
        _uiState.value = _uiState.value.copy(sheetMode = null)
    }

    fun setSearchQuery(query: String) {
        searchGeneration++
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            searchQuery = query,
            currentMatch = null,
            currentMatchOrdinal = 0,
            totalMatches = 0,
            isSearching = false,
            searchProgress = 0f,
            searchFailed = false
        )
    }

    fun setReplacementText(text: String) {
        _uiState.value = _uiState.value.copy(replacementText = text)
    }

    fun setSearchScope(scope: TxtSearchScope) {
        if (_uiState.value.searchScope == scope) return
        cancelSearch(clearResult = true)
        _uiState.value = _uiState.value.copy(searchScope = scope)
    }

    fun setMatchCase(enabled: Boolean) {
        if (_uiState.value.matchCase == enabled) return
        cancelSearch(clearResult = true)
        _uiState.value = _uiState.value.copy(matchCase = enabled)
    }

    fun markSearchPending() {
        if (_uiState.value.searchQuery.isBlank()) return
        _uiState.value = _uiState.value.copy(
            isSearching = true,
            searchProgress = 0f,
            searchFailed = false
        )
    }

    fun consumeReplaceCount() {
        _uiState.value = _uiState.value.copy(lastReplaceCount = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun consumeInitialReveal() {
        if (_uiState.value.initialRevealRange == null) return
        _uiState.value = _uiState.value.copy(initialRevealRange = null)
    }

    fun invalidateSearchResult() {
        if (_uiState.value.currentMatch == null && _uiState.value.totalMatches == 0) return
        cancelSearch(clearResult = true)
    }

    fun hasPendingChanges(currentText: String): Boolean {
        return operations.isNotEmpty() || currentText != _uiState.value.chapterText
    }

    fun switchChapter(
        delta: Int,
        currentText: String,
        cursor: Int,
        scrollPosition: Int
    ) {
        val target = (_uiState.value.chapterIndex + delta)
            .coerceIn(0, (_uiState.value.chapterCount - 1).coerceAtLeast(0))
        if (target == _uiState.value.chapterIndex) return
        commitCurrent(currentText, cursor, scrollPosition)
        cancelSearch(clearResult = true)
        loadChapter(target, cursorOverride = null, revealMatch = null)
    }

    fun search(currentText: String, cursor: Int) {
        commitCurrent(currentText, cursor, scrollPositions[_uiState.value.chapterIndex] ?: 0)
        startSearch(TxtEditorSearchDirection.NEXT, _uiState.value.chapterIndex, cursor)
    }

    fun findNext(currentText: String, cursor: Int) {
        commitCurrent(currentText, cursor, scrollPositions[_uiState.value.chapterIndex] ?: 0)
        val match = _uiState.value.currentMatch
        startSearch(
            direction = TxtEditorSearchDirection.NEXT,
            anchorChapter = match?.chapterIndex ?: _uiState.value.chapterIndex,
            anchorOffset = match?.endExclusive ?: cursor
        )
    }

    fun findPrevious(currentText: String, cursor: Int) {
        commitCurrent(currentText, cursor, scrollPositions[_uiState.value.chapterIndex] ?: 0)
        val match = _uiState.value.currentMatch
        startSearch(
            direction = TxtEditorSearchDirection.PREVIOUS,
            anchorChapter = match?.chapterIndex ?: _uiState.value.chapterIndex,
            anchorOffset = match?.start ?: cursor
        )
    }

    fun replaceCurrent(currentText: String, cursor: Int) {
        val state = _uiState.value
        val match = state.currentMatch ?: return
        if (match.chapterIndex != state.chapterIndex || match.endExclusive > currentText.length) return
        val updated = currentText.replaceRange(match.start, match.endExclusive, state.replacementText)
        operations += TxtReplaceRange(
            chapterIndex = state.chapterIndex,
            start = match.start,
            endExclusive = match.endExclusive,
            replacement = state.replacementText
        )
        cursorPositions[state.chapterIndex] = match.start + state.replacementText.length
        _uiState.value = _uiState.value.copy(
            chapterText = updated,
            chapterRevision = _uiState.value.chapterRevision + 1,
            targetSelectionStart = match.start + state.replacementText.length,
            targetSelectionEnd = match.start + state.replacementText.length,
            currentMatch = null,
            lastReplaceCount = 1
        )
        startSearch(
            TxtEditorSearchDirection.NEXT,
            state.chapterIndex,
            match.start + state.replacementText.length
        )
    }

    fun replaceAll(currentText: String, cursor: Int) {
        val state = _uiState.value
        if (state.searchQuery.isEmpty()) return
        commitCurrent(currentText, cursor, scrollPositions[state.chapterIndex] ?: 0)
        val ignoreCase = !state.matchCase

        if (state.searchScope == TxtSearchScope.CHAPTER) {
            val (updated, count) = replaceTxtLiteral(
                text = _uiState.value.chapterText,
                query = state.searchQuery,
                replacement = state.replacementText,
                ignoreCase = ignoreCase
            )
            if (count == 0) return
            operations += TxtReplaceText(
                chapterIndex = state.chapterIndex,
                query = state.searchQuery,
                replacement = state.replacementText,
                ignoreCase = ignoreCase
            )
            cursorPositions[state.chapterIndex] = cursor.coerceIn(0, updated.length)
            _uiState.value = _uiState.value.copy(
                chapterText = updated,
                chapterRevision = _uiState.value.chapterRevision + 1,
                targetSelectionStart = cursor.coerceIn(0, updated.length),
                targetSelectionEnd = cursor.coerceIn(0, updated.length),
                currentMatch = null,
                lastReplaceCount = count
            )
        } else {
            val count = state.totalMatches
            if (count == 0) return
            val operation = TxtReplaceText(
                chapterIndex = null,
                query = state.searchQuery,
                replacement = state.replacementText,
                ignoreCase = ignoreCase
            )
            operations += operation
            val updated = replaceTxtLiteral(
                text = _uiState.value.chapterText,
                query = state.searchQuery,
                replacement = state.replacementText,
                ignoreCase = ignoreCase
            ).first
            _uiState.value = _uiState.value.copy(
                chapterText = updated,
                chapterRevision = _uiState.value.chapterRevision + 1,
                targetSelectionStart = cursor.coerceIn(0, updated.length),
                targetSelectionEnd = cursor.coerceIn(0, updated.length),
                currentMatch = null,
                lastReplaceCount = count
            )
        }
        startSearch(TxtEditorSearchDirection.NEXT, state.chapterIndex, cursor)
    }

    fun updatePosition(cursor: Int, scrollPosition: Int) {
        val chapterIndex = _uiState.value.chapterIndex
        cursorPositions[chapterIndex] = cursor
        scrollPositions[chapterIndex] = scrollPosition
    }

    fun save(
        currentText: String,
        cursor: Int,
        scrollPosition: Int,
        onSuccess: (structureChanged: Boolean, result: TxtRewriteResult?) -> Unit
    ) {
        commitCurrent(currentText, cursor, scrollPosition)
        val txtParser = parser ?: return
        val snapshot = operations.toList()
        if (snapshot.isEmpty()) {
            onSuccess(false, null)
            return
        }
        searchJob?.cancel()
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isSaving = true, errorMessage = null)
            try {
                val annotationMigration = try {
                    withContext(Dispatchers.IO) {
                        prepareAnnotationMigration(txtParser, snapshot)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }

                val result = withContext(Dispatchers.IO) {
                    // The reader reparses after this Activity closes. Rebuilding the whole index
                    // here makes large TXT saves unnecessarily slow and can misreport a completed
                    // file write as failed when only the follow-up parse fails.
                    txtParser.rewriteWithOperations(
                        snapshot, reparseAfterWrite = false, readingPosition = readingPosition
                    )
                }
                if (result.success) {
                    if (annotationMigration != null) {
                        try {
                            withContext(Dispatchers.IO) {
                                applyAnnotationMigration(annotationMigration)
                            }
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // Annotation migration is best effort and must not invalidate a saved file.
                        }
                    }
                    val structureChanged = structureChangedChapters.isNotEmpty()
                    operations.clear()
                    structureChangedChapters.clear()
                    _uiState.value = _uiState.value.copy(isSaving = false)
                    onSuccess(structureChanged, result)
                } else {
                    _uiState.value = _uiState.value.copy(
                        isSaving = false,
                        errorMessage = application.getString(
                            R.string.error_save_failed_detail,
                            result.errorMessage.orEmpty()
                        )
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSaving = false,
                    errorMessage = application.getString(
                        R.string.error_save_failed_detail,
                        error.message ?: error.javaClass.simpleName
                    )
                )
            }
        }
    }

    private fun commitCurrent(text: String, cursor: Int, scrollPosition: Int) {
        val state = _uiState.value
        val chapterIndex = state.chapterIndex
        cursorPositions[chapterIndex] = cursor.coerceIn(0, text.length)
        scrollPositions[chapterIndex] = scrollPosition.coerceAtLeast(0)
        if (text == state.chapterText) return

        if (TxtChapterStructure.mayChange(state.chapterText, text, parser?.selectedTocRule)) {
            structureChangedChapters += chapterIndex
        }
        val replacement = computeMinimalTxtReplacement(chapterIndex, state.chapterText, text)
        if (replacement != null) {
            operations += replacement
            if (shouldCollapseChapterOperations(chapterIndex, state.chapterText.length)) {
                operations.removeAll { operation ->
                    when (operation) {
                        is TxtSetChapterText -> operation.chapterIndex == chapterIndex
                        is TxtReplaceRange -> operation.chapterIndex == chapterIndex
                        is TxtReplaceText -> operation.chapterIndex == chapterIndex
                    }
                }
                operations += TxtSetChapterText(chapterIndex, text)
            }
        }
        _uiState.value = state.copy(chapterText = text)
    }

    private fun shouldCollapseChapterOperations(chapterIndex: Int, chapterLength: Int): Boolean {
        if (operations.any { it is TxtReplaceText && it.chapterIndex == null }) return false
        val chapterOperations = operations.filter { operation ->
            when (operation) {
                is TxtSetChapterText -> operation.chapterIndex == chapterIndex
                is TxtReplaceRange -> operation.chapterIndex == chapterIndex
                is TxtReplaceText -> operation.chapterIndex == null || operation.chapterIndex == chapterIndex
            }
        }
        if (chapterOperations.size > MAX_FINE_GRAINED_OPERATIONS) return true
        val changedSize = chapterOperations.sumOf { operation ->
            when (operation) {
                is TxtReplaceRange ->
                    (operation.endExclusive - operation.start).coerceAtLeast(0) + operation.replacement.length
                is TxtReplaceText -> operation.query.length + operation.replacement.length
                is TxtSetChapterText -> operation.text.length
            }
        }
        return changedSize > chapterLength.coerceAtLeast(1) * MAX_FINE_GRAINED_CHANGE_RATIO
    }

    private fun loadChapter(
        chapterIndex: Int,
        cursorOverride: Int?,
        revealMatch: TxtEditorMatch?
    ) {
        val txtParser = parser ?: return
        val operationSnapshot = operations.toList()
        viewModelScope.launch {
            val text = withContext(Dispatchers.IO) {
                applyTxtEditOperations(
                    chapterIndex,
                    txtParser.getChapterContent(chapterIndex).toString(),
                    operationSnapshot
                )
            }
            val start = revealMatch?.start
                ?: cursorOverride
                ?: cursorPositions[chapterIndex]
                ?: 0
            val end = revealMatch?.endExclusive ?: start
            _uiState.value = _uiState.value.copy(
                chapterIndex = chapterIndex,
                chapterTitle = chapterTitles.getOrElse(chapterIndex) { "" },
                chapterText = text,
                chapterRevision = _uiState.value.chapterRevision + 1,
                targetSelectionStart = start.coerceIn(0, text.length),
                targetSelectionEnd = end.coerceIn(0, text.length),
                restoreScrollPosition = scrollPositions[chapterIndex] ?: 0,
                currentMatch = revealMatch,
                initialRevealRange = null
            )
        }
    }

    private fun startSearch(
        direction: TxtEditorSearchDirection,
        anchorChapter: Int,
        anchorOffset: Int
    ) {
        val state = _uiState.value
        val query = state.searchQuery
        if (query.isEmpty()) {
            cancelSearch(clearResult = true)
            return
        }
        val txtParser = parser ?: return
        val generation = ++searchGeneration
        searchJob?.cancel()
        val operationSnapshot = operations.toList()
        val scope = state.searchScope
        val ignoreCase = !state.matchCase
        val activeChapter = state.chapterIndex
        searchJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isSearching = true,
                searchProgress = 0f,
                searchFailed = false
            )
            try {
                var lastReportedProgress = -1f
                val result = withContext(Dispatchers.IO) {
                    scanTxtEditorMatches(
                        chapterCount = txtParser.getChapterCount(),
                        activeChapter = activeChapter,
                        query = query,
                        ignoreCase = ignoreCase,
                        scope = scope,
                        direction = direction,
                        anchorChapter = anchorChapter,
                        anchorOffset = anchorOffset,
                        readChapter = { chapterIndex ->
                            applyTxtEditOperations(
                                chapterIndex,
                                txtParser.getChapterContent(chapterIndex).toString(),
                                operationSnapshot
                            )
                        },
                        onProgress = { progress ->
                            if (generation == searchGeneration &&
                                (progress >= 1f || progress - lastReportedProgress >= 0.01f)
                            ) {
                                lastReportedProgress = progress
                                _uiState.value = _uiState.value.copy(searchProgress = progress)
                            }
                        }
                    )
                }
                if (generation != searchGeneration) return@launch
                val match = result.match
                if (match == null) {
                    _uiState.value = _uiState.value.copy(
                        isSearching = false,
                        searchProgress = 1f,
                        searchFailed = false,
                        currentMatch = null,
                        currentMatchOrdinal = 0,
                        totalMatches = 0
                    )
                    return@launch
                }

                val text = withContext(Dispatchers.IO) {
                    applyTxtEditOperations(
                        match.chapterIndex,
                        txtParser.getChapterContent(match.chapterIndex).toString(),
                        operationSnapshot
                    )
                }
                if (generation != searchGeneration) return@launch
                _uiState.value = _uiState.value.copy(
                    isSearching = false,
                    searchProgress = 1f,
                    searchFailed = false,
                    chapterIndex = match.chapterIndex,
                    chapterTitle = chapterTitles.getOrElse(match.chapterIndex) { "" },
                    chapterText = text,
                    chapterRevision = _uiState.value.chapterRevision + 1,
                    targetSelectionStart = match.start,
                    targetSelectionEnd = match.endExclusive,
                    restoreScrollPosition = scrollPositions[match.chapterIndex] ?: 0,
                    currentMatch = match,
                    currentMatchOrdinal = result.ordinal,
                    totalMatches = result.total
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (generation == searchGeneration) {
                    _uiState.value = _uiState.value.copy(
                        isSearching = false,
                        searchProgress = 0f,
                        searchFailed = true,
                        currentMatch = null,
                        currentMatchOrdinal = 0,
                        totalMatches = 0
                    )
                }
            }
        }
    }

    private fun cancelSearch(clearResult: Boolean) {
        searchGeneration++
        searchJob?.cancel()
        searchJob = null
        _uiState.value = _uiState.value.copy(
            isSearching = false,
            searchProgress = 0f,
            searchFailed = false,
            currentMatch = if (clearResult) null else _uiState.value.currentMatch,
            currentMatchOrdinal = if (clearResult) 0 else _uiState.value.currentMatchOrdinal,
            totalMatches = if (clearResult) 0 else _uiState.value.totalMatches
        )
    }

    private suspend fun prepareAnnotationMigration(
        txtParser: TxtParser,
        operationSnapshot: List<TxtEditOperation>
    ): AnnotationMigration? {
        val notes = readingRepository.getNotesByBookId(bookId).first()
        val bookmarks = readingRepository.getBookmarksByBookId(bookId).first()
        val annotatedChapters = buildSet {
            notes.mapTo(this) { it.chapterIndex }
            bookmarks.mapTo(this) { it.chapterIndex }
        }
        if (annotatedChapters.isEmpty()) return null

        val unreliableChapters = operationSnapshot.filterIsInstance<TxtSetChapterText>()
            .mapTo(mutableSetOf()) { it.chapterIndex }
            .apply { addAll(structureChangedChapters) }
        val stepsByChapter = mutableMapOf<Int, List<TxtOffsetMigrationStep>>()
        val updatedTextsByChapter = mutableMapOf<Int, String>()
        annotatedChapters.forEach { chapterIndex ->
            if (chapterIndex !in 0 until txtParser.getChapterCount() ||
                chapterIndex in unreliableChapters
            ) return@forEach
            var text = txtParser.getChapterContent(chapterIndex).toString()
            val steps = mutableListOf<TxtOffsetMigrationStep>()
            operationSnapshot.forEach { operation ->
                when (operation) {
                    is TxtSetChapterText -> Unit
                    is TxtReplaceRange -> {
                        if (operation.chapterIndex == chapterIndex &&
                            operation.start >= 0 &&
                            operation.endExclusive in operation.start..text.length
                        ) {
                            steps += TxtOffsetMigrationStep(
                                listOf(TxtTextMatch(operation.start, operation.endExclusive)),
                                operation.replacement.length
                            )
                            text = text.replaceRange(
                                operation.start,
                                operation.endExclusive,
                                operation.replacement
                            )
                        }
                    }
                    is TxtReplaceText -> {
                        if (operation.chapterIndex == null || operation.chapterIndex == chapterIndex) {
                            val matches = findTxtLiteralMatches(
                                text,
                                operation.query,
                                operation.ignoreCase
                            )
                            if (matches.isNotEmpty()) {
                                steps += TxtOffsetMigrationStep(matches, operation.replacement.length)
                                text = replaceTxtLiteral(
                                    text,
                                    operation.query,
                                    operation.replacement,
                                    operation.ignoreCase
                                ).first
                            }
                        }
                    }
                }
            }
            if (steps.isNotEmpty()) {
                stepsByChapter[chapterIndex] = steps
                updatedTextsByChapter[chapterIndex] = text
            }
        }
        return AnnotationMigration(
            notes = notes,
            bookmarks = bookmarks,
            stepsByChapter = stepsByChapter,
            updatedTextsByChapter = updatedTextsByChapter
        )
    }

    private suspend fun applyAnnotationMigration(migration: AnnotationMigration) {
        val annotationPlan = TxtAnnotationMigrationPlanner.plan(
            notes = migration.notes,
            stepsByChapter = migration.stepsByChapter,
            updatedTextsByChapter = migration.updatedTextsByChapter
        )
        if (!annotationPlan.isEmpty) {
            readingRepository.applyAnnotationEdit(annotationPlan)
        }
        migration.bookmarks.forEach { bookmark ->
            val offset = bookmark.characterOffset ?: return@forEach
            val steps = migration.stepsByChapter[bookmark.chapterIndex] ?: return@forEach
            readingRepository.insertBookmark(
                bookmark.copy(
                    position = bookmarkPositionForCharacterOffset(
                        mapTxtOffsetThroughSteps(offset, steps, false)
                    )
                )
            )
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        parser?.close()
        parser = null
        super.onCleared()
    }

    private data class AnnotationMigration(
        val notes: List<Note>,
        val bookmarks: List<Bookmark>,
        val stepsByChapter: Map<Int, List<TxtOffsetMigrationStep>>,
        val updatedTextsByChapter: Map<Int, String>
    )
}
