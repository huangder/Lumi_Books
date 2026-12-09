package com.huangder.lumibooks.ui.bookshelf.tiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TileLayoutEngineTest {

    private fun items(vararg sizes: TileSize) = sizes.mapIndexed { i, s -> TileItem("k$i", s) }
    private fun List<TilePlacement>.at(key: String) = first { it.key == key }.let { it.row to it.column }

    @Test fun `medium tiles pair up across four columns`() {
        val placed = TileLayoutEngine.pack(items(TileSize.Medium, TileSize.Medium, TileSize.Medium), 4)
        assertEquals(0 to 0, placed.at("k0"))
        assertEquals(0 to 2, placed.at("k1"))
        assertEquals(2 to 0, placed.at("k2"))
    }

    @Test fun `a wide tile takes a whole band`() {
        val placed = TileLayoutEngine.pack(items(TileSize.Medium, TileSize.Wide, TileSize.Medium), 4)
        assertEquals(0 to 0, placed.at("k0"))
        assertEquals(2 to 0, placed.at("k1"))
        // The medium after the wide tile backfills the hole beside the first one.
        assertEquals(0 to 2, placed.at("k2"))
    }

    @Test fun `small tiles fill the gaps beside larger ones`() {
        val placed = TileLayoutEngine.pack(
            items(TileSize.Small, TileSize.Medium, TileSize.Small, TileSize.Small, TileSize.Small), 4
        )
        assertEquals(0 to 0, placed.at("k0"))
        // The medium cannot start on the taken cell, so it moves to the next two-unit column.
        assertEquals(0 to 2, placed.at("k1"))
        assertEquals(0 to 1, placed.at("k2"))
        assertEquals(1 to 0, placed.at("k3"))
        assertEquals(1 to 1, placed.at("k4"))
    }

    @Test fun `medium and wide tiles stay on even rows and columns`() {
        val sizes = listOf(TileSize.Small, TileSize.Wide, TileSize.Small, TileSize.Medium, TileSize.Small, TileSize.Medium)
        val placed = TileLayoutEngine.pack(sizes.mapIndexed { i, s -> TileItem("k$i", s) }, 4)
        placed.filter { it.size != TileSize.Small }.forEach {
            assertEquals("row of ${it.key}", 0, it.row % 2)
            assertEquals("column of ${it.key}", 0, it.column % 2)
        }
    }

    @Test fun `no two tiles overlap and none leaves the grid`() {
        val pattern = listOf(TileSize.Medium, TileSize.Small, TileSize.Wide, TileSize.Small, TileSize.Small, TileSize.Medium)
        for (columns in listOf(4, 6, 8)) {
            val list = (0 until 60).map { TileItem("k$it", pattern[it % pattern.size]) }
            val placed = TileLayoutEngine.pack(list, columns)
            assertEquals(list.size, placed.size)
            val cells = HashSet<Pair<Int, Int>>()
            placed.forEach { p ->
                assertTrue(p.column + p.size.columns <= columns)
                for (r in p.row until p.row + p.size.rows) for (c in p.column until p.column + p.size.columns) {
                    assertTrue("overlap at $r,$c", cells.add(r to c))
                }
            }
        }
    }

    @Test fun `bands hold whole tiles`() {
        val placed = TileLayoutEngine.pack(items(TileSize.Wide, TileSize.Small, TileSize.Medium), 4)
        val bands = TileLayoutEngine.bands(placed)
        assertEquals(2, bands.size)
        assertEquals(listOf("k0"), bands[0].placements.map { it.key })
        assertEquals(listOf("k1", "k2"), bands[1].placements.map { it.key })
        bands.forEach { band ->
            band.placements.forEach { p ->
                assertEquals(band.index, p.row / TileLayoutEngine.BAND_ROWS)
                assertEquals(band.index, (p.row + p.size.rows - 1) / TileLayoutEngine.BAND_ROWS)
            }
        }
        assertTrue(TileLayoutEngine.bands(emptyList()).isEmpty())
    }

    @Test fun `saved sizes win and the first book being read is wide`() {
        val resolved = TileLayoutEngine.resolveSizes(
            keys = listOf("f:a", "b:1", "b:2", "b:3"),
            saved = mapOf("b:3" to "small", "b:1" to "bogus"),
            firstReadingKey = "b:2"
        )
        assertEquals(
            listOf(TileSize.Medium, TileSize.Medium, TileSize.Wide, TileSize.Small),
            resolved.map { it.size }
        )
        val chosen = TileLayoutEngine.resolveSizes(listOf("b:2"), mapOf("b:2" to "medium"), "b:2")
        assertEquals(TileSize.Medium, chosen.single().size)
    }

    @Test fun `sizes cycle and round-trip through storage`() {
        assertEquals(TileSize.Medium, TileSize.Small.next())
        assertEquals(TileSize.Wide, TileSize.Medium.next())
        assertEquals(TileSize.Small, TileSize.Wide.next())
        TileSize.entries.forEach { assertEquals(it, TileSize.fromStorage(it.storageKey)) }
        assertEquals(null, TileSize.fromStorage(null))
    }

    @Test fun `columns grow with the window in whole medium tiles`() {
        assertEquals(4, TileLayoutEngine.columnsFor(360f))
        assertEquals(6, TileLayoutEngine.columnsFor(600f))
        assertEquals(8, TileLayoutEngine.columnsFor(900f))
    }

    @Test fun `spacing follows start-screen proportions`() {
        assertEquals(12f * 360f / 480f, TileLayoutEngine.gutterFor(360f), 0.01f)
        assertEquals(24f * 360f / 480f, TileLayoutEngine.marginFor(360f), 0.01f)
        assertEquals(10f, TileLayoutEngine.gutterFor(1200f), 0.01f)
        assertEquals(24f, TileLayoutEngine.marginFor(1200f), 0.01f)
    }

    @Test fun `moving a key reorders around it`() {
        val order = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), TileLayoutEngine.move(order, "a", 2))
        assertEquals(listOf("d", "a", "b", "c"), TileLayoutEngine.move(order, "d", 0))
        assertEquals(order, TileLayoutEngine.move(order, "x", 1))
        assertEquals(listOf("b", "c", "d", "a"), TileLayoutEngine.move(order, "a", 99))
        assertTrue(TileLayoutEngine.move(order, "b", 1) === order)
    }
}
