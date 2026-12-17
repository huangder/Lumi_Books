package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.domain.model.ReaderLayoutTarget
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.ReaderThemeSettings
import com.huangder.lumibooks.ui.icons.AppIcons
import kotlin.math.roundToInt

@StringRes
internal fun ReaderControl.labelRes(): Int = when (this) {
    ReaderControl.PREVIOUS_PAGE -> R.string.reader_control_previous_page
    ReaderControl.NEXT_PAGE -> R.string.reader_control_next_page
    ReaderControl.PREVIOUS_CHAPTER -> R.string.reader_control_previous_chapter
    ReaderControl.NEXT_CHAPTER -> R.string.reader_control_next_chapter
    ReaderControl.CATALOG -> R.string.reader_control_catalog
    ReaderControl.INFO -> R.string.reader_control_info
    ReaderControl.NOTES -> R.string.reader_control_notes
    ReaderControl.SEARCH -> R.string.reader_control_search
    ReaderControl.THEME -> R.string.reader_control_theme
    ReaderControl.LISTEN -> R.string.reader_control_listen
    ReaderControl.BOOKMARK -> R.string.reader_control_bookmark
    ReaderControl.HIGHLIGHT_RULES -> R.string.reader_control_highlight_rules
    ReaderControl.REPLACEMENT_RULES -> R.string.reader_control_replacement_rules
    ReaderControl.LINE_GUIDE -> R.string.reader_control_line_guide
    ReaderControl.AUTO_READING -> R.string.reader_control_auto_reading
    ReaderControl.COMIC_MODE -> R.string.reader_control_comic_mode
    ReaderControl.SWITCH_COMIC_READER -> R.string.reader_control_switch_comic_reader
    ReaderControl.BIONIC_READING -> R.string.reader_control_bionic_reading
    ReaderControl.FOREIGN_LANGUAGE_MODE -> R.string.reader_control_foreign_language_mode
    ReaderControl.VOCABULARY -> R.string.reader_control_vocabulary
    ReaderControl.TXT_EDIT -> R.string.reader_control_txt_edit
    ReaderControl.TXT_ENCODING -> R.string.reader_control_txt_encoding
    ReaderControl.TXT_TOC_RULE -> R.string.reader_control_txt_toc_rule
    ReaderControl.BRIGHTNESS_UP -> R.string.reader_control_brightness_up
    ReaderControl.BRIGHTNESS_DOWN -> R.string.reader_control_brightness_down
    ReaderControl.FONT_SIZE_UP -> R.string.reader_control_font_size_up
    ReaderControl.FONT_SIZE_DOWN -> R.string.reader_control_font_size_down
    ReaderControl.TOGGLE_NIGHT -> R.string.reader_control_toggle_night
    ReaderControl.BRIGHTNESS_SLIDER -> R.string.reader_control_brightness_slider
    ReaderControl.FONT_SIZE_SLIDER -> R.string.reader_control_font_size_slider
    ReaderControl.LINE_HEIGHT_SLIDER -> R.string.reader_control_line_height_slider
    ReaderControl.AUTO_READING_SPEED_SLIDER -> R.string.reader_control_auto_reading_speed_slider
    ReaderControl.PAGE_MODE -> R.string.reader_control_page_mode
    ReaderControl.ZOOM_LOCK -> R.string.reader_control_zoom_lock
    ReaderControl.RENDER_MODE -> R.string.reader_control_render_mode
    ReaderControl.READING_DIRECTION -> R.string.reader_control_reading_direction
    ReaderControl.TWO_PAGE_SPREAD -> R.string.reader_control_two_page_spread
    ReaderControl.ANNOTATE -> R.string.reader_control_annotate
    ReaderControl.BOOKMARK_LIST -> R.string.reader_control_bookmark_list
    ReaderControl.IMAGE_ADJUST -> R.string.reader_control_image_adjust
    ReaderControl.CONVERT -> R.string.reader_control_convert
    ReaderControl.BACK -> R.string.reader_control_back
    ReaderControl.TITLE -> R.string.reader_control_title
    ReaderControl.MORE -> R.string.reader_control_more
    ReaderControl.MENU -> R.string.reader_control_menu
    ReaderControl.TTS_PLAY_PAUSE -> R.string.volume_action_toggle_tts_play_pause
    ReaderControl.NONE -> R.string.reader_control_none
}

