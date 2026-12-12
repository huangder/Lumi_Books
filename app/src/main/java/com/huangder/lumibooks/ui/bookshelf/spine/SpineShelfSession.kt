package com.huangder.lumibooks.ui.bookshelf.spine

import java.util.concurrent.ConcurrentHashMap

/** Tracks the first visible entrance and scroll position of each shelf during this process. */
internal object SpineShelfSession {
    private val dropped = ConcurrentHashMap.newKeySet<String>()
    private val scroll = ConcurrentHashMap<String, Pair<Int, Int>>()

    fun dropPlayed(scene: String): Boolean = scene in dropped

    /** Claim only after the shelf is interactive and its viewport contains books. */
    fun claimDrop(scene: String): Boolean = dropped.add(scene)

    fun scrollOf(scene: String): Pair<Int, Int> = scroll[scene] ?: (0 to 0)

    fun saveScroll(scene: String, index: Int, offset: Int) {
        scroll[scene] = index to offset
    }
}
