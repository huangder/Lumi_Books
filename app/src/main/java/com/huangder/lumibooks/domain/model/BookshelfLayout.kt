package com.huangder.lumibooks.domain.model

/** Persisted values: never reinterpret the three existing layouts as column counts for Cover Flow. */
internal object BookshelfLayout {
    const val List = 1
    const val Grid = 2
    const val CompactGrid = 3
    const val CoverFlow = 4
    /** Book spines on wooden shelves. */
    const val Spine = 5
    /** Square tiles of three sizes packed on a four-column grid (official edition only). */
    const val Tiles = 6

    fun normalize(value: Int): Int = value.coerceIn(List, Tiles)
    fun conventional(value: Int): Int =
        if (value == CoverFlow || value == Spine || value == Tiles) Grid else value.coerceIn(List, CompactGrid)

    /** The saved mode as shown: Tiles falls back to Grid where tiles are unavailable, without rewriting the preference. */
    fun displayed(value: Int, tilesAvailable: Boolean): Int {
        val mode = normalize(value)
        return if (mode == Tiles && !tilesAvailable) Grid else mode
    }
}
