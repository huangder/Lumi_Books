package com.huangder.lumibooks.ui.reader

import android.content.Context
import android.provider.Settings
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderKind

/** Screen brightness as a fraction, used while the reader follows the system brightness. */
internal fun systemBrightnessFraction(context: Context): Float = runCatching {
    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
}.getOrDefault(0.5f).coerceIn(0.01f, 1f)

/**
 * Binding of the text reader. [perform] handles the controls that need reader-local state
 * (sheets, page turns, chapter jumps); [performStatelessReaderControl] covers the rest.
 */
internal fun textReaderControlBinding(
    uiState: ReaderUiState,
    viewModel: ReaderViewModel,
    context: Context,
    nightDisplay: Boolean,
    eInkMode: Boolean,
    isContinuousScrollMode: Boolean,
    lineGuideAvailable: Boolean,
    autoReadingAvailable: Boolean,
    isTtsActive: Boolean,
    isBookmarked: Boolean,
    perform: (ReaderControl) -> Unit,
    onCustomize: () -> Unit
): ReaderControlBinding {
    val format = uiState.book?.format
    val formatName = format?.name.orEmpty()
    val supportsText = readerFormatSupportsText(formatName)
    return ReaderControlBinding(
        kind = ReaderKind.TEXT,
        layoutTarget = uiState.readerLayoutTarget(),
        isAvailable = { control ->
            when {
                !control.supports(ReaderKind.TEXT) -> false
                else -> when (control) {
                    ReaderControl.PREVIOUS_PAGE, ReaderControl.NEXT_PAGE -> !isContinuousScrollMode
                    ReaderControl.TTS_PLAY_PAUSE -> supportsText
                    ReaderControl.HIGHLIGHT_RULES -> format?.supportsHighlightRules == true
                    ReaderControl.REPLACEMENT_RULES ->
                        format.supportsReplacementRules() && !uiState.epubComicReader
                    ReaderControl.LINE_GUIDE -> lineGuideAvailable
                    ReaderControl.AUTO_READING, ReaderControl.AUTO_READING_SPEED_SLIDER -> autoReadingAvailable
                    ReaderControl.COMIC_MODE -> readerFormatSupportsBookLayout(formatName)
                    ReaderControl.SWITCH_COMIC_READER ->
                        readerFormatSupportsEpubFeatures(formatName) && format?.isWord != true
                    ReaderControl.BIONIC_READING, ReaderControl.FONT_SIZE_UP, ReaderControl.FONT_SIZE_DOWN,
                    ReaderControl.FONT_SIZE_SLIDER, ReaderControl.LINE_HEIGHT_SLIDER -> supportsText
                    ReaderControl.TXT_EDIT, ReaderControl.TXT_ENCODING, ReaderControl.TXT_TOC_RULE ->
                        formatName == "TXT"
                    ReaderControl.TOGGLE_NIGHT -> !eInkMode
                    ReaderControl.FOREIGN_LANGUAGE_MODE, ReaderControl.VOCABULARY ->
                        com.huangder.lumibooks.edition.editionHasForeignLanguageMode && supportsText &&
                            formatName != "MARKDOWN"
                    else -> true
                }
            }
        },
        isActive = { control ->
            when (control) {
                ReaderControl.LISTEN -> isTtsActive
                ReaderControl.BOOKMARK -> isBookmarked
                ReaderControl.LINE_GUIDE -> uiState.lineGuideEnabled
                ReaderControl.AUTO_READING -> uiState.autoReadingActive
                ReaderControl.COMIC_MODE -> uiState.comicModeEnabled
                ReaderControl.BIONIC_READING -> uiState.bionicReadingEnabled
                ReaderControl.FOREIGN_LANGUAGE_MODE -> uiState.foreignLanguageMode
                ReaderControl.TOGGLE_NIGHT -> nightDisplay
                else -> false
            }
        },
        perform = perform,
        sliderValue = { control ->
            when (control) {
                ReaderControl.BRIGHTNESS_SLIDER ->
                    uiState.brightness.takeIf { it >= 0f } ?: systemBrightnessFraction(context)
                ReaderControl.FONT_SIZE_SLIDER -> uiState.fontSize
                ReaderControl.LINE_HEIGHT_SLIDER -> uiState.lineHeight
                ReaderControl.AUTO_READING_SPEED_SLIDER -> uiState.autoReadingSpeed
                else -> 0f
            }
        },
        onSliderChange = { control, value, finished ->
            applyReaderSlider(viewModel, control, value, finished)
        },
        progressPercent = 0f,
        pageLabel = "",
        chapterTitle = "",
        onCustomize = onCustomize
    )
}

/** Previews a slider value while dragging and saves it on release. */
internal fun applyReaderSlider(viewModel: ReaderViewModel, control: ReaderControl, value: Float, finished: Boolean) {
    when (control) {
        ReaderControl.BRIGHTNESS_SLIDER ->
            if (finished) viewModel.saveBrightness(value) else viewModel.previewBrightness(value)
        ReaderControl.FONT_SIZE_SLIDER ->
            if (finished) viewModel.saveFontSize(value) else viewModel.previewFontSize(value)
        ReaderControl.LINE_HEIGHT_SLIDER ->
            if (finished) viewModel.saveLineHeight(value) else viewModel.previewLineHeight(value)
        ReaderControl.AUTO_READING_SPEED_SLIDER ->
            if (finished) viewModel.saveAutoReadingSpeed(value) else viewModel.previewAutoReadingSpeed(value)
        else -> Unit
    }
}

/** Controls that only need the ViewModel. */
internal fun performStatelessReaderControl(control: ReaderControl, viewModel: ReaderViewModel, nightDisplay: Boolean) {
    val state = viewModel.uiState.value
    when (control) {
        ReaderControl.COMIC_MODE -> viewModel.saveComicMode(!state.comicModeEnabled)
        ReaderControl.SWITCH_COMIC_READER -> viewModel.requestEpubComicReader()
        ReaderControl.BIONIC_READING -> viewModel.saveBionicReadingEnabled(!state.bionicReadingEnabled)
        ReaderControl.BRIGHTNESS_UP -> viewModel.adjustBrightnessBy(0.05f)
        ReaderControl.BRIGHTNESS_DOWN -> viewModel.adjustBrightnessBy(-0.05f)
        ReaderControl.FONT_SIZE_UP -> viewModel.adjustFontSizeBy(1)
        ReaderControl.FONT_SIZE_DOWN -> viewModel.adjustFontSizeBy(-1)
        ReaderControl.TOGGLE_NIGHT -> viewModel.saveReaderDisplayMode(if (nightDisplay) "day" else "night")
        ReaderControl.MENU -> viewModel.toggleMenu()
        else -> Unit
    }
}

/** Runs the control of a tapped zone; one that does not apply to this book opens the menu instead. */
internal fun runReaderTapZone(control: ReaderControl, binding: ReaderControlBinding?, toggleMenu: () -> Unit) {
    when {
        control == ReaderControl.NONE -> Unit
        control == ReaderControl.MENU || binding == null -> toggleMenu()
        binding.isAvailable(control) && !control.isSlider && control != ReaderControl.INFO -> binding.perform(control)
        else -> toggleMenu()
    }
}
