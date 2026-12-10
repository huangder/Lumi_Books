package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.util.epub.EpubRenditionLayout
import org.junit.Assert.assertEquals
import org.junit.Test

class EpubDisplayFontSizeTest {
    @Test
    fun reflowableTextKeepsItsPixelSizeWhenDisplayDensityChanges() {
        val coverDensity = 560
        val innerDensity = 480
        for (fontSize in listOf(12f, 16f, 21.5f, 33f)) {
            val coverFontSize = epubFontSizeForDisplay(fontSize, coverDensity, coverDensity)
            val innerFontSize = epubFontSizeForDisplay(fontSize, innerDensity, coverDensity)

            assertEquals(coverFontSize * coverDensity, innerFontSize * innerDensity, 0.01f)
            val coverZoom = epubTextZoom(coverFontSize, EpubRenditionLayout.REFLOWABLE)
            val innerZoom = epubTextZoom(innerFontSize, EpubRenditionLayout.REFLOWABLE)
            val coverPixels = 16f * coverZoom / 100f * coverDensity / 160f
            val innerPixels = 16f * innerZoom / 100f * innerDensity / 160f
            assertEquals(coverPixels, innerPixels, 1f)
        }
    }

    @Test
    fun missingDensityUsesTheSavedFontSize() {
        assertEquals(20f, epubFontSizeForDisplay(20f, 0, 560), 0f)
        assertEquals(20f, epubFontSizeForDisplay(20f, 480, 0), 0f)
    }

    @Test
    fun fixedLayoutKeepsItsDocumentZoom() {
        val fontSize = epubFontSizeForDisplay(20f, 480, 560)
        assertEquals(100, epubTextZoom(fontSize, EpubRenditionLayout.PRE_PAGINATED))
    }
}
