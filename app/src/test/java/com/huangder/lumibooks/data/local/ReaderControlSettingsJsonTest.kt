package com.huangder.lumibooks.data.local

import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderControlSettings
import com.huangder.lumibooks.domain.model.ReaderControlSize
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.ReaderTapZones
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderControlSettingsJsonTest {
    @Test fun customizedSettingsRoundTrip() {
        val defaults = ReaderControlSettings()
        val settings = defaults
            .withLayout(defaults.textTop.add(ReaderControl.SEARCH, ReaderControlSize.WIDE).add(ReaderControl.SEARCH))
            .withLayout(
                defaults.textBottom
                    .add(ReaderControl.CATALOG, ReaderControlSize.LARGE)
                    .resize(defaults.textBottom.slots[0].id, ReaderControlSize.TALL)
            )
            .withLayout(defaults.rasterBottom.add(ReaderControl.NOTES))
            .copy(tapZones = ReaderTapZones().with(1, ReaderControl.TTS_PLAY_PAUSE).with(7, ReaderControl.MENU))
        assertEquals(settings, decodeReaderControlSettings(encodeReaderControlSettings(settings)))
    }

    @Test fun sizesAreStoredByKey() {
        val json = JSONObject(encodeReaderControlSettings(ReaderControlSettings()))
        val first = json.getJSONArray("textBottom").getJSONObject(0)
        assertEquals("notes", first.getString("control"))
        assertEquals("2x1", first.getString("size"))
    }

    @Test fun tapZonesAreOmittedUntilCustomized() {
        val encoded = encodeReaderControlSettings(ReaderControlSettings())
        assertFalse(JSONObject(encoded).has("tapZones"))
        assertNull(decodeReaderControlSettings(encoded).tapZones)
    }

    @Test fun missingOrUnreadableDataYieldsDefaults() {
        val defaults = ReaderControlSettings()
        assertEquals(defaults, decodeReaderControlSettings(null))
        assertEquals(defaults, decodeReaderControlSettings(""))
        assertEquals(defaults, decodeReaderControlSettings("not json"))
        assertEquals(defaults, decodeReaderControlSettings("[]"))
        assertEquals(defaults, decodeReaderControlSettings("""{"v": 2, "textTop": 3, "tapZones": "x"}"""))
        // Layouts stored before the back button and title became controls are replaced.
        assertEquals(defaults, decodeReaderControlSettings("""{"textTop": [{"control": "search"}]}"""))
    }

    @Test fun unknownValuesAreSkippedAndRequiredSlotsRestored() {
        val decoded = decodeReaderControlSettings(
            """
            {
              "v": 2,
              "textTop": [{"id": "a", "control": "from_the_future", "size": "2x1"}, {"control": "search"}, 7],
              "textBottom": [{"id": "a", "control": "search", "size": "9x9"}],
              "tapZones": ["next_page", "from_the_future", 5]
            }
            """.trimIndent()
        )
        assertEquals(listOf(ReaderControl.SEARCH, ReaderControl.MORE), decoded.textTop.slots.map { it.control })
        assertEquals(listOf(ReaderControl.SEARCH, ReaderControl.CATALOG), decoded.textBottom.slots.map { it.control })
        assertEquals(ReaderControlSize.SMALL, decoded.textBottom.slots[0].size)
        assertEquals(ReaderBarLayout.default(ReaderBar.TOP, ReaderKind.RASTER), decoded.rasterTop)
        val zones = decoded.tapZones!!
        assertEquals(ReaderControl.NEXT_PAGE, zones[0])
        assertEquals(ReaderControl.NONE, zones[1])
        assertEquals(ReaderControl.NEXT_PAGE, zones[2])
        assertEquals(ReaderControl.MENU, zones[4])
    }
}
