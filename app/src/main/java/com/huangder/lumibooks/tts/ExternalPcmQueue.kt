package com.huangder.lumibooks.tts

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Accessed on the audio dispatcher. The foreground request shares the same two slots. */
internal class ExternalPcmQueue(
    private val scope: CoroutineScope,
    private val cached: (String) -> Boolean,
    private val source: (String, String, ExternalTtsSettings) -> Flow<PcmChunk>
) {
    private val permits = Semaphore(2)
    private val pending = linkedMapOf<String, InFlightTtsPcm>()

    fun prepare(key: String, text: String, settings: ExternalTtsSettings) {
        if (key in pending || cached(key)) return
        pending[key] = InFlightTtsPcm(scope, flow {
            permits.withPermit { emitAll(source(key, text, settings)) }
        })
    }

    fun claim(key: String): InFlightTtsPcm? = pending.remove(key)

    fun retain(keys: Set<String>) {
        for (key in pending.keys - keys) pending.remove(key)?.cancel()
    }
}

/** One sentence on the shared track. The next sentence can be written before adoption. */
internal class ExternalPcmSentence(
    val id: String,
    val key: String,
    val text: String,
    val settings: ExternalTtsSettings,
    val resume: Long = 0L
) {
    @Volatile var start: Long? = null
    @Volatile var end: Long? = null
    var failure: Throwable? = null
    var done = false
    var job: kotlinx.coroutines.Job? = null

    fun offset(head: Long): Long {
        val first = start ?: return resume
        return resume + (minOf(head, end ?: head) - first).coerceAtLeast(0L)
    }

    fun finished(head: Long): Boolean = end?.let { head >= it } == true
}
