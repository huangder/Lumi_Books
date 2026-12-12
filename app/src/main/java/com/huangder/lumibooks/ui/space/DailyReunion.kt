package com.huangder.lumibooks.ui.space

import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Why a sentence came back today; decides the small label above it. */
enum class ReunionReason { WeekAgo, MonthAgo, YearAgo, JustFinished, LongAgo, YourWords, Revisit }

/** A highlight the reader made, reduced to what a reunion needs. */
data class ReunionHighlight(
    val key: String,
    val bookId: String,
    val text: String,
    val note: String,
    val createdAt: Long
)

/** A sentence the reader wrote in Space. */
data class ReunionWords(
    val id: String,
    val text: String,
    val bookId: String?,
    val createdAt: Long
)

data class ReunionBook(val id: String, val title: String, val finished: Boolean, val lastReadTime: Long)

data class ReunionItem(
    val reason: ReunionReason,
    /** Highlight key (note sync id) or reflection id; stable for the day. */
    val key: String,
    val text: String,
    val note: String,
    val bookId: String?,
    val bookTitle: String?,
    val createdAt: Long,
    /** True for a highlight, which can carry a reply; false for the reader's own words. */
    val isHighlight: Boolean
)

internal const val MAX_REUNIONS = 3
private const val JUST_FINISHED_DAYS = 14L
private const val LONG_AGO_DAYS = 30L
private const val OWN_WORDS_MIN_AGE_DAYS = 7L
private const val MAX_TEXT_LENGTH = 280

/**
 * Picks up to three reunions for [date]. Only material created before that day counts and
 * every pick is seeded by the date, so the page stays the same all day and an earlier day
 * can be revisited with the same letter (unless its sentences were since deleted).
 */
fun selectDailyReunions(
    date: LocalDate,
    highlights: List<ReunionHighlight>,
    words: List<ReunionWords>,
    books: List<ReunionBook>,
    zone: ZoneId = ZoneId.systemDefault()
): List<ReunionItem> {
    val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
    val bookById = books.associateBy { it.id }
    val random = Random(date.toEpochDay() * 31 + 7)
    val eligible = highlights
        .filter { it.createdAt < dayStart && it.text.isNotBlank() && it.bookId in bookById }
        .sortedBy { it.key }
    val picked = ArrayList<ReunionItem>(MAX_REUNIONS)
    val used = HashSet<String>()

    fun take(reason: ReunionReason, pool: List<ReunionHighlight>) {
        if (picked.size >= MAX_REUNIONS) return
        val choices = pool.filter { it.key !in used }
        if (choices.isEmpty()) return
        val h = choices[random.nextInt(choices.size)]
        used += h.key
        picked += ReunionItem(
            reason, h.key, h.text.trim().take(MAX_TEXT_LENGTH), h.note.trim(), h.bookId,
            bookById[h.bookId]?.title, h.createdAt, isHighlight = true
        )
    }

    // 1. Looking back: a week, a month or a year ago today, in a random order per day; the
    //    first one that has something wins, so a young library still gets its anniversary.
    fun createdOn(h: ReunionHighlight) = java.time.Instant.ofEpochMilli(h.createdAt).atZone(zone).toLocalDate()
    val lookbacks = listOf(ReunionReason.WeekAgo, ReunionReason.MonthAgo, ReunionReason.YearAgo).shuffled(random)
    for (reason in lookbacks) {
        val pool = when (reason) {
            ReunionReason.WeekAgo -> date.minusWeeks(1).let { day -> eligible.filter { createdOn(it) == day } }
            ReunionReason.MonthAgo -> date.minusMonths(1).let { day -> eligible.filter { createdOn(it) == day } }
            else -> eligible.filter {
                val created = createdOn(it)
                created.year < date.year && created.monthValue == date.monthValue && created.dayOfMonth == date.dayOfMonth
            }
        }
        if (pool.isNotEmpty()) {
            take(reason, pool)
            break
        }
    }
    // 2. A line from a book finished in the last two weeks.
    val finishedSince = date.minusDays(JUST_FINISHED_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()
    val recentlyFinished = books
        .filter { it.finished && it.lastReadTime in finishedSince until dayStart }
        .mapTo(HashSet()) { it.id }
    take(ReunionReason.JustFinished, eligible.filter { it.bookId in recentlyFinished })
    // 3. Something the reader wrote here, at least a week old.
    val ownWordsBefore = date.minusDays(OWN_WORDS_MIN_AGE_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()
    val oldWords = words.filter { it.createdAt < ownWordsBefore && it.text.isNotBlank() }.sortedBy { it.id }
    if (oldWords.isNotEmpty() && picked.size < MAX_REUNIONS && random.nextInt(3) == 0) {
        val w = oldWords[random.nextInt(oldWords.size)]
        used += w.id
        picked += ReunionItem(
            ReunionReason.YourWords, w.id, w.text.trim().take(MAX_TEXT_LENGTH), "", w.bookId,
            w.bookId?.let { bookById[it]?.title }, w.createdAt, isHighlight = false
        )
    }
    // 4. A line not seen for a long time, preferring the oldest third.
    val longAgoBefore = date.minusDays(LONG_AGO_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()
    val longAgo = eligible.filter { it.createdAt < longAgoBefore }.sortedBy { it.createdAt }
    take(ReunionReason.LongAgo, longAgo.take(maxOf(1, (longAgo.size + 2) / 3)))
    // Always leave at least one letter when anything is eligible.
    if (picked.isEmpty()) take(ReunionReason.Revisit, eligible)
    return picked
}

/**
 * Days shown in the reunion pile: today, then earlier days back to [days] in all, never before
 * the day the reader's first highlight or written line was made ([earliestMillis]).
 */
fun reunionWindow(today: LocalDate, earliestMillis: Long?, zone: java.time.ZoneId, days: Int = 7): List<LocalDate> {
    val first = earliestMillis?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: today
    return (0 until days).map { today.minusDays(it.toLong()) }.filter { it == today || !it.isBefore(first) }
}
