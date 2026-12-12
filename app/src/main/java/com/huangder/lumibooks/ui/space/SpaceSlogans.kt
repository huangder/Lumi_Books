package com.huangder.lumibooks.ui.space

import java.time.Duration
import java.time.LocalDateTime
import kotlin.random.Random

/** The ten groups of the 150 home lines, in resource order. */
enum class SloganGroup { Daily, Morning, Afternoon, Night, Literary, Companion, Curious, Playful, Life, Brand }

data class SloganPick(val group: SloganGroup, val index: Int) {
    val key: String get() = "${group.name}:$index"

    companion object {
        fun parse(key: String): SloganPick? {
            val parts = key.split(':')
            if (parts.size != 2) return null
            val group = SloganGroup.entries.firstOrNull { it.name == parts[0] } ?: return null
            return parts[1].toIntOrNull()?.let { SloganPick(group, it) }
        }
    }
}

internal const val SLOGAN_RECENT_LIMIT = 20
internal const val SLOGAN_AWAY_DAYS = 3L
private const val PREFERRED_SHARE = 0.8f

/**
 * Chooses the large home line. The first visit ever gets the brand's opening line; a reader
 * returning after three days gets a "welcome back"; otherwise the time of day leads, with a
 * fifth of picks drawn from the everyday and brand lines so mornings do not repeat the same
 * fifteen. The [slot] seeds the choice, so it holds until the time of day changes.
 */
fun pickSlogan(
    now: LocalDateTime,
    lastOpenedAt: LocalDateTime?,
    firstVisit: Boolean,
    recent: List<String>,
    groupSize: Int = 15
): SloganPick {
    if (firstVisit) return SloganPick(SloganGroup.Brand, 14)
    val random = Random(sloganSlot(now, lastOpenedAt).hashCode().toLong())
    val away = lastOpenedAt != null && Duration.between(lastOpenedAt, now).toDays() >= SLOGAN_AWAY_DAYS
    val pool: List<SloganGroup> = when {
        away -> if (random.nextInt(5) == 0) return SloganPick(SloganGroup.Daily, 2) else listOf(SloganGroup.Companion)
        else -> when (val preferred = timeGroup(now.hour)) {
            null -> listOf(
                SloganGroup.Daily, SloganGroup.Literary, SloganGroup.Curious,
                SloganGroup.Playful, SloganGroup.Life, SloganGroup.Brand
            )
            else -> if (random.nextFloat() < PREFERRED_SHARE) listOf(preferred) else listOf(SloganGroup.Daily, SloganGroup.Brand)
        }
    }
    val all = pool.flatMap { g -> (0 until groupSize).map { SloganPick(g, it) } }
    val fresh = all.filter { it.key !in recent }.ifEmpty { all }
    return fresh[random.nextInt(fresh.size)]
}

/** 05–10 morning, 12–17 afternoon, 20–05 night; the gaps mix every other group. */
internal fun timeGroup(hour: Int): SloganGroup? = when (hour) {
    in 5..9 -> SloganGroup.Morning
    in 12..16 -> SloganGroup.Afternoon
    in 20..23, in 0..4 -> SloganGroup.Night
    else -> null
}

/** The line stays put within one slot: the same day, the same part of it, the same mood. */
fun sloganSlot(now: LocalDateTime, lastOpenedAt: LocalDateTime?): String {
    val away = lastOpenedAt != null && Duration.between(lastOpenedAt, now).toDays() >= SLOGAN_AWAY_DAYS
    // Night spans midnight: hours before five still belong to the previous evening.
    val day = if (now.hour < 5) now.toLocalDate().minusDays(1) else now.toLocalDate()
    return "$day/${timeGroup(now.hour)?.name ?: "mixed${now.hour / 12}"}/${if (away) "away" else "here"}"
}
