package com.huangder.lumibooks.ui.navigation

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class GlassHomeBarTest {
    @Test fun tabsAndImportKeepTheSameWidthAcrossPhonesAndTablets() {
        // 248dp tabs, 12dp gap, 56dp import, 12dp safety inset on each side.
        for (width in listOf(340, 360, 420, 480, 840)) {
            assertEquals(340.dp, glassHomeRowWidth(width.dp))
        }
        assertEquals(320.dp, glassHomeRowWidth(320.dp))
    }
}
