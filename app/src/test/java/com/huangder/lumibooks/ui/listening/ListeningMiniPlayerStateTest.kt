package com.huangder.lumibooks.ui.listening

import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.tts.TtsListeningFrame
import com.huangder.lumibooks.tts.TtsPageContent
import com.huangder.lumibooks.tts.TtsPageLocation
import com.huangder.lumibooks.tts.TtsPlaybackState
import com.huangder.lumibooks.tts.TtsTextSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningMiniPlayerStateTest {
    private val book = Book(
        id = "b1", title = "夜航", author = "作者", filePath = "/books/b1.epub", coverPath = "/covers/b1.jpg",
        format = BookFormat.EPUB, lastReadTime = 0L, readingProgress = 0f, createdAt = 0L
    )

    @Test fun hiddenWithoutAnActiveSession() {
        assertNull(listeningMiniPlayerState(null, book, TtsPlaybackState.PLAYING, TtsListeningFrame(), null))
        assertNull(listeningMiniPlayerState("b1", book, TtsPlaybackState.IDLE, TtsListeningFrame(), null))
    }

    @Test fun waitsForTheMatchingBookRow() {
        assertNull(listeningMiniPlayerState("b1", null, TtsPlaybackState.PLAYING, TtsListeningFrame(), null))
        assertNull(listeningMiniPlayerState("b2", book, TtsPlaybackState.PLAYING, TtsListeningFrame(), null))
    }

    @Test fun showsTheSpokenSentenceAndProgress() {
        val page = TtsPageContent(TtsPageLocation(0, 0), "a".repeat(100), previous = null, next = null)
        val frame = TtsListeningFrame(page = page, utterance = TtsTextSegment("  第一句\n话 ", 25, 30))
        val state = listeningMiniPlayerState("b1", book, TtsPlaybackState.PLAYING, frame, "  第一句\n话 ")!!
        assertEquals("夜航", state.title)
        assertEquals("第一句 话", state.subtitle)
        assertEquals(0.25f, state.progress, 0.001f)
        assertTrue(state.isPlaying)
    }

    @Test fun pausedSessionFallsBackToTheAuthor() {
        val state = listeningMiniPlayerState("b1", book, TtsPlaybackState.PAUSED, TtsListeningFrame(), null)!!
        assertEquals("作者", state.subtitle)
        assertFalse(state.isPlaying)
    }

    @Test fun restoresTheSavedBookAsPausedWithNoLivePlayback() {
        val state = listeningMiniPlayerState("b1", book, TtsPlaybackState.IDLE, TtsListeningFrame(),
            "Previous subtitle", resumable = true)!!
        assertEquals("b1", state.bookId)
        assertEquals("作者", state.subtitle)
        assertFalse(state.isPlaying)
    }
}
