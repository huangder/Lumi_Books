package com.huangder.lumibooks.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Test

class SpaceGateTest {
    @Test
    fun rejectsBlankAndWrongCodes() {
        assertFalse(SpaceGate.matches(""))
        assertFalse(SpaceGate.matches("   "))
        assertFalse(SpaceGate.matches("00000000"))
        assertFalse(SpaceGate.matches("lumi-space-gate:"))
    }
}