/** Icon of [this] control; [active] picks the filled variant of toggles such as the bookmark. */
internal fun ReaderControl.icon(active: Boolean = false): ImageVector = when (this) {
    ReaderControl.PREVIOUS_PAGE -> AppIcons.CaretLeft
    ReaderControl.NEXT_PAGE -> AppIcons.CaretRight
    ReaderControl.PREVIOUS_CHAPTER -> AppIcons.SkipBack
    ReaderControl.NEXT_CHAPTER -> AppIcons.SkipForward
    ReaderControl.CATALOG -> AppIcons.List
    ReaderControl.INFO -> AppIcons.Info
    ReaderControl.NOTES -> AppIcons.Bookmark.filled
    ReaderControl.SEARCH -> AppIcons.MagnifyingGlass
    ReaderControl.THEME -> AppIcons.Gear
    ReaderControl.LISTEN -> AppIcons.Headphones
    ReaderControl.BOOKMARK -> AppIcons.Bookmark.resolve(active)
    ReaderControl.HIGHLIGHT_RULES -> AppIcons.Code
    ReaderControl.REPLACEMENT_RULES -> AppIcons.ArrowsLeftRight
    ReaderControl.LINE_GUIDE -> AppIcons.Rows
    ReaderControl.AUTO_READING -> AppIcons.Speedometer
    ReaderControl.COMIC_MODE -> AppIcons.Image
    ReaderControl.SWITCH_COMIC_READER -> AppIcons.ImageSquare
    ReaderControl.BIONIC_READING -> AppIcons.TextB
    ReaderControl.FOREIGN_LANGUAGE_MODE -> AppIcons.Translate
    ReaderControl.VOCABULARY -> AppIcons.BookOpenText
    ReaderControl.TXT_EDIT -> AppIcons.PencilSimple
    ReaderControl.TXT_ENCODING -> AppIcons.TextAa
    ReaderControl.TXT_TOC_RULE -> AppIcons.ListBullets
    ReaderControl.BRIGHTNESS_UP -> AppIcons.Sun
    ReaderControl.BRIGHTNESS_DOWN -> AppIcons.SunDim
    ReaderControl.FONT_SIZE_UP -> AppIcons.TextT
    ReaderControl.FONT_SIZE_DOWN -> AppIcons.TextAa
    ReaderControl.TOGGLE_NIGHT -> if (active) AppIcons.Moon else AppIcons.Sun
    ReaderControl.BRIGHTNESS_SLIDER -> AppIcons.Sun
    ReaderControl.FONT_SIZE_SLIDER -> AppIcons.TextAa
    ReaderControl.LINE_HEIGHT_SLIDER -> AppIcons.LineSegments
    ReaderControl.AUTO_READING_SPEED_SLIDER -> AppIcons.Speedometer
    ReaderControl.PAGE_MODE -> AppIcons.Rows
    ReaderControl.ZOOM_LOCK -> if (active) AppIcons.Lock else AppIcons.LockOpen
    ReaderControl.RENDER_MODE -> AppIcons.Drop
    ReaderControl.READING_DIRECTION -> AppIcons.ArrowsLeftRight
    ReaderControl.TWO_PAGE_SPREAD -> AppIcons.BookOpen
    ReaderControl.ANNOTATE -> AppIcons.PaintBrush
    ReaderControl.BOOKMARK_LIST -> AppIcons.Bookmark.regular
    ReaderControl.IMAGE_ADJUST -> AppIcons.Palette
    ReaderControl.CONVERT -> AppIcons.ArrowsClockwise
    ReaderControl.BACK -> AppIcons.CaretLeft
    ReaderControl.TITLE -> AppIcons.BookOpen
    ReaderControl.MORE -> AppIcons.DotsThreeVertical
    ReaderControl.MENU -> AppIcons.SquaresFour
    ReaderControl.TTS_PLAY_PAUSE -> AppIcons.Play
    ReaderControl.NONE -> AppIcons.X
}

/** Controls whose state is shown with the accent tint, such as an enabled mode. */
internal val ReaderControl.isToggle: Boolean
    get() = when (this) {
        ReaderControl.LISTEN, ReaderControl.BOOKMARK, ReaderControl.LINE_GUIDE,
        ReaderControl.AUTO_READING, ReaderControl.COMIC_MODE, ReaderControl.BIONIC_READING,
        ReaderControl.FOREIGN_LANGUAGE_MODE,
        ReaderControl.TOGGLE_NIGHT, ReaderControl.ZOOM_LOCK, ReaderControl.TWO_PAGE_SPREAD -> true
        else -> false
    }

