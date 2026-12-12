package com.huangder.lumibooks.ui.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class SpaceSlogansTest {
    private val now = LocalDateTime.of(2026, 5, 10, 8, 0)

    @Test fun firstVisitIsBrandOpeningLine() {
        assertEquals(SloganPick(SloganGroup.Brand, 14), pickSlogan(now, null, true, emptyList()))
    }

    @Test fun awayReaderGetsCompanionOrDaily2() {
        for (d in 0 until 200L) {
            val n = now.plusDays(d).withHour((d % 24).toInt())
            val p = pickSlogan(n, n.minusDays(SLOGAN_AWAY_DAYS), false, emptyList())
            assertTrue(p.toString(), p.group == SloganGroup.Companion || p == SloganPick(SloganGroup.Daily, 2))
        }
    }

    @Test fun timeGroupMapping() {
        for (h in 5..9) assertEquals(SloganGroup.Morning, timeGroup(h))
        for (h in 12..16) assertEquals(SloganGroup.Afternoon, timeGroup(h))
        for (h in 20..23) assertEquals(SloganGroup.Night, timeGroup(h))
        for (h in 0..4) assertEquals(SloganGroup.Night, timeGroup(h))
        for (h in listOf(10, 11, 17, 18, 19)) assertNull(timeGroup(h))
    }

    @Test fun slotIsStableWithinSlotAndNightWrapsMidnight() {
        assertEquals(sloganSlot(now, null), sloganSlot(now.withHour(9).withMinute(59), null))
        assertNotEquals(sloganSlot(now, null), sloganSlot(now.withHour(13), null))
        val evening = LocalDateTime.of(2026, 5, 10, 23, 0)
        val after = LocalDateTime.of(2026, 5, 11, 4, 59)
        assertEquals(sloganSlot(evening, null), sloganSlot(after, null))
        assertNotEquals(sloganSlot(evening, null), sloganSlot(after.withHour(5), null))
    }

    @Test fun picksAreStableWithinSlot() {
        val a = pickSlogan(now, null, false, emptyList())
        assertEquals(a, pickSlogan(now.withMinute(40), null, false, emptyList()))
    }

    @Test fun picksExcludeRecent() {
        for (d in 0 until 100L) {
            val n = now.plusDays(d).withHour((d % 24).toInt())
            val first = pickSlogan(n, null, false, emptyList())
            val second = pickSlogan(n, null, false, listOf(first.key))
            assertNotEquals(first, second)
        }
    }

    @Test fun parseRoundTrips() {
        for (g in SloganGroup.entries) for (i in listOf(0, 7, 14)) {
            val p = SloganPick(g, i)
            assertEquals(p, SloganPick.parse(p.key))
        }
        assertNull(SloganPick.parse("Nope:1"))
        assertNull(SloganPick.parse("Daily"))
        assertNull(SloganPick.parse("Daily:x"))
    }
}
