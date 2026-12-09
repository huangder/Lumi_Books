package com.huangder.lumibooks.ui.bookshelf.tiles

/** Tile footprints in grid units. Medium and wide tiles sit on the two-unit grid; small ones fill gaps. */
internal enum class TileSize(val storageKey: String, val columns: Int, val rows: Int) {
    Small("small", 1, 1),
    Medium("medium", 2, 2),
    Wide("wide", 4, 2);

    /** The next size in the corner button's cycle: small → medium → wide → small. */
    fun next(): TileSize = when (this) {
        Small -> Medium
        Medium -> Wide
        Wide -> Small
    }

    companion object {
        fun fromStorage(value: String?): TileSize? = entries.firstOrNull { it.storageKey == value }
    }
}

/** One shelf entry as the packer sees it. */
internal data class TileItem(val key: String, val size: TileSize)

internal data class TilePlacement(
    val key: String,
    val size: TileSize,
    /** Order of the item in the input, so callers can map back to their books and folders. */
    val index: Int,
    val row: Int,
    val column: Int
)

/** Two grid rows. Medium and wide tiles never straddle bands, so a band can be one lazy list item. */
internal data class TileBand(val index: Int, val placements: List<TilePlacement>)

internal object TileLayoutEngine {
    const val BAND_ROWS = 2

    /** Four columns on phones, as on the original start screens; wider windows add whole medium tiles. */
    fun columnsFor(widthDp: Float): Int = when {
        widthDp >= 840f -> 8
        widthDp >= 600f -> 6
        else -> 4
    }

    /**
     * Start-screen proportions: gutters are 2.5% and side margins 5% of the width (12 and 24 px
     * on the original 480 px screens), capped so wide windows do not get huge seams.
     */
    fun gutterFor(widthDp: Float): Float = (widthDp * 0.025f).coerceIn(4f, 10f)
    fun marginFor(widthDp: Float): Float = (widthDp * 0.05f).coerceIn(12f, 24f)

    /**
     * Packs [items] in order, each at the first free spot that fits, scanning rows top to bottom.
     * Small tiles therefore fill the holes left beside larger ones, the way a start screen does.
     * Medium and wide tiles stay on even rows and columns so the grid reads as two-unit blocks.
     */
    fun pack(items: List<TileItem>, columns: Int): List<TilePlacement> {
        require(columns >= TileSize.Wide.columns && columns % 2 == 0) { "columns must be an even number ≥ 4" }
        val occupied = ArrayList<BooleanArray>()
        fun rowAt(row: Int): BooleanArray {
            while (occupied.size <= row) occupied.add(BooleanArray(columns))
            return occupied[row]
        }
        fun fits(row: Int, column: Int, size: TileSize): Boolean {
            if (column + size.columns > columns) return false
            for (r in row until row + size.rows) {
                val cells = rowAt(r)
                for (c in column until column + size.columns) if (cells[c]) return false
            }
            return true
        }
        // The first row that still has a free cell; nothing above it can take another tile.
        var firstOpenRow = 0
        val result = ArrayList<TilePlacement>(items.size)
        items.forEachIndexed { index, item ->
            val size = item.size
            val step = if (size == TileSize.Small) 1 else 2
            var row = if (step == 2) firstOpenRow - firstOpenRow % 2 else firstOpenRow
            var placed = false
            while (!placed) {
                var column = 0
                while (column + size.columns <= columns) {
                    if (fits(row, column, size)) {
                        for (r in row until row + size.rows) {
                            val cells = rowAt(r)
                            for (c in column until column + size.columns) cells[c] = true
                        }
                        result.add(TilePlacement(item.key, size, index, row, column))
                        placed = true
                        break
                    }
                    column += step
                }
                if (!placed) row += step
            }
            while (firstOpenRow < occupied.size && occupied[firstOpenRow].all { it }) firstOpenRow++
        }
        return result
    }

    /** Groups placements into [BAND_ROWS]-row bands, each sorted by position. Trailing empty bands are dropped. */
    fun bands(placements: List<TilePlacement>): List<TileBand> {
        if (placements.isEmpty()) return emptyList()
        val byBand = placements.groupBy { it.row / BAND_ROWS }
        val last = byBand.keys.max()
        return (0..last).map { band ->
            TileBand(band, byBand[band].orEmpty().sortedWith(compareBy({ it.row }, { it.column })))
        }
    }

    /**
     * Sizes used on the shelf: a saved choice wins; otherwise the first book being read gets the
     * wide "continue reading" tile and everything else is medium.
     */
    fun resolveSizes(
        keys: List<String>,
        saved: Map<String, String>,
        firstReadingKey: String?
    ): List<TileItem> = keys.map { key ->
        val size = TileSize.fromStorage(saved[key])
            ?: if (key == firstReadingKey) TileSize.Wide else TileSize.Medium
        TileItem(key, size)
    }

    /** Moves [key] to [targetIndex] in [order]; used while a tile is dragged. */
    fun move(order: List<String>, key: String, targetIndex: Int): List<String> {
        val from = order.indexOf(key)
        if (from < 0) return order
        val to = targetIndex.coerceIn(0, order.lastIndex)
        if (from == to) return order
        return order.toMutableList().apply { add(to, removeAt(from)) }
    }
}
