package com.huangder.lumibooks.tts

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExternalPcmQueueTest {
    private val settings = ExternalTtsSettings()

    @Test fun foregroundSharesTwoSlotsAndDuplicateKeysReuseOneRequest() = runTest {
        val started = mutableListOf<String>()
        val gates = List(4) { CompletableDeferred<Unit>() }
        val queue = ExternalPcmQueue(this, { it == "cached" }) { key, _, _ ->
            flow {
                started.add(key)
                gates[key.toInt()].await()
                emit(byteArrayOf(key.toByte(), 0))
            }
        }
        for (key in listOf("cached", "0", "1", "1", "2", "3")) queue.prepare(key, key, settings)
        val first = queue.claim("0")!!
        runCurrent()
        assertEquals(listOf("0", "1"), started)
        gates[1].complete(Unit)
        runCurrent()
        assertEquals(listOf("0", "1", "2"), started)
        gates[0].complete(Unit)
        assertEquals(0, first.chunks.single().first().toInt())
        assertEquals(1, queue.claim("1")!!.chunks.single().first().toInt())
        queue.retain(emptySet())
        runCurrent()
        assertNull(queue.claim("2"))
        assertNull(queue.claim("3"))
    }

    @Test fun renderedHeadAloneAdvancesAcrossAdjacentClipsAndResumeOffsets() {
        val first = ExternalPcmSentence("a", "a", "Hi.", settings, 400).apply {
            start = 0L
            end = 1200L
        }
        val second = ExternalPcmSentence("b", "b", "Bye.", settings).apply {
            start = first.end
            end = 3200L
        }
        assertFalse(first.finished(1199))
        assertEquals(0L, second.offset(1199))
        assertTrue(first.finished(1200))
        assertEquals(0L, second.offset(1200))
        assertEquals(1600L, first.offset(1250))
        assertEquals(50L, second.offset(1250))
        assertFalse(second.finished(3199))
        assertTrue(second.finished(3200))
    }
}
