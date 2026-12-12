package com.huangder.lumibooks.ui.space

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyReunionTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 11)
    private fun at(date: LocalDate, hour: Int = 10) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private val books = listOf(
        ReunionBook("a", "Book A", finished = false, lastReadTime = at(today.minusDays(1))),
        ReunionBook("b", "Book B", finished = true, lastReadTime = at(today.minusDays(3)))
    )

    private fun highlight(key: String, book: String, created: LocalDate) =
        ReunionHighlight(key, book, "text $key", "", at(created))

    @Test
    fun sameDayGivesSameLetterRegardlessOfInputOrder() {
        val highlights = (1..40).map { highlight("h$it", if (it % 2 == 0) "a" else "b", today.minusDays(it * 9L)) }
        val first = selectDailyReunions(today, highlights, emptyList(), books, zone)
        val second = selectDailyReunions(today, highlights.reversed(), emptyList(), books, zone)
        assertEquals(first, second)
        assertTrue(first.size in 1..MAX_REUNIONS)
        assertEquals(first.size, first.map { it.key }.toSet().size)
    }

    @Test
    fun onlyMaterialFromBeforeTheDayCounts() {
        val highlights = listOf(highlight("new", "a", today), highlight("old", "a", today.minusDays(40)))
        val picked = selectDailyReunions(today, highlights, emptyList(), books, zone)
        assertTrue(picked.none { it.key == "new" })
        assertTrue(picked.any { it.key == "old" })
    }

    @Test
    fun onThisDayAndJustFinishedComeFirst() {
        val highlights = listOf(
            highlight("anniversary", "a", today.minusYears(2)),
            highlight("finished", "b", today.minusDays(5)),
            highlight("other", "a", today.minusDays(60))
        )
        val picked = selectDailyReunions(today, highlights, emptyList(), books, zone)
        assertEquals(ReunionReason.YearAgo, picked[0].reason)
        assertEquals("anniversary", picked[0].key)
        assertEquals(ReunionReason.JustFinished, picked[1].reason)
        assertEquals("finished", picked[1].key)
    }

    @Test
    fun hiddenOrMissingBooksAndEmptyLibraryGiveNothing() {
        val highlights = listOf(highlight("ghost", "missing", today.minusDays(50)))
        assertTrue(selectDailyReunions(today, highlights, emptyList(), books, zone).isEmpty())
        assertTrue(selectDailyReunions(today, emptyList(), emptyList(), books, zone).isEmpty())
    }

    @Test
    fun recentHighlightsStillLeaveOneLetter() {
        val highlights = listOf(highlight("recent", "a", today.minusDays(3)))
        val picked = selectDailyReunions(today, highlights, emptyList(), books, zone)
        assertEquals(listOf("recent"), picked.map { it.key })
        assertEquals(ReunionReason.Revisit, picked[0].reason)
    }

    @Test
    fun ownWordsAppearOnSomeDaysOnlyWhenOldEnough() {
        val words = listOf(ReunionWords("w1", "my words", "a", at(today.minusDays(30))))
        val fresh = listOf(ReunionWords("w2", "too new", "a", at(today.minusDays(2))))
        val days = (0 until 60).map { today.minusDays(it.toLong()) }
        assertTrue(days.any { d -> selectDailyReunions(d, emptyList(), words, books, zone).any { it.key == "w1" } })
        assertTrue(days.none { d -> selectDailyReunions(d, emptyList(), fresh, books, zone).any { it.key == "w2" } })
    }

    @Test
    fun lookbackChoosesAmongWeekMonthAndYearOverTheDays() {
        val reasons = (0 until 40).map { offset ->
            val day = today.minusDays(offset.toLong())
            val highlights = listOf(
                highlight("w$offset", "a", day.minusWeeks(1)),
                highlight("m$offset", "a", day.minusMonths(1)),
                highlight("y$offset", "a", day.minusYears(1))
            )
            selectDailyReunions(day, highlights, emptyList(), books, zone).first().reason
        }.toSet()
        assertEquals(setOf(ReunionReason.WeekAgo, ReunionReason.MonthAgo, ReunionReason.YearAgo), reasons)
    }

    @Test
    fun onlyOneLookbackPerDay() {
        val highlights = listOf(
            highlight("w", "a", today.minusWeeks(1)),
            highlight("m", "a", today.minusMonths(1)),
            highlight("y", "a", today.minusYears(1))
        )
        val picked = selectDailyReunions(today, highlights, emptyList(), books, zone)
        val lookbacks = setOf(ReunionReason.WeekAgo, ReunionReason.MonthAgo, ReunionReason.YearAgo)
        assertEquals(1, picked.count { it.reason in lookbacks })
    }
}
