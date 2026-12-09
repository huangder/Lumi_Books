package com.huangder.lumibooks.ui.reader

internal data class EpubQueuedTurn(
    val source: EpubPageTarget,
    val target: EpubPageTarget,
    val generation: Long,
    val direction: Int
) {
    fun accepts(current: EpubPageTarget, currentGeneration: Long, candidate: EpubPageTarget?): Boolean =
        current == source && currentGeneration == generation && candidate != null &&
            candidate.chapterIndex == target.chapterIndex &&
            (target.pageIndex == Int.MAX_VALUE || candidate.pageIndex == target.pageIndex)
}

/**
 * 目标页准备超过这个时长后，排队的后续同向翻页不再补播：
 * 只翻出第一次输入对应的那一页，避免卡顿结束后一口气连翻好几页。
 */
internal const val EPUB_STALE_TURN_BACKLOG_MS = 600L

/** [waitStartedAtMs] 为 0 表示没有在等目标页。 */
internal fun isEpubTurnBacklogStale(waitStartedAtMs: Long, nowMs: Long): Boolean =
    waitStartedAtMs > 0L && nowMs - waitStartedAtMs >= EPUB_STALE_TURN_BACKLOG_MS
