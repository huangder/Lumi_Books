package com.huangder.lumibooks.ui.splash

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BrandedSplashTimingTest {
    @Test
    fun transitionDelaysTheIncomingPageAndClearsTheSplashBeforeItEnds() {
        val start = brandedSplashFrame(0f)
        assertEquals(1f, start.splashAlpha, 0f)
        assertEquals(1f, start.splashScale, 0f)
        assertEquals(0f, start.contentAlpha, 0f)
        assertEquals(0.97f, start.contentScale, 0f)

        val fadeStart = brandedSplashFrame(32f / 300f)
        assertEquals(0f, fadeStart.contentAlpha, 0.0001f)
        assertTrue(fadeStart.splashScale > 1f)

        val fadeEnd = brandedSplashFrame(230f / 300f)
        assertEquals(0f, fadeEnd.splashAlpha, 0.0001f)
        assertTrue(fadeEnd.contentAlpha in 0.9f..<1f)
        assertTrue(fadeEnd.contentScale in 0.97f..<1f)

        val end = brandedSplashFrame(1f)
        assertEquals(0f, end.splashAlpha, 0f)
        assertEquals(1.10f, end.splashScale, 0f)
        assertEquals(1f, end.contentAlpha, 0f)
        assertEquals(1f, end.contentScale, 0f)
    }

    @Test
    fun readyOnLaunchStillShowsBrandForMinimumTime() = runTest {
        awaitBrandedSplashExit(MutableStateFlow(true))
        assertEquals(300L, currentTime)
    }

    @Test
    fun contentReleasesSplashAsSoonAsItIsReady() = runTest {
        val ready = MutableStateFlow(false)
        launch {
            delay(570)
            ready.value = true
        }
        awaitBrandedSplashExit(ready)
        assertEquals(570L, currentTime)
    }

    @Test
    fun slowContentKeepsTheSplashVisibleUntilItIsReady() = runTest {
        val ready = MutableStateFlow(false)
        launch {
            delay(2_000)
            ready.value = true
        }
        awaitBrandedSplashExit(ready)
        assertEquals(2_000L, currentTime)
    }
}
