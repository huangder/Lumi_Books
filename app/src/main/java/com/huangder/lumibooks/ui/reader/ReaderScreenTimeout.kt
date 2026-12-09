package com.huangder.lumibooks.ui.reader

internal class ReaderScreenTimeout(
    private val readTimeoutMs: () -> Int?,
    private val writeTimeoutMs: (Int) -> Boolean
) {
    private data class Override(val originalTimeoutMs: Int, val appliedTimeoutMs: Int)

    private var activeOverride: Override? = null

    fun applyOverride(timeoutMs: Int) {
        val currentTimeoutMs = readTimeoutMs() ?: return
        // A different value means the system setting changed outside the reader.
        val previousOverride = activeOverride?.takeIf { it.appliedTimeoutMs == currentTimeoutMs }
        activeOverride = previousOverride
        if (currentTimeoutMs == timeoutMs || !writeTimeoutMs(timeoutMs)) return

        val originalTimeoutMs = previousOverride?.originalTimeoutMs ?: currentTimeoutMs
        activeOverride = if (timeoutMs == originalTimeoutMs) {
            null
        } else {
            Override(originalTimeoutMs, timeoutMs)
        }
    }

    fun restore() {
        val override = activeOverride ?: return
        val currentTimeoutMs = readTimeoutMs() ?: return
        if (currentTimeoutMs == override.appliedTimeoutMs && !writeTimeoutMs(override.originalTimeoutMs)) return

        activeOverride = null
    }
}
