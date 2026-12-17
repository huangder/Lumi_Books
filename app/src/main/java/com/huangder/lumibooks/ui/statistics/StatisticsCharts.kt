package com.huangder.lumibooks.ui.statistics

import com.huangder.lumibooks.domain.model.ActivityDuration
import java.time.DayOfWeek
import java.time.LocalDate

internal data class StatisticsCharts(
    val bars: ActivityBarData,
    val calendar: ActivityCalendarData?
)

internal data class ActivityBarData(
    val days: List<LocalDate>,
    val values: List<Long>,
    val maximum: Long,
    val average: Long,
    val today: LocalDate
)

internal data class ActivityCalendarData(
    val period: StatisticsPeriod,
    val weeks: List<List<LocalDate?>>,
    val maximum: Long,
    val today: LocalDate,
    val todayWeek: Int
)

internal fun prepareStatisticsCharts(
    selection: StatisticsSelection,
    insights: ReadingInsights,
    today: LocalDate
): StatisticsCharts {
    val range = selection.range(today)
    val (days, daily) = when (selection.scope) {
        StatisticsScope.ALL -> StatisticsPeriod(today.minusDays(29), today).days to insights.daily
        StatisticsScope.YEAR -> monthlyTotals(range.start.year, insights.daily)
        else -> range.days to insights.daily
    }
    val calendar = when (selection.scope) {
        StatisticsScope.MONTH, StatisticsScope.YEAR ->
            prepareActivityCalendar(range, insights.daily, today, DayOfWeek.SUNDAY)
        else -> null
    }
    return StatisticsCharts(prepareActivityBars(days, daily, today), calendar)
}

internal data class ActivityAxis(val stepMinutes: Long, val intervals: Int) {
    val maximumMillis = stepMinutes * intervals * 60_000L
}

internal fun activityAxis(peakMillis: Long): ActivityAxis {
    val minutes = (peakMillis.coerceAtLeast(1L) - 1) / 60_000L + 1
    val step = longArrayOf(1, 2, 5, 15, 30, 60, 120, 180, 240, 360, 720)
        .firstOrNull { minutes <= it * 4 }
        ?: ((minutes - 1) / (4 * 1440) + 1) * 1440
    return ActivityAxis(step, if (minutes <= step * 3) 3 else 4)
}

internal fun prepareActivityBars(
    days: List<LocalDate>,
    daily: Map<LocalDate, ActivityDuration>,
    today: LocalDate
): ActivityBarData {
    val values = days.map { daily[it]?.totalDuration ?: 0L }
    val maximum = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    var elapsed = 0
    var total = 0L
    days.forEachIndexed { index, day ->
        if (day <= today) {
            elapsed++
            total += values[index]
        }
    }
    val average = if (elapsed == 0) 0L else total / elapsed
    return ActivityBarData(days, values, maximum, average, today)
}

internal fun prepareActivityCalendar(
    period: StatisticsPeriod,
    daily: Map<LocalDate, ActivityDuration>,
    today: LocalDate,
    firstDayOfWeek: DayOfWeek
): ActivityCalendarData {
    val leading = (period.start.dayOfWeek.value - firstDayOfWeek.value + 7) % 7
    val weeks = (List<LocalDate?>(leading) { null } + period.days).chunked(7)
    val maximum = daily.values.maxOfOrNull { it.totalDuration }?.coerceAtLeast(1L) ?: 1L
    val todayWeek = weeks.indexOfFirst { today in it }.coerceAtLeast(0)
    return ActivityCalendarData(period, weeks, maximum, today, todayWeek)
}

internal fun monthlyTotals(
    year: Int,
    daily: Map<LocalDate, ActivityDuration>
): Pair<List<LocalDate>, Map<LocalDate, ActivityDuration>> {
    val reading = LongArray(12)
    val listening = LongArray(12)
    for ((date, duration) in daily) {
        if (date.year != year) continue
        val month = date.monthValue - 1
        reading[month] += duration.readingDuration
        listening[month] += duration.listeningDuration
    }
    val months = (1..12).map { LocalDate.of(year, it, 1) }
    return months to months.associateWith { month ->
        val index = month.monthValue - 1
        ActivityDuration(reading[index], listening[index])
    }
}
