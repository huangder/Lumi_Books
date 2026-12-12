package com.huangder.lumibooks.ui.space

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ReunionWindowTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 12)
    private fun at(date: LocalDate) = date.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `a long history gives today and the six days before it`() {
        val days = reunionWindow(today, at(today.minusYears(1)), zone)
        assertEquals((0L..6L).map { today.minusDays(it) }, days)
    }

    @Test
    fun `days before the first highlight are left out`() {
        val days = reunionWindow(today, at(today.minusDays(2)), zone)
        assertEquals(listOf(today, today.minusDays(1), today.minusDays(2)), days)
    }

    @Test
    fun `with nothing kept yet only today remains`() {
        assertEquals(listOf(today), reunionWindow(today, null, zone))
        assertEquals(listOf(today), reunionWindow(today, at(today.plusDays(3)), zone))
    }
}
