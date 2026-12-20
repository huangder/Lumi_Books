package com.huangder.lumibooks.ui.reader

import androidx.core.graphics.ColorUtils
import com.huangder.lumibooks.domain.model.ReaderBackgroundType
import com.huangder.lumibooks.domain.model.ReaderThemeSuites
import com.huangder.lumibooks.data.local.ReaderPreferencesSnapshot
import com.huangder.lumibooks.domain.model.Book

/** Read only the saved appearance; do not construct the reader during the hero motion. */
internal fun ReaderPreferencesSnapshot.resolveOpeningPaperColor(book: Book, appIsDark: Boolean): Int {
    val suites = readerThemeSuiteState
    val readerId = if (readerThemeSuiteBookScoped) {
        readerThemeSuiteBookActiveId?.takeIf { id -> suites.suites.any { it.id == id } }
    } else null
    val bookId = if (readerThemeSuiteBookScoped) {
        readerThemeSuiteBookActiveBookLayoutId?.takeIf { id -> suites.suites.any { it.id == id } }
    } else null
    return ReaderUiState(
        book = book,
        renderMode = renderMode,
        readerDisplayMode = readerDisplayMode,
        eInkModeEnabled = eInkModeEnabled,
        readerTheme = readerTheme,
        readerBackgroundSelection = readerBackgroundSelection,
        readerBackgroundColorSelection = readerBackgroundColorSelection,
        customReaderBackgrounds = customReaderBackgrounds,
        readerThemeSuites = suites.suites,
        activeReaderLayoutThemeSuiteId = readerId ?: suites.activeSuiteId,
        activeBookLayoutThemeSuiteId = bookId ?: suites.activeBookLayoutSuiteId
    ).resolveReaderPaperColor(appIsDark)
}

internal fun publisherFallbackPaperColor(nightDisplay: Boolean): Int =
    if (nightDisplay) 0xFF111111.toInt() else 0xFFFBFBFC.toInt()

// The WebView applies the publisher night shade and text override internally.
// The Compose header and footer are outside it and may still inherit day ink.
internal fun bookLayoutCornerColor(paper: Int, ink: Int): Int {
    val background = readerTransitionPaperColor(paper)
    val opaqueInk = ink or 0xFF000000.toInt()
    val preferred = ColorUtils.setAlphaComponent(opaqueInk, 166)
    if (ColorUtils.calculateContrast(preferred, background) >= 4.5) return preferred
    val fallback = if (ColorUtils.calculateLuminance(background) < 0.18) {
        0xFFFFFFFF.toInt()
    } else {
        0xFF000000.toInt()
    }
    val minimum = ColorUtils.calculateMinimumAlpha(fallback, background, 4.5f)
    return ColorUtils.setAlphaComponent(fallback, minimum.coerceAtLeast(166))
}

/** The shell must match the live page; darkening it creates a flash at the handoff. */
internal fun readerTransitionPaperColor(color: Int): Int = color or 0xFF000000.toInt()

/** Resolve the paper without constructing a renderer or waiting for document content. */
internal fun ReaderUiState.resolveReaderPaperColor(appIsDark: Boolean): Int {
    val eInkMode = eInkModeEnabled
    val nightDisplay = !eInkMode && when (readerDisplayMode) {
        "day" -> false
        "night" -> true
        else -> appIsDark
    }
    val uiState = withActiveThemeSettingsForMode(nightDisplay)
    val effectiveReaderBackgroundSelection = if (eInkMode) "day" else uiState.readerBackgroundSelection
    val selectedCustomBackground = if (eInkMode) null else customReaderBackgrounds.firstOrNull {
        it.selectionKey == effectiveReaderBackgroundSelection
    }
    val publisherPaintSuiteActive = uiState.keepsPublisherPaint() && !eInkMode
    val publisherFallbackPaperColor = publisherFallbackPaperColor(nightDisplay)
    val selectedImageBaseBackground = uiState.customReaderBackgrounds.firstOrNull {
        it.selectionKey == uiState.readerBackgroundColorSelection &&
            it.type == ReaderBackgroundType.COLOR
    }
    val imageBaseColor = when {
        selectedImageBaseBackground != null -> runCatching {
            android.graphics.Color.parseColor(selectedImageBaseBackground.value)
        }.getOrDefault(0xFFFBFBFC.toInt())
        uiState.readerBackgroundColorSelection == "night" -> 0xFF1a1a1a.toInt()
        uiState.readerBackgroundColorSelection == "sepia" -> 0xFFf5e6d3.toInt()
        uiState.readerBackgroundColorSelection == "green" -> 0xFFe8f5e9.toInt()
        else -> 0xFFFBFBFC.toInt()
    }
    return when {
        publisherPaintSuiteActive -> publisherFallbackPaperColor
        // The image itself is decoded by the reader later. During the shared
        // transition use its persisted dominant color immediately, then fall
        // back to the configured paper color only for older presets without it.
        selectedCustomBackground?.type == ReaderBackgroundType.IMAGE ->
            selectedCustomBackground.dominantColor ?: imageBaseColor
        selectedCustomBackground?.type == ReaderBackgroundType.COLOR -> {
            val base = runCatching { android.graphics.Color.parseColor(selectedCustomBackground.value) }
                .getOrDefault(0xFFFBFBFC.toInt())
            if (nightDisplay) darkenReaderSolidColor(base) else base
        }
        effectiveReaderBackgroundSelection in ReaderThemeSuites.THEME_IDS ->
            readerPresetBackgroundColor(effectiveReaderBackgroundSelection, nightDisplay)
        else -> 0xFFFBFBFC.toInt()
    }
}
