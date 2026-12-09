package com.huangder.lumibooks.ui.listening

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.repository.BookRepository
import com.huangder.lumibooks.service.TtsMediaButtons
import com.huangder.lumibooks.service.listeningProgress
import com.huangder.lumibooks.tts.TtsController
import com.huangder.lumibooks.tts.TtsListeningFrame
import com.huangder.lumibooks.tts.TtsPlaybackState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** What the home mini player shows for the book currently being read aloud. */
data class ListeningMiniPlayerUiState(
    val bookId: String,
    val title: String,
    val subtitle: String,
    val coverPath: String?,
    val isPlaying: Boolean,
    val progress: Float,
    val isHidden: Boolean = false
)

internal fun listeningMiniPlayerState(
    bookId: String?,
    book: Book?,
    playbackState: TtsPlaybackState,
    frame: TtsListeningFrame,
    spokenText: String?,
    resumable: Boolean = false
): ListeningMiniPlayerUiState? {
    val restored = playbackState == TtsPlaybackState.IDLE
    if (bookId == null || (restored && !resumable)) return null
    // The book row arrives a moment after the session starts; wait for it instead of flashing an empty bar.
    if (book == null || book.id != bookId) return null
    return ListeningMiniPlayerUiState(
        bookId = bookId,
        title = book.title,
        subtitle = spokenText?.takeUnless { restored }?.trim()?.replace(Regex("\\s+"), " ")
            ?.takeIf { it.isNotEmpty() } ?: book.author,
        coverPath = book.coverPath,
        isPlaying = playbackState == TtsPlaybackState.PLAYING || playbackState == TtsPlaybackState.INITIALIZING,
        progress = if (restored) 0f else listeningProgress(frame),
        isHidden = book.isHidden
    )
}

@HiltViewModel
class ListeningMiniPlayerViewModel @Inject constructor(
    private val ttsController: TtsController,
    private val bookRepository: BookRepository,
    dataStoreManager: DataStoreManager
) : ViewModel() {

    private val playerBookId = combine(ttsController.activeBookId, dataStoreManager.resumableTtsBookId) { live, saved ->
        live ?: saved
    }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val playerBook = playerBookId
        .flatMapLatest { bookId ->
            flow { emit(bookId?.let { bookRepository.getBookById(it) }) }.flowOn(Dispatchers.IO)
        }

    private val livePlayback = combine(ttsController.activeBookId, ttsController.playbackState, ::Pair)

    val state: StateFlow<ListeningMiniPlayerUiState?> = combine(
        playerBookId,
        playerBook,
        livePlayback,
        ttsController.listeningFrame,
        ttsController.subtitleFrame.map { it.current?.text }.distinctUntilChanged()
    ) { bookId, book, (liveBookId, playbackState), frame, spokenText ->
        listeningMiniPlayerState(liveBookId ?: bookId, book, playbackState, frame, spokenText,
            resumable = liveBookId == null && bookId != null)
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun togglePlayPause(onResumeSavedBook: (String) -> Unit) {
        val bookId = state.value?.bookId ?: return
        if (ttsController.activeBookId.value == bookId) {
            TtsMediaButtons.toggle(ttsController)
        } else if (ttsController.playbackState.value == TtsPlaybackState.IDLE) {
            onResumeSavedBook(bookId)
        }
    }

    fun stop() {
        ttsController.stop()
    }
}
