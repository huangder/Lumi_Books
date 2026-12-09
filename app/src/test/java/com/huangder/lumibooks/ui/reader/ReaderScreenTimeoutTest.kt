package com.huangder.lumibooks.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderScreenTimeoutTest {
    private var systemTimeoutMs = 60_000
    private var writeAllowed = true
    private val writes = mutableListOf<Int>()
    private val screenTimeout = ReaderScreenTimeout(
        readTimeoutMs = { systemTimeoutMs },
        writeTimeoutMs = { timeoutMs ->
            if (writeAllowed) {
                writes += timeoutMs
                systemTimeoutMs = timeoutMs
            }
            writeAllowed
        }
    )

    @Test
    fun reenteringReaderRestoresLatestSystemTimeout() {
        screenTimeout.applyOverride(600_000)
        assertEquals(600_000, systemTimeoutMs)
        screenTimeout.restore()
        assertEquals(60_000, systemTimeoutMs)

        systemTimeoutMs = 300_000
        screenTimeout.applyOverride(600_000)
        assertEquals(600_000, systemTimeoutMs)
        screenTimeout.restore()

        assertEquals(listOf(600_000, 60_000, 600_000, 300_000), writes)
    }

    @Test
    fun followingSystemLeavesItsTimeoutAlone() {
        screenTimeout.restore()
        systemTimeoutMs = 300_000
        screenTimeout.restore()

        assertEquals(300_000, systemTimeoutMs)
        assertEquals(emptyList<Int>(), writes)
    }

    @Test
    fun changingReaderTimeoutKeepsOriginalUntilReturningToFollowSystem() {
        screenTimeout.applyOverride(600_000)
        screenTimeout.applyOverride(900_000)
        screenTimeout.restore()
        screenTimeout.restore()

        assertEquals(listOf(600_000, 900_000, 60_000), writes)
    }

    @Test
    fun leavingReaderPreservesSystemChangeMadeDuringOverride() {
        screenTimeout.applyOverride(600_000)
        systemTimeoutMs = 300_000
        screenTimeout.restore()

        assertEquals(300_000, systemTimeoutMs)
        assertEquals(listOf(600_000), writes)
    }

    @Test
    fun choosingAnotherOverrideAfterSystemChangeRestoresNewSystemValue() {
        screenTimeout.applyOverride(600_000)
        systemTimeoutMs = 300_000
        screenTimeout.applyOverride(900_000)
        screenTimeout.restore()

        assertEquals(listOf(600_000, 900_000, 300_000), writes)
    }

    @Test
    fun failedOverrideDoesNotClaimTheSystemSetting() {
        writeAllowed = false
        screenTimeout.applyOverride(600_000)
        writeAllowed = true
        systemTimeoutMs = 600_000
        screenTimeout.restore()

        assertEquals(600_000, systemTimeoutMs)
        assertEquals(emptyList<Int>(), writes)
    }
}