/** Order of the top bar's More menu; only controls missing from both bars are listed. */
private val TEXT_MORE_ORDER = listOf(
    ReaderControl.LISTEN, ReaderControl.BOOKMARK, ReaderControl.CATALOG, ReaderControl.NOTES,
    ReaderControl.SEARCH, ReaderControl.THEME, ReaderControl.HIGHLIGHT_RULES,
    ReaderControl.REPLACEMENT_RULES, ReaderControl.LINE_GUIDE, ReaderControl.AUTO_READING,
    ReaderControl.FOREIGN_LANGUAGE_MODE,
    ReaderControl.COMIC_MODE, ReaderControl.SWITCH_COMIC_READER, ReaderControl.BIONIC_READING,
    ReaderControl.TOGGLE_NIGHT, ReaderControl.TXT_EDIT, ReaderControl.TXT_ENCODING,
    ReaderControl.TXT_TOC_RULE
)

private val RASTER_MORE_ORDER = listOf(
    ReaderControl.LISTEN, ReaderControl.BOOKMARK, ReaderControl.CATALOG, ReaderControl.PAGE_MODE,
    ReaderControl.ZOOM_LOCK, ReaderControl.RENDER_MODE, ReaderControl.READING_DIRECTION,
    ReaderControl.TWO_PAGE_SPREAD, ReaderControl.ANNOTATE, ReaderControl.BOOKMARK_LIST,
    ReaderControl.NOTES, ReaderControl.IMAGE_ADJUST, ReaderControl.CONVERT
)

/**
 * Controls the More menu offers: every built-in menu feature that is available for this book but
 * placed in neither bar.
 */
internal fun readerMoreMenuControls(
    kind: ReaderKind,
    top: ReaderBarLayout,
    bottom: ReaderBarLayout,
    isAvailable: (ReaderControl) -> Boolean
): List<ReaderControl> {
    val order = if (kind == ReaderKind.TEXT) TEXT_MORE_ORDER else RASTER_MORE_ORDER
    return order.filter { control ->
        !top.contains(control) && !bottom.contains(control) && isAvailable(control)
    }
}

/** Value range and step of a slider control. */
internal data class ReaderSliderSpec(
    val min: Float,
    val max: Float,
    val step: Float
) {
    fun snap(value: Float): Float {
        val steps = ((value.coerceIn(min, max) - min) / step).roundToInt()
        return (min + steps * step).coerceIn(min, max)
    }

    fun toFraction(value: Float): Float =
        if (max <= min) 0f else ((snap(value) - min) / (max - min)).coerceIn(0f, 1f)

    fun fromFraction(fraction: Float): Float = snap(min + fraction.coerceIn(0f, 1f) * (max - min))
}

internal fun ReaderControl.sliderSpec(layout: ReaderLayoutTarget = ReaderLayoutTarget.READER_LAYOUT): ReaderSliderSpec? = when (this) {
    ReaderControl.BRIGHTNESS_SLIDER -> ReaderSliderSpec(0.01f, 1f, 0.01f)
    ReaderControl.FONT_SIZE_SLIDER -> ReaderSliderSpec(
        layout.fontSizeRange.start,
        layout.fontSizeRange.endInclusive,
        1f
    )
    ReaderControl.LINE_HEIGHT_SLIDER -> ReaderSliderSpec(
        ReaderThemeSettings.LINE_HEIGHT_RANGE.start,
        ReaderThemeSettings.LINE_HEIGHT_RANGE.endInclusive,
        0.05f
    )
    ReaderControl.AUTO_READING_SPEED_SLIDER -> ReaderSliderSpec(0.25f, 12f, 0.25f)
    else -> null
}

/** Short value text shown on a slider module. */
internal fun ReaderControl.formatSliderValue(value: Float): String = when (this) {
    ReaderControl.BRIGHTNESS_SLIDER -> "${(value * 100f).roundToInt()}%"
    ReaderControl.FONT_SIZE_SLIDER -> value.roundToInt().toString()
    ReaderControl.LINE_HEIGHT_SLIDER -> String.format(java.util.Locale.ROOT, "%.2f", value)
    ReaderControl.AUTO_READING_SPEED_SLIDER -> String.format(java.util.Locale.ROOT, "%.2fx", value)
    else -> ""
}

