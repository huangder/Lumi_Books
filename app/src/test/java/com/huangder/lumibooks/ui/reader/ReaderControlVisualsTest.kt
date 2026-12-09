package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderControlVisualsTest {
    @Test fun everyControlHasALabelAndIcon() {
        ReaderControl.entries.forEach { control ->
            control.labelRes()
            control.icon(active = false)
            control.icon(active = true)
        }
    }

    @Test fun moreMenuListsAvailableFeaturesMissingFromBothBars() {
        val top = ReaderBarLayout.default(ReaderBar.TOP, ReaderKind.TEXT)
        val bottom = ReaderBarLayout.default(ReaderBar.BOTTOM, ReaderKind.TEXT)
        val unavailable = setOf(ReaderControl.TXT_EDIT, ReaderControl.TXT_ENCODING, ReaderControl.TXT_TOC_RULE)
        val more = readerMoreMenuControls(ReaderKind.TEXT, top, bottom) { it !in unavailable }
        assertFalse(ReaderControl.LISTEN in more)
        assertFalse(ReaderControl.SEARCH in more)
        assertFalse(ReaderControl.CATALOG in more)
        assertTrue(ReaderControl.LINE_GUIDE in more)
        assertTrue(ReaderControl.FOREIGN_LANGUAGE_MODE in more)
        assertTrue(ReaderControl.FOREIGN_LANGUAGE_MODE.isToggle)
        assertFalse(ReaderControl.FOREIGN_LANGUAGE_MODE in
            readerMoreMenuControls(ReaderKind.TEXT, top, bottom) { it != ReaderControl.FOREIGN_LANGUAGE_MODE })
        assertTrue(unavailable.none { it in more })

        val withoutListen = top.remove(top.slots.first { it.control == ReaderControl.LISTEN }.id)
        assertEquals(ReaderControl.LISTEN, readerMoreMenuControls(ReaderKind.TEXT, withoutListen, bottom) { true }.first())
    }

    @Test fun slidersSnapToTheirSteps() {
        val font = ReaderControl.FONT_SIZE_SLIDER.sliderSpec()!!
        assertEquals(18f, font.snap(18.4f))
        assertEquals(font.max, font.fromFraction(2f))
        assertEquals(0f, font.toFraction(font.min - 5f))
        val speed = ReaderControl.AUTO_READING_SPEED_SLIDER.sliderSpec()!!
        assertEquals(1.25f, speed.snap(1.2f))
        assertEquals("1.25x", ReaderControl.AUTO_READING_SPEED_SLIDER.formatSliderValue(1.25f))
        assertEquals("40%", ReaderControl.BRIGHTNESS_SLIDER.formatSliderValue(0.4f))
    }

    @Test fun pickerOffersWhatFitsTheTarget() {
        val bottom = readerControlPickerGroups(ReaderKind.TEXT, ReaderBar.BOTTOM).flatMap { it.second }
        assertTrue(ReaderControl.BRIGHTNESS_SLIDER in bottom)
        assertFalse(ReaderControl.MORE in bottom)
        assertFalse(ReaderControl.PAGE_MODE in bottom)
        assertFalse(ReaderControl.TTS_PLAY_PAUSE in bottom)

        val top = readerControlPickerGroups(ReaderKind.TEXT, ReaderBar.TOP).flatMap { it.second }
        assertFalse(ReaderControl.BRIGHTNESS_SLIDER in top)
        assertFalse(ReaderControl.MORE in top)
        assertFalse(ReaderControl.TTS_PLAY_PAUSE in top)

        val taps = readerControlPickerGroups(ReaderKind.TEXT, null)
        assertEquals(ReaderControl.NONE, taps.first().second.first())
        val tapControls = taps.flatMap { it.second }
        assertTrue(ReaderControl.MENU in tapControls)
        assertTrue(ReaderControl.TTS_PLAY_PAUSE in tapControls)
        assertFalse(ReaderControl.INFO in tapControls)
        assertFalse(ReaderControl.FONT_SIZE_SLIDER in tapControls)
    }

    @Test fun barsOfferSlidersInsteadOfStepButtons() {
        val bottom = readerControlPickerGroups(ReaderKind.TEXT, ReaderBar.BOTTOM).flatMap { it.second }
        assertFalse(ReaderControl.BRIGHTNESS_UP in bottom)
        assertFalse(ReaderControl.FONT_SIZE_DOWN in bottom)
        assertTrue(ReaderControl.FONT_SIZE_SLIDER in bottom)
        val taps = readerControlPickerGroups(ReaderKind.TEXT, null).flatMap { it.second }
        assertTrue(ReaderControl.BRIGHTNESS_UP in taps)
    }

    @Test fun recommendationsFitTheirBar() {
        ReaderKind.entries.forEach { kind ->
            ReaderBar.entries.forEach { bar ->
                val recommended = readerControlRecommendations(kind, bar)
                assertTrue(recommended.isNotEmpty())
                assertTrue(recommended.all { (control, size) -> control.fits(bar, kind) && size in control.allowedSizes })
                assertTrue(recommended.map { it.second }.toSet().size > 1)
            }
        }
    }

    @Test fun maxRowsUseHalfTheScreen() {
        // 800 dp screen: 400 - 48 reserved = 352 dp; rows of 48 dp with 10 dp gaps -> 6 rows.
        assertEquals(6, readerControlMaxRows(800.androidx(), 48.androidx(), 10.androidx(), 48.androidx()))
        assertEquals(1, readerControlMaxRows(100.androidx(), 48.androidx(), 10.androidx(), 48.androidx()))
    }

    private fun Int.androidx() = androidx.compose.ui.unit.Dp(toFloat())
}
