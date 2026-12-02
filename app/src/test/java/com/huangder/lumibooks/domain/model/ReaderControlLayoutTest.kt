package com.huangder.lumibooks.domain.model

import com.huangder.lumibooks.domain.model.ReaderControl.BACK
import com.huangder.lumibooks.domain.model.ReaderControl.BOOKMARK
import com.huangder.lumibooks.domain.model.ReaderControl.CATALOG
import com.huangder.lumibooks.domain.model.ReaderControl.INFO
import com.huangder.lumibooks.domain.model.ReaderControl.LISTEN
import com.huangder.lumibooks.domain.model.ReaderControl.MENU
import com.huangder.lumibooks.domain.model.ReaderControl.MORE
import com.huangder.lumibooks.domain.model.ReaderControl.NEXT_PAGE
import com.huangder.lumibooks.domain.model.ReaderControl.NONE
import com.huangder.lumibooks.domain.model.ReaderControl.NOTES
import com.huangder.lumibooks.domain.model.ReaderControl.PAGE_MODE
import com.huangder.lumibooks.domain.model.ReaderControl.PREVIOUS_PAGE
import com.huangder.lumibooks.domain.model.ReaderControl.SEARCH
import com.huangder.lumibooks.domain.model.ReaderControl.THEME
import com.huangder.lumibooks.domain.model.ReaderControl.TITLE
import com.huangder.lumibooks.domain.model.ReaderControlSize.FULL
import com.huangder.lumibooks.domain.model.ReaderControlSize.LARGE
import com.huangder.lumibooks.domain.model.ReaderControlSize.LONG
import com.huangder.lumibooks.domain.model.ReaderControlSize.SMALL
import com.huangder.lumibooks.domain.model.ReaderControlSize.TALL
import com.huangder.lumibooks.domain.model.ReaderControlSize.WIDE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderControlLayoutTest {
    private val textTop = ReaderBarLayout.default(ReaderBar.TOP, ReaderKind.TEXT)
    private val textBottom = ReaderBarLayout.default(ReaderBar.BOTTOM, ReaderKind.TEXT)

    private fun ReaderBarLayout.controls() = slots.map { it.control }

    private fun slot(id: String, size: ReaderControlSize, control: ReaderControl = SEARCH) =
        ReaderControlSlot(id, control, size)

    private fun ReaderControlGridPlan.cells() = placements.map { Triple(it.slot.id, it.column, it.row) }

    @Test fun storageKeysAreUnique() {
        assertEquals(ReaderControl.entries.size, ReaderControl.entries.map { it.storageKey }.toSet().size)
        assertEquals(ReaderControlSize.entries.size, ReaderControlSize.entries.map { it.storageKey }.toSet().size)
    }

    @Test fun defaultsFollowTheBuiltInMenu() {
        assertEquals(listOf(BACK, TITLE, LISTEN, BOOKMARK, MORE), textTop.controls())
        // One row of the 8-column top grid: back, a 4-column title, three buttons.
        val top = textTop.plan()
        assertEquals(1, top.rowCount)
        assertEquals(listOf(0, 1, 5, 6, 7), top.placements.map { it.column })

        // Bottom bars are stored bottom-up: the action row first, the catalog on top.
        assertEquals(listOf(NOTES, SEARCH, THEME, INFO, CATALOG), textBottom.controls())
        val bottom = textBottom.plan()
        assertEquals(3, bottom.rowCount)
        assertEquals(listOf(2, 2, 2, 6, 6), bottom.placements.map { it.span })
        assertTrue(bottom.overflow.isEmpty())

        ReaderKind.entries.forEach { kind ->
            assertEquals(1, ReaderBarLayout.default(ReaderBar.TOP, kind).plan().rowCount)
        }
    }

    @Test fun moreStaysLastAndCannotBeRemovedMovedOrReplaced() {
        val more = textTop.slots.last()
        assertFalse(textTop.canRemove(more.id))
        assertFalse(textTop.canMove(more.id))
        assertSame(textTop, textTop.remove(more.id))
        assertSame(textTop, textTop.moveTo(more.id, 0))
        assertSame(textTop, textTop.replace(more.id, SEARCH))

        val added = textTop.add(SEARCH)
        assertEquals(listOf(BACK, TITLE, LISTEN, BOOKMARK, SEARCH, MORE), added.controls())
        val movedPastMore = added.moveTo(added.slots.first().id, 99)
        assertEquals(MORE, movedPastMore.controls().last())
        assertSame(textTop, textTop.add(MORE))
    }

    @Test fun backAndTitleAreOrdinaryTopBarControls() {
        val back = textTop.slots.first { it.control == BACK }
        val title = textTop.slots.first { it.control == TITLE }
        assertTrue(textTop.canMove(back.id))
        assertTrue(textTop.canRemove(title.id))
        assertEquals(WIDE, textTop.resize(title.id, WIDE).slot(title.id)?.size)
        assertEquals(listOf(TITLE, BACK, LISTEN, BOOKMARK, MORE), textTop.moveTo(back.id, 1).controls())
        assertSame(textBottom, textBottom.add(BACK))
        assertSame(textBottom, textBottom.add(TITLE))
        assertFalse(BACK.fitsTapZone)
        assertFalse(TITLE.fitsTapZone)
    }

    @Test fun topBarCanBeEmptiedDownToMore() {
        val emptied = textTop.slots.fold(textTop) { layout, slot -> layout.remove(slot.id) }
        assertEquals(listOf(MORE), emptied.controls())
    }

    @Test fun theSameControlCanBePlacedTwice() {
        val doubled = textBottom.add(SEARCH).add(SEARCH)
        assertEquals(3, doubled.slots.count { it.control == SEARCH })
        assertEquals(doubled.slots.size, doubled.slots.map { it.id }.toSet().size)
    }

    @Test fun theLastCatalogCannotBeRemovedOrReplaced() {
        val catalog = textBottom.slots.single { it.control == CATALOG }
        assertFalse(textBottom.canRemove(catalog.id))
        assertSame(textBottom, textBottom.remove(catalog.id))
        assertSame(textBottom, textBottom.replace(catalog.id, SEARCH))

        val twoCatalogs = textBottom.add(CATALOG)
        assertTrue(twoCatalogs.canRemove(catalog.id))
        val oneLeft = twoCatalogs.remove(catalog.id)
        assertEquals(1, oneLeft.slots.count { it.control == CATALOG })
        assertFalse(oneLeft.canRemove(oneLeft.slots.single { it.control == CATALOG }.id))
    }

    @Test fun controlsThatDoNotFitAreRejected() {
        assertSame(textBottom, textBottom.add(MORE))
        assertSame(textBottom, textBottom.add(MENU))
        assertSame(textBottom, textBottom.add(NONE))
        assertSame(textBottom, textBottom.add(PAGE_MODE))
        val raster = ReaderBarLayout.default(ReaderBar.BOTTOM, ReaderKind.RASTER)
        assertSame(raster, raster.add(SEARCH))
    }

    @Test fun slidersBelongToTheBottomBarAndAreOnlyTallOrWide() {
        val slider = ReaderControl.FONT_SIZE_SLIDER
        assertSame(textTop, textTop.add(slider))
        assertFalse(slider.fitsTapZone)
        assertTrue(ReaderControl.BRIGHTNESS_SLIDER.fits(ReaderBar.BOTTOM, ReaderKind.RASTER))
        assertFalse(slider.fits(ReaderBar.BOTTOM, ReaderKind.RASTER))

        val added = textBottom.add(slider)
        val id = added.slots.last().id
        assertEquals(TALL, added.slot(id)?.size)
        assertSame(added, added.resize(id, LARGE))
        assertSame(added, added.resize(id, SMALL))
        assertSame(added, added.resize(id, FULL))
        assertEquals(WIDE, added.resize(id, WIDE).slot(id)?.size)
        assertEquals(WIDE, ReaderControlSize.nearest(5f, 1f, 6, slider.allowedSizes))
        assertEquals(TALL, ReaderControlSize.nearest(1f, 1.6f, 6, slider.allowedSizes))
        // Replacing a button by a slider gives the slider a size it can take.
        val search = textBottom.slots.first { it.control == SEARCH }
        assertEquals(WIDE, textBottom.replace(search.id, slider).slot(search.id)?.size)
        assertEquals(TALL, textBottom.resize(search.id, SMALL).replace(search.id, slider).slot(search.id)?.size)
    }

    @Test fun stepControlsAreForTapZonesOnly() {
        listOf(
            ReaderControl.BRIGHTNESS_UP, ReaderControl.BRIGHTNESS_DOWN,
            ReaderControl.FONT_SIZE_UP, ReaderControl.FONT_SIZE_DOWN
        ).forEach { step ->
            assertSame(textBottom, textBottom.add(step))
            assertSame(textTop, textTop.add(step))
            assertTrue(step.fitsTapZone)
        }
    }

    @Test fun replaceCanAlsoChangeTheSize() {
        val search = textBottom.slots.first { it.control == SEARCH }
        val replaced = textBottom.replace(search.id, LISTEN, LARGE)
        assertEquals(LISTEN, replaced.slot(search.id)?.control)
        assertEquals(LARGE, replaced.slot(search.id)?.size)
        assertEquals(LARGE, textBottom.replace(search.id, SEARCH, LARGE).slot(search.id)?.size)
        assertSame(textBottom, textBottom.replace(search.id, SEARCH))
    }

    @Test fun createRepairsInvalidInput() {
        val repaired = ReaderBarLayout.create(
            ReaderBar.TOP,
            ReaderKind.TEXT,
            listOf(
                ReaderControlSlot("a", MORE, SMALL),
                ReaderControlSlot("a", LISTEN, LARGE),
                ReaderControlSlot("", MENU, SMALL),
                ReaderControlSlot("", LISTEN, SMALL),
                ReaderControlSlot("b", MORE, WIDE)
            )
        )
        assertEquals(listOf(LISTEN, LISTEN, MORE), repaired.controls())
        assertEquals(3, repaired.slots.map { it.id }.toSet().size)

        val emptyBottom = ReaderBarLayout.create(ReaderBar.BOTTOM, ReaderKind.TEXT, emptyList())
        assertEquals(listOf(CATALOG), emptyBottom.controls())
    }

    @Test fun resizeChangesOnlyTheSlot() {
        val id = textBottom.slots.first().id
        val resized = textBottom.resize(id, LARGE)
        assertEquals(LARGE, resized.slot(id)?.size)
        assertEquals(textBottom.slots.drop(1), resized.slots.drop(1))
        assertSame(textBottom, textBottom.resize(id, WIDE))
        assertSame(textBottom, textBottom.resize("missing", LARGE))
        assertNull(textBottom.slot("missing"))
    }

    @Test fun nearestSizeSnapsAFreeDrag() {
        assertEquals(SMALL, ReaderControlSize.nearest(1.2f, 0.8f, 6))
        assertEquals(WIDE, ReaderControlSize.nearest(2.1f, 1.2f, 6))
        assertEquals(TALL, ReaderControlSize.nearest(0.9f, 2.3f, 6))
        assertEquals(LARGE, ReaderControlSize.nearest(2.2f, 2.4f, 6))
        assertEquals(LONG, ReaderControlSize.nearest(3.6f, 1f, 6))
        assertEquals(FULL, ReaderControlSize.nearest(5.4f, 1f, 6))
        assertEquals(FULL, ReaderControlSize.nearest(7.5f, 1f, 8))
        assertEquals(6, FULL.span(6))
        assertEquals(4, LONG.span(6))
    }

    @Test fun smallerSlotsFillTheGapsBesideLargerOnes() {
        // a: 2x2 at (0,0); b: 1x2 at (2,0); c, d and f fill the first row; e goes under them.
        val plan = placeReaderControls(
            listOf(slot("a", LARGE), slot("b", TALL), slot("c", SMALL), slot("d", SMALL), slot("f", SMALL), slot("e", WIDE)),
            columns = 6
        )
        assertEquals(
            listOf(
                Triple("a", 0, 0), Triple("b", 2, 0), Triple("c", 3, 0),
                Triple("d", 4, 0), Triple("f", 5, 0), Triple("e", 3, 1)
            ),
            plan.cells()
        )
        assertEquals(2, plan.rowCount)

        val gap = placeReaderControls(listOf(slot("a", SMALL), slot("b", FULL), slot("c", SMALL)), columns = 6)
        assertEquals(listOf(Triple("a", 0, 0), Triple("b", 0, 1), Triple("c", 1, 0)), gap.cells())
    }

    @Test fun slotsPastTheRowLimitOverflow() {
        val plan = textBottom.plan(maxRows = 2)
        assertEquals(2, plan.rowCount)
        assertEquals(listOf(CATALOG), plan.overflow.map { it.control })

        val tall = placeReaderControls(listOf(slot("a", FULL), slot("b", TALL), slot("c", SMALL)), columns = 6, maxRows = 2)
        assertEquals(listOf("a", "c"), tall.placements.map { it.slot.id })
        assertEquals(listOf("b"), tall.overflow.map { it.id })

        assertTrue(textBottom.plan(maxRows = 0).placements.isEmpty())
    }

    @Test fun freeCellsCoverGapsAndOneMoreRow() {
        // The default top bar fills its row, so only the next row is free.
        assertEquals((0 until 8).map { it to 1 }, textTop.plan().freeCells(maxRows = 4))
        assertTrue(textTop.plan().freeCells(maxRows = 1).isEmpty())

        val gap = placeReaderControls(listOf(slot("a", SMALL), slot("b", FULL)), columns = 6)
        assertEquals((1 until 6).map { it to 0 }, gap.freeCells(maxRows = 2))
        assertEquals(11, gap.freeCells(maxRows = 3).size)
    }

    @Test fun tapZonesKeepTheMenuInTheCenter() {
        val zones = ReaderTapZones()
        assertEquals(MENU, zones[READER_TAP_ZONE_CENTER])
        assertEquals(PREVIOUS_PAGE, zones[0])
        assertEquals(NONE, zones[1])
        assertEquals(NEXT_PAGE, zones[8])
        assertSame(zones, zones.with(READER_TAP_ZONE_CENTER, NEXT_PAGE))
        assertSame(zones, zones.with(0, MORE))
        assertSame(zones, zones.with(0, INFO))
        assertSame(zones, zones.with(0, ReaderControl.BRIGHTNESS_SLIDER))
        assertEquals(LISTEN, zones.with(1, LISTEN)[1])

        val repaired = ReaderTapZones.create(listOf(NEXT_PAGE, null, MORE, LISTEN, LISTEN))
        assertEquals(NEXT_PAGE, repaired[0])
        assertEquals(NONE, repaired[1])
        assertEquals(NEXT_PAGE, repaired[2])
        assertEquals(LISTEN, repaired[3])
        assertEquals(MENU, repaired[4])
        assertEquals(NEXT_PAGE, repaired[5])
    }

    @Test fun tapCellsFollowTheEdgeStrips() {
        assertEquals(0, resolveReaderTapCell(0.1f, 0.1f))
        assertEquals(1, resolveReaderTapCell(0.5f, 0.1f))
        assertEquals(2, resolveReaderTapCell(0.9f, 0.1f))
        assertEquals(4, resolveReaderTapCell(0.3f, 0.5f))
        assertEquals(4, resolveReaderTapCell(0.7f, 0.5f))
        assertEquals(3, resolveReaderTapCell(0.29f, 0.5f))
        assertEquals(8, resolveReaderTapCell(0.71f, 1f))
        assertEquals(6, resolveReaderTapCell(-1f, 2f))
    }

    @Test fun settingsReplaceTheMatchingLayout() {
        val settings = ReaderControlSettings()
        val changed = settings.withLayout(textBottom.add(SEARCH))
        assertEquals(textBottom.add(SEARCH), changed.layout(ReaderBar.BOTTOM, ReaderKind.TEXT))
        assertEquals(settings.textTop, changed.textTop)
        assertEquals(settings.rasterBottom, changed.rasterBottom)
        assertNull(changed.tapZones)
    }
}
