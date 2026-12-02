package com.huangder.lumibooks.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Test
import org.json.JSONObject

class ReaderSavedProgressTest {
    @Test
    fun `a standalone cover contributes no progress before a chapter of text`() {
        assertEquals(0f, calculateBookProgressPercent(0, 2, 0, 1, excludeLeadingCover = true), 0f)
        assertEquals(5f, calculateBookProgressPercent(1, 2, 0, 20, excludeLeadingCover = true), 0.001f)
        assertEquals(100f, calculateBookProgressPercent(1, 2, 19, 20, excludeLeadingCover = true), 0f)

        assertEquals(0f, paged(0, 2, 0, 1, excludeLeadingCover = true), 0f)
        assertEquals(0.05f, paged(1, 2, 0, 20, excludeLeadingCover = true), 0.0001f)
        assertEquals(1f, paged(0, 1, 0, 1, excludeLeadingCover = true), 0f)
    }

    @Test
    fun `scrolling a one-page body has the same visible and saved progress`() {
        val displayed = calculateBookProgressPercent(
            1, 2, 0, 1, excludeLeadingCover = true, isContinuousScroll = true
        )
        val saved = calculateSavedReadingProgress(
            1, 2, 0, 1, isContinuousScroll = true, excludeLeadingCover = true
        )
        assertEquals(100f, displayed, 0f)
        assertEquals(1f, saved, 0f)
    }

    @Test
    fun `cover and body positions restore with either generation of progress`() {
        assertEquals(BookLayoutRestorePoint(0, 1f), bookLayoutRestorePoint(0.5f, 2))
        assertEquals(
            BookLayoutRestorePoint(0, 1f),
            bookLayoutRestorePoint(0f, 2, locatorWithChapterBasedProgress(null, 0.5f))
        )

        val bodyLocator = locatorWithChapterBasedProgress("""{"href":"body.xhtml","textPosition":123}""", 0.75f)
        assertEquals("body.xhtml", JSONObject(bodyLocator).getString("href"))
        assertEquals(123, JSONObject(bodyLocator).getInt("textPosition"))
        assertEquals(BookLayoutRestorePoint(1, 0.5f), bookLayoutRestorePoint(0.5f, 2, bodyLocator))
    }

    @Test
    fun `scrolling at the start of the body falls back to the body without a text anchor`() {
        val locator = locatorWithChapterBasedProgress(null, 0.5f, isContinuousScroll = true)
        assertEquals(BookLayoutRestorePoint(1, 0f), bookLayoutRestorePoint(1f, 2, locator))
    }

    @Test
    fun `paged progress includes the current page`() {
        assertEquals(0.125f, paged(chapter = 0, chapters = 2, page = 0, pages = 4), 0.0001f)
        assertEquals(0.375f, paged(chapter = 0, chapters = 2, page = 2, pages = 4), 0.0001f)
    }

    @Test
    fun `last page of last chapter is complete`() {
        assertEquals(1f, paged(chapter = 9, chapters = 10, page = 3, pages = 4), 0.0001f)
        assertEquals(1f, paged(chapter = 0, chapters = 1, page = 0, pages = 1), 0.0001f)
    }

    @Test
    fun `right page of a spread drives paged progress`() {
        assertEquals(
            0.375f,
            calculateSavedReadingProgress(
                currentChapterIndex = 0,
                chapterCount = 2,
                currentPageIndex = 1,
                totalPages = 4,
                isContinuousScroll = false,
                rightChapterIndex = 0,
                rightPageIndex = 2,
                rightChapterTotalPages = 4
            ),
            0.0001f
        )
    }

    @Test
    fun `final page on right completes the book`() {
        assertEquals(
            1f,
            calculateSavedReadingProgress(
                currentChapterIndex = 1,
                chapterCount = 2,
                currentPageIndex = 2,
                totalPages = 4,
                isContinuousScroll = false,
                rightChapterIndex = 1,
                rightPageIndex = 3,
                rightChapterTotalPages = 4
            ),
            0f
        )
    }

    @Test
    fun `right page in the next chapter advances whole book progress`() {
        assertEquals(
            0.625f,
            calculateSavedReadingProgress(
                currentChapterIndex = 0,
                chapterCount = 2,
                currentPageIndex = 2,
                totalPages = 3,
                isContinuousScroll = false,
                rightChapterIndex = 1,
                rightPageIndex = 0,
                rightChapterTotalPages = 4
            ),
            0.0001f
        )
    }

    @Test
    fun `continuous progress keeps its scaled chapter fraction`() {
        assertEquals(
            0.875f,
            calculateSavedReadingProgress(
                currentChapterIndex = 3,
                chapterCount = 4,
                currentPageIndex = 5_000,
                totalPages = 10_000,
                isContinuousScroll = true
            ),
            0.0001f
        )
    }

    @Test
    fun `raster progress restores every PDF and CBZ page`() {
        val pageCount = 137

        repeat(pageCount) { pageIndex ->
            assertEquals(
                pageIndex,
                restoredRasterPageIndex(
                    rasterReadingProgress(pageIndex, pageCount),
                    pageCount
                )
            )
        }
    }

    @Test
    fun `last raster page is complete`() {
        assertEquals(1f, rasterReadingProgress(pageIndex = 136, pageCount = 137), 0f)
    }

    @Test
    fun `book layout chapter turn lands previous chapter at its end`() {
        assertEquals(
            EpubChapterTurnTarget(chapterIndex = 2, chapterFraction = 1f),
            epubChapterTurnTarget(currentChapterIndex = 3, chapterCount = 5, direction = -1)
        )
        assertEquals(
            EpubChapterTurnTarget(chapterIndex = 4, chapterFraction = 0f),
            epubChapterTurnTarget(currentChapterIndex = 3, chapterCount = 5, direction = 1)
        )
        assertEquals(
            null,
            epubChapterTurnTarget(currentChapterIndex = 0, chapterCount = 5, direction = -1)
        )
        assertEquals(
            null,
            epubChapterTurnTarget(currentChapterIndex = 4, chapterCount = 5, direction = 1)
        )
    }

    @Test
    fun `invalid counts are safe`() {
        assertEquals(0f, paged(chapter = 0, chapters = 0, page = 0, pages = 1), 0f)
        assertEquals(0f, paged(chapter = 0, chapters = 1, page = 0, pages = 0), 0f)
    }

    private fun paged(chapter: Int, chapters: Int, page: Int, pages: Int, excludeLeadingCover: Boolean = false): Float =
        calculateSavedReadingProgress(
            currentChapterIndex = chapter,
            chapterCount = chapters,
            currentPageIndex = page,
            totalPages = pages,
            isContinuousScroll = false,
            excludeLeadingCover = excludeLeadingCover
        )
}
