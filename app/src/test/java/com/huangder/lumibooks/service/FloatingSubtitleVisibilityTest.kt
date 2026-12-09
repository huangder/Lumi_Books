package com.huangder.lumibooks.service

import com.huangder.lumibooks.tts.TtsPlaybackState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingSubtitleVisibilityTest {
    private fun show(
        canDraw: Boolean = true,
        preview: Boolean = false,
        foreground: Boolean,
        enabled: Boolean = true,
        state: TtsPlaybackState = TtsPlaybackState.PLAYING
    ) = shouldShowFloatingSubtitle(canDraw, preview, foreground, enabled, state)

    @Test fun neverShowsWhileTheAppIsInTheForeground() {
        // The home mini player covers every in-app screen; the reader shows its own controls.
        assertFalse(show(foreground = true))
        assertFalse(show(foreground = true, state = TtsPlaybackState.PAUSED))
    }

    @Test fun showsAfterLeavingTheAppWhileListening() {
        assertTrue(show(foreground = false))
        assertTrue(show(foreground = false, state = TtsPlaybackState.PAUSED))
    }

    @Test fun staysHiddenWhenIdleDisabledOrWithoutPermission() {
        assertFalse(show(foreground = false, state = TtsPlaybackState.IDLE))
        assertFalse(show(foreground = false, enabled = false))
        assertFalse(show(foreground = false, canDraw = false))
    }

    @Test fun settingsPreviewShowsEvenInTheApp() {
        assertTrue(show(foreground = true, preview = true, enabled = false, state = TtsPlaybackState.IDLE))
        assertFalse(show(foreground = true, preview = true, canDraw = false))
    }
}
