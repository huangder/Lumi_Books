package com.huangder.lumibooks.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderProgressNavigationTest {
    @Test
    fun `zero still opens the cover and nonzero progress skips its chapter weight`() {
        assertEquals(GlobalProgressTarget(0, 0f), mapGlobalProgress(0f, 2, excludeLeadingCover = true))
        assertEquals(GlobalProgressTarget(1, 0.5f), mapGlobalProgress(50f, 2, excludeLeadingCover = true))
        assertEquals(GlobalProgressTarget(1, 1f), mapGlobalProgress(100f, 2, excludeLeadingCover = true))
        assertEquals(GlobalProgressTarget(0, 0.5f), mapGlobalProgress(50f, 1, excludeLeadingCover = true))
    }

    @Test
    fun `maps global progress at start boundary middle and end`() {
        assertEquals(GlobalProgressTarget(0, 0f), mapGlobalProgress(0f, 4))
        assertEquals(GlobalProgressTarget(1, 0f), mapGlobalProgress(25f, 4))
        assertEquals(GlobalProgressTarget(1, 0.5f), mapGlobalProgress(37.5f, 4))
        assertEquals(GlobalProgressTarget(3, 1f), mapGlobalProgress(100f, 4))
        assertNull(mapGlobalProgress(50f, 0))

        assertEquals(0, pageIndexForChapterFraction(0f, 10))
        assertEquals(5, pageIndexForChapterFraction(0.5f, 10))
        assertEquals(9, pageIndexForChapterFraction(0.999f, 10))
        assertEquals(9, pageIndexForChapterFraction(1f, 10))
        assertEquals(0, pageIndexForChapterFraction(Float.NaN, 10))

        assertEquals(0, pdfPageIndexForProgress(0f, 10))
        assertEquals(5, pdfPageIndexForProgress(50f, 10))
        assertEquals(9, pdfPageIndexForProgress(100f, 10))
        assertEquals(0, pdfPageIndexForProgress(Float.NaN, 10))
        assertEquals(0, pdfPageIndexForProgress(50f, 0))
    }

    @Test
    fun `chapter mode stays in one chapter at both drag endpoints`() {
        assertEquals(GlobalProgressTarget(2, 0f), mapCatalogProgress(0f, 4, 2, false))
        assertEquals(GlobalProgressTarget(2, 0.5f), mapCatalogProgress(50f, 4, 2, false))
        assertEquals(GlobalProgressTarget(2, 1f), mapCatalogProgress(100f, 4, 2, false))
        assertEquals(GlobalProgressTarget(0, 1f), mapCatalogProgress(100f, 4, 0, true))
        assertEquals(GlobalProgressTarget(3, 1f), mapCatalogProgress(100f, 4, null, false))
        assertNull(mapCatalogProgress(50f, 0, 0, false))
    }

    @Test
    fun `chapter percentage maps back to the displayed page including both endpoints`() {
        assertEquals(0f, catalogPageProgressPercent(0, 6))
        assertEquals(100f, catalogPageProgressPercent(5, 6))
        for (page in 0..5) {
            assertEquals(page, pdfPageIndexForProgress(catalogPageProgressPercent(page, 6), 6))
        }
    }

    @Test
    fun `raster chapter range uses adjacent directory or outline destinations`() {
        val chapterStarts = listOf(8, 3, 8, 13, 27)
        assertEquals(0..2, rasterCatalogChapterRange(0, 20, chapterStarts))
        assertEquals(3..7, rasterCatalogChapterRange(7, 20, chapterStarts))
        assertEquals(8..12, rasterCatalogChapterRange(8, 20, chapterStarts))
        assertEquals(13..19, rasterCatalogChapterRange(19, 20, chapterStarts))
        assertEquals(0..19, rasterCatalogChapterRange(9, 20, emptyList()))
    }

    @Test
    fun `drag previews locally and commits exactly once on release`() {
        val session = CatalogProgressDragSession()
        val commits = mutableListOf<Float>()

        session.begin(20f)
        assertEquals(25f, session.dragBy(5f))
        assertEquals(35f, session.dragBy(10f))
        assertEquals(emptyList<Float>(), commits)

        session.finish(commits::add)
        session.finish(commits::add)

        assertEquals(listOf(35f), commits)
        assertFalse(session.isActive)
    }

    @Test
    fun `cancel discards preview without committing`() {
        val session = CatalogProgressDragSession()
        val commits = mutableListOf<Float>()

        session.begin(40f)
        session.dragBy(15f)
        session.cancel()

        assertNull(session.finish(commits::add))
        assertEquals(emptyList<Float>(), commits)
    }

    @Test
    fun `new drag starts from latest external progress`() {
        val session = CatalogProgressDragSession()

        session.begin(10f)
        session.dragBy(20f)
        session.cancel()

        assertEquals(72f, session.begin(72f))
        assertEquals(73f, session.dragBy(1f))
    }

    @Test
    fun `scrub tracker only asks for a seek when the target page changes`() {
        val tracker = CatalogProgressScrubTracker()

        // 同一页内的高频回调不应该反复请求跳转。
        assertEquals(1, tracker.nextSeek(1f, 100))
        assertNull(tracker.nextSeek(1.4f, 100))
        assertNull(tracker.nextSeek(1.9f, 100))

        assertEquals(25, tracker.nextSeek(25f, 100))
        assertEquals(99, tracker.nextSeek(100f, 100))
        assertNull(tracker.nextSeek(100f, 100))
    }

    @Test
    fun `scrub tracker re-seeks the same page after a new drag starts`() {
        val tracker = CatalogProgressScrubTracker()

        assertEquals(5, tracker.nextSeek(50f, 10))
        assertNull(tracker.nextSeek(50f, 10))

        // 重新开始拖动时会先 reset，即使落点等于上次的页面也要重新对齐一次。
        tracker.reset()
        assertEquals(5, tracker.nextSeek(50f, 10))
    }

    @Test
    fun `scrub tracker ignores books without pages`() {
        val tracker = CatalogProgressScrubTracker()

        assertNull(tracker.nextSeek(50f, 0))
    }
}
