package com.huangder.lumibooks.ui.reader

import kotlin.math.roundToInt
import org.json.JSONObject

private const val CHAPTER_BASED_PROGRESS = "chapterBasedProgress"
private const val CHAPTER_BASED_PROGRESS_IS_START = "chapterBasedProgressIsStart"

/** Calculates persisted whole-book progress from the reader's zero-based position. */
internal fun calculateSavedReadingProgress(
    currentChapterIndex: Int,
    chapterCount: Int,
    currentPageIndex: Int,
    totalPages: Int,
    isContinuousScroll: Boolean,
    rightChapterIndex: Int? = null,
    rightPageIndex: Int? = null,
    rightChapterTotalPages: Int? = null,
    excludeLeadingCover: Boolean = false
): Float {
    if (chapterCount <= 0) return 0f

    val firstContentChapter = if (excludeLeadingCover && chapterCount > 1) 1 else 0
    val useRightPage = !isContinuousScroll &&
        rightChapterIndex != null && rightPageIndex != null && rightChapterTotalPages != null &&
        rightChapterIndex in 0 until chapterCount &&
        rightChapterTotalPages > 0 && rightPageIndex in 0 until rightChapterTotalPages &&
        (rightChapterIndex > currentChapterIndex ||
            (rightChapterIndex == currentChapterIndex && rightPageIndex > currentPageIndex))
    val chapterIndex = if (useRightPage) {
        requireNotNull(rightChapterIndex)
    } else {
        currentChapterIndex.coerceIn(0, chapterCount - 1)
    }
    val pageIndex = if (useRightPage) requireNotNull(rightPageIndex) else currentPageIndex
    val pageCount = if (useRightPage) requireNotNull(rightChapterTotalPages) else totalPages
    val chapterProgress = when {
        pageCount <= 0 -> 0f
        isContinuousScroll && firstContentChapter == 0 -> pageIndex.toFloat() / pageCount
        else -> (pageIndex.toFloat() + 1f) / pageCount
    }.coerceIn(0f, 1f)

    return ((chapterIndex - firstContentChapter + chapterProgress) / (chapterCount - firstContentChapter))
        .coerceIn(0f, 1f)
}

/** Keep the chapter-based coordinate even when a renderer cannot supply a text locator. */
internal fun locatorWithChapterBasedProgress(
    locatorJson: String?,
    progress: Float,
    isContinuousScroll: Boolean = false
): String =
    (locatorJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject())
        .put(CHAPTER_BASED_PROGRESS, progress.toDouble())
        .put(CHAPTER_BASED_PROGRESS_IS_START, isContinuousScroll)
        .toString()

internal fun rasterReadingProgress(pageIndex: Int, pageCount: Int): Float {
    if (pageCount <= 0) return 0f
    val safePageIndex = pageIndex.coerceIn(0, pageCount - 1)
    return if (safePageIndex == pageCount - 1) {
        1f
    } else {
        safePageIndex.toFloat() / pageCount.toFloat()
    }
}

internal fun restoredRasterPageIndex(readingProgress: Float, pageCount: Int): Int {
    if (pageCount <= 0 || !readingProgress.isFinite()) return 0
    return (readingProgress.coerceIn(0f, 1f) * pageCount)
        .roundToInt()
        .coerceIn(0, pageCount - 1)
}

/**
 * 事件没有携带文字锚点（locator）时，是否沿用上一次的锚点。
 *
 * WebView 的翻页提交偶尔不带锚点（例如 curl 提交时没有可用的预加载页），
 * 沿用旧锚点会把"上一页"的位置存进进度，重新进入就停在前面几页。
 * 只有同一页重复上报（位置没动）才保留旧锚点。
 */
internal fun retainedEpubLocator(
    previous: String?,
    incoming: String?,
    chapterChanged: Boolean,
    pageChanged: Boolean
): String? = incoming ?: previous.takeUnless { chapterChanged || pageChanged }

/** 书籍原排版在缺少文字锚点时，用整书进度反推出的章节与页内分数。 */
internal data class BookLayoutRestorePoint(
    val chapterIndex: Int,
    val chapterFraction: Float
)

internal data class EpubChapterTurnTarget(
    val chapterIndex: Int,
    val chapterFraction: Float
)

/**
 * 原排版章节边界翻章的落点。
 *
 * 向后翻进入下一章时落到章首；向前翻进入上一章时落到章尾，滚动模式下必须
 * 把 1.0 作为恢复分数，等文档完成分页后再定位，否则会在分页前被夹到第 0 页。
 */
internal fun epubChapterTurnTarget(
    currentChapterIndex: Int,
    chapterCount: Int,
    direction: Int
): EpubChapterTurnTarget? {
    if (direction == 0 || chapterCount <= 0) return null
    val chapterDelta = if (direction > 0) 1 else -1
    val targetChapter = currentChapterIndex + chapterDelta
    if (targetChapter !in 0 until chapterCount) return null
    return EpubChapterTurnTarget(
        chapterIndex = targetChapter,
        chapterFraction = if (chapterDelta < 0) 1f else 0f
    )
}

/**
 * 由整书进度反推书籍原排版的落点。
 *
 * 进度按"页尾"保存（`(pageIndex + 1) / totalPages`），所以小数部分为 0 时
 * 说明上一章的最后一页被存成了页尾；此时必须回到上一章的页尾，
 * 而不是落到下一章第一页。
 */
internal fun bookLayoutRestorePoint(
    readingProgress: Float,
    chapterCount: Int,
    locatorJson: String? = null
): BookLayoutRestorePoint {
    if (chapterCount <= 0) return BookLayoutRestorePoint(0, 0f)
    val locator = locatorJson?.let { runCatching { JSONObject(it) }.getOrNull() }
    val chapterBasedProgress = locator?.optDouble(CHAPTER_BASED_PROGRESS, Double.NaN)
        ?.takeIf { it in 0.0..1.0 }?.toFloat()
    val isStart = chapterBasedProgress != null && locator?.optBoolean(CHAPTER_BASED_PROGRESS_IS_START) == true
    val scaled = (chapterBasedProgress ?: readingProgress).coerceIn(0f, 1f) * chapterCount
    var chapterIndex = scaled.toInt().coerceIn(0, chapterCount - 1)
    var chapterFraction = (scaled - chapterIndex).coerceIn(0f, 1f)
    if (!isStart && chapterFraction <= 0f && scaled > 0f && chapterIndex > 0) {
        chapterIndex -= 1
        chapterFraction = 1f
    }
    return BookLayoutRestorePoint(chapterIndex, chapterFraction)
}
