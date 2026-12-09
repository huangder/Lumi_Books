package com.huangder.lumibooks.ui.bookshelf.spine

import java.util.concurrent.ConcurrentHashMap

/** Tracks the scroll position of each shelf during this process. */
internal object SpineShelfSession {
    private val scroll = ConcurrentHashMap<String, Pair<Int, Int>>()

    fun scrollOf(scene: String): Pair<Int, Int> = scroll[scene] ?: (0 to 0)

    fun saveScroll(scene: String, index: Int, offset: Int) {
        scroll[scene] = index to offset
    }
}
