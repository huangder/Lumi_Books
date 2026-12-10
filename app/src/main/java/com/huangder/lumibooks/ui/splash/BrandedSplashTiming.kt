package com.huangder.lumibooks.ui.splash

import com.huangder.lumibooks.ui.animation.AppEasing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

internal const val BRANDED_SPLASH_MIN_MS = 300L
internal const val BRANDED_SPLASH_TRANSITION_MS = 300
internal const val BRANDED_SPLASH_FADE_END_MS = 230
internal const val BRANDED_SPLASH_CONTENT_START_MS = 32

internal suspend fun awaitBrandedSplashExit(contentReady: Flow<Boolean>) {
    delay(BRANDED_SPLASH_MIN_MS)
    contentReady.first { it }
}

internal data class BrandedSplashFrame(
    val splashAlpha: Float,
    val splashScale: Float,
    val contentAlpha: Float,
    val contentScale: Float
)

internal fun brandedSplashFrame(progress: Float): BrandedSplashFrame {
    // Work in standard-speed milliseconds so every phase scales with the same animation.
    val elapsed = progress * BRANDED_SPLASH_TRANSITION_MS
    val splashFade = (elapsed / BRANDED_SPLASH_FADE_END_MS).coerceIn(0f, 1f)
    val contentIn = (
        (elapsed - BRANDED_SPLASH_CONTENT_START_MS) /
            (BRANDED_SPLASH_TRANSITION_MS - BRANDED_SPLASH_CONTENT_START_MS)
        ).coerceIn(0f, 1f)
    val contentMotion = AppEasing.Decelerate.transform(contentIn)
    return BrandedSplashFrame(
        splashAlpha = 1f - AppEasing.Standard.transform(splashFade),
        splashScale = 1f + 0.10f * AppEasing.Standard.transform(progress),
        contentAlpha = contentMotion,
        contentScale = 0.97f + 0.03f * contentMotion
    )
}
