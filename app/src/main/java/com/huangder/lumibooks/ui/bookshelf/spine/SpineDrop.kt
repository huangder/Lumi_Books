package com.huangder.lumibooks.ui.bookshelf.spine

/** A shelf may already be drawn behind the splash. Start and end at rest, never hide a book. */
internal object SpineDrop {
    private const val LIFT_MS = 48
    private const val FALL_MS = 88
    private const val REBOUND_MS = 40
    private const val STAGGER_MS = 20
    private const val LAND_MS = LIFT_MS + FALL_MS

    /** At most four rows: 236 ms at the normal motion speed. */
    fun duration(rowCount: Int): Int = LAND_MS + REBOUND_MS + (rowCount - 1) * STAGGER_MS

    /** One shared landing tick. A late or skipped frame must not trigger catch-up feedback. */
    fun landing(elapsedMs: Float): Boolean = elapsedMs >= LAND_MS && elapsedMs < LAND_MS + REBOUND_MS

    /** Fraction of the row's clearance, evaluated once per occupied row, not per book. */
    fun lift(elapsedMs: Float, row: Int): Float {
        val t = elapsedMs - row * STAGGER_MS
        return when {
            t <= 0f || t >= LAND_MS + REBOUND_MS -> 0f
            t < LIFT_MS -> {
                val u = t / LIFT_MS
                u * (2f - u)
            }
            t < LAND_MS -> {
                val u = (t - LIFT_MS) / FALL_MS
                1f - u * u
            }
            else -> {
                val u = (t - LAND_MS) / REBOUND_MS
                0.5f * u * (1f - u)
            }
        }
    }

    /** Bounds are in the bay's logical shelf coordinates, not screen coordinates. */
    fun collectVisible(page: SpinePage, start: Float, end: Float, rows: MutableMap<String, Int>) {
        page.rows.forEachIndexed { row, shelf ->
            for (item in shelf.items) {
                // Ignore the sliver of the neighbouring bay inside LazyRow's edge padding.
                val center = item.x + item.width / 2f
                if (center >= start && center < end) rows[item.id] = row
            }
        }
    }
}
