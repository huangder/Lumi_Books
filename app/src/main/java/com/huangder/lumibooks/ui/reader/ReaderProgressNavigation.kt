package com.huangder.lumibooks.ui.reader

internal data class GlobalProgressTarget(
    val chapterIndex: Int,
    val chapterFraction: Float
)

internal fun mapCatalogProgress(
    progressPercent: Float,
    chapterCount: Int,
    chapterIndex: Int?,
    excludeLeadingCover: Boolean
): GlobalProgressTarget? {
    if (chapterIndex == null) return mapGlobalProgress(progressPercent, chapterCount, excludeLeadingCover)
    if (chapterIndex !in 0 until chapterCount) return null
    return GlobalProgressTarget(chapterIndex, normalizedProgressPercent(progressPercent) / 100f)
}

private fun normalizedProgressPercent(percent: Float): Float =
    if (percent.isFinite()) percent.coerceIn(0f, 100f) else 0f

internal fun mapGlobalProgress(
    progressPercent: Float,
    chapterCount: Int,
    excludeLeadingCover: Boolean = false
): GlobalProgressTarget? {
    if (chapterCount <= 0) return null

    val normalizedProgress = normalizedProgressPercent(progressPercent)
    val firstContentChapter = if (excludeLeadingCover && chapterCount > 1) 1 else 0
    if (normalizedProgress == 0f) return GlobalProgressTarget(0, 0f)
    val rawPosition = normalizedProgress / 100f * (chapterCount - firstContentChapter)
    val contentIndex = rawPosition.toInt().coerceIn(0, chapterCount - firstContentChapter - 1)
    return GlobalProgressTarget(
        chapterIndex = firstContentChapter + contentIndex,
        chapterFraction = (rawPosition - contentIndex).coerceIn(0f, 1f)
    )
}

internal fun pageIndexForChapterFraction(
    chapterFraction: Float,
    pageCount: Int
): Int {
    if (pageCount <= 0) return 0
    val normalizedFraction = if (chapterFraction.isFinite()) {
        chapterFraction.coerceIn(0f, 1f)
    } else {
        0f
    }
    return (normalizedFraction * pageCount).toInt().coerceIn(0, pageCount - 1)
}

internal fun pdfPageIndexForProgress(
    progressPercent: Float,
    pageCount: Int
): Int {
    return pageIndexForChapterFraction(normalizedProgressPercent(progressPercent) / 100f, pageCount)
}

internal fun catalogPageProgressPercent(pageIndex: Int, pageCount: Int): Float = when {
    pageCount <= 0 -> 0f
    pageCount == 1 -> 100f
    else -> pageIndex.coerceIn(0, pageCount - 1).toFloat() / (pageCount - 1) * 100f
}

internal fun rasterCatalogChapterRange(
    currentPage: Int,
    pageCount: Int,
    chapterStarts: List<Int>
): IntRange {
    var first = 0
    var end = pageCount
    for (start in chapterStarts) {
        if (start in first..currentPage) first = start
        if (start > currentPage && start < end) end = start
    }
    return first until end
}

internal class CatalogProgressDragSession {
    var currentProgress: Float = 0f
        private set

    var isActive: Boolean = false
        private set

    fun begin(externalProgress: Float): Float {
        currentProgress = if (externalProgress.isFinite()) {
            externalProgress.coerceIn(0f, 100f)
        } else {
            0f
        }
        isActive = true
        return currentProgress
    }

    fun dragBy(deltaPercent: Float): Float {
        if (!isActive) return currentProgress
        currentProgress = (currentProgress + deltaPercent).coerceIn(0f, 100f)
        return currentProgress
    }

    fun finish(onCommit: (Float) -> Unit): Float? {
        if (!isActive) return null
        isActive = false
        return currentProgress.also(onCommit)
    }

    fun cancel() {
        isActive = false
    }
}

/**
 * 目录胶囊拖动时的实时定位去重。
 *
 * 一次拖动会产生大量进度回调，同一页可能在很多帧里被反复命中；只有目标页号真正变化时
 * 才值得发起一次跳转，否则跳转请求会堆积成卡顿。
 */
internal class CatalogProgressScrubTracker {
    private var lastRequestedPage: Int = -1

    /** 每次开始拖动重新定位，保证"落点与当前页相同"时也会跟随手指重新对齐。 */
    fun reset() {
        lastRequestedPage = -1
    }

    /** 返回本次需要跳转到的页号；目标页未变化时返回 null（不需要新的跳转）。 */
    fun nextSeek(progressPercent: Float, pageCount: Int): Int? {
        if (pageCount <= 0) return null
        val page = pdfPageIndexForProgress(progressPercent, pageCount)
        if (page == lastRequestedPage) return null
        lastRequestedPage = page
        return page
    }
}