/**
 * Modules shown at the top of the picker at a set size, so the user sees that controls come in
 * more than one shape. Only what fits [bar] of [kind] is returned.
 */
internal fun readerControlRecommendations(
    kind: ReaderKind,
    bar: com.huangder.lumibooks.domain.model.ReaderBar
): List<Pair<ReaderControl, com.huangder.lumibooks.domain.model.ReaderControlSize>> {
    val large = com.huangder.lumibooks.domain.model.ReaderControlSize.LARGE
    val tall = com.huangder.lumibooks.domain.model.ReaderControlSize.TALL
    val wide = com.huangder.lumibooks.domain.model.ReaderControlSize.WIDE
    val candidates = if (bar == com.huangder.lumibooks.domain.model.ReaderBar.BOTTOM) {
        listOf(
            ReaderControl.CATALOG to large,
            ReaderControl.BRIGHTNESS_SLIDER to tall,
            (if (kind == ReaderKind.TEXT) ReaderControl.FONT_SIZE_SLIDER else ReaderControl.BOOKMARK_LIST) to tall
        )
    } else {
        listOf(
            ReaderControl.LISTEN to large,
            ReaderControl.BOOKMARK to wide,
            ReaderControl.CATALOG to wide
        )
    }
    return candidates.filter { (control, size) -> control.fits(bar, kind) && size in control.allowedSizes }
}

/** Sections of the control picker. */
internal enum class ReaderControlGroup(@StringRes val titleRes: Int) {
    NAVIGATION(R.string.reader_custom_group_navigation),
    TOOLS(R.string.reader_custom_group_tools),
    SLIDERS(R.string.reader_custom_group_sliders),
    DISPLAY(R.string.reader_custom_group_display),
    TXT(R.string.reader_custom_group_txt),
    RASTER(R.string.reader_custom_group_raster)
}

internal val ReaderControl.group: ReaderControlGroup
    get() = when (this) {
        ReaderControl.NONE, ReaderControl.MENU, ReaderControl.MORE,
        ReaderControl.BACK, ReaderControl.TITLE,
        ReaderControl.PREVIOUS_PAGE, ReaderControl.NEXT_PAGE,
        ReaderControl.PREVIOUS_CHAPTER, ReaderControl.NEXT_CHAPTER,
        ReaderControl.CATALOG, ReaderControl.INFO -> ReaderControlGroup.NAVIGATION
        ReaderControl.BRIGHTNESS_SLIDER, ReaderControl.FONT_SIZE_SLIDER,
        ReaderControl.LINE_HEIGHT_SLIDER, ReaderControl.AUTO_READING_SPEED_SLIDER -> ReaderControlGroup.SLIDERS
        ReaderControl.BRIGHTNESS_UP, ReaderControl.BRIGHTNESS_DOWN,
        ReaderControl.FONT_SIZE_UP, ReaderControl.FONT_SIZE_DOWN,
        ReaderControl.TOGGLE_NIGHT -> ReaderControlGroup.DISPLAY
        ReaderControl.TXT_EDIT, ReaderControl.TXT_ENCODING, ReaderControl.TXT_TOC_RULE -> ReaderControlGroup.TXT
        ReaderControl.PAGE_MODE, ReaderControl.ZOOM_LOCK, ReaderControl.RENDER_MODE,
        ReaderControl.READING_DIRECTION, ReaderControl.TWO_PAGE_SPREAD, ReaderControl.ANNOTATE,
        ReaderControl.BOOKMARK_LIST, ReaderControl.IMAGE_ADJUST, ReaderControl.CONVERT -> ReaderControlGroup.RASTER
        else -> ReaderControlGroup.TOOLS
    }

/**
 * Controls offered by the picker, grouped in display order. With a [bar] the picker lists what fits
 * that bar of [kind]; without one it lists tap-zone actions of every reader, starting with None.
 */
internal fun readerControlPickerGroups(
    kind: ReaderKind,
    bar: com.huangder.lumibooks.domain.model.ReaderBar?
): List<Pair<ReaderControlGroup, List<ReaderControl>>> {
    val candidates = ReaderControl.entries.filter { control ->
        if (bar == null) {
            control.fitsTapZone
        } else {
            control != ReaderControl.MORE && control.fits(bar, kind)
        }
    }.sortedBy { it != ReaderControl.NONE }
    return ReaderControlGroup.entries.mapNotNull { group ->
        candidates.filter { it.group == group }.takeIf { it.isNotEmpty() }?.let { group to it }
    }
}
