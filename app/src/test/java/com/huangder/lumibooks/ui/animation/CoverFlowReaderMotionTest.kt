package com.huangder.lumibooks.ui.animation

import org.junit.Assert.*
import org.junit.Test

class CoverFlowReaderMotionTest {
    @Test fun `adjacent covers leave before the live reader appears`() {
        assertEquals(0f, CoverFlowReaderMotion.readerAlpha(0.34f), 0f)
        assertEquals(1f, CoverFlowReaderMotion.sideExit(0.34f), 0f)
    }

    @Test fun `live reader settles at full scale and opacity`() {
        assertTrue(CoverFlowReaderMotion.readerAlpha(0.6f) > 0f)
        assertTrue(CoverFlowReaderMotion.readerScale(0.6f) > CoverFlowReaderMotion.readerScale(0.34f))
        assertEquals(1f, CoverFlowReaderMotion.readerAlpha(1f), 0.0001f)
        assertEquals(1f, CoverFlowReaderMotion.readerScale(1f), 0.0001f)
    }

}
