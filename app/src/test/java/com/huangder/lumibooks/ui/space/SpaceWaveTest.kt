package com.huangder.lumibooks.ui.space

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class SpaceWaveTest {
    @Test fun waveRevealsHomeBeforeReachingFarCorner() {
        val go = Offset(180f, 730f)
        assertEquals(0f, waveRadius(go,360f,800f,0f),.001f)
        val middle = waveRadius(go,360f,800f,.5f)
        assertTrue(middle > (go - Offset(180f,400f)).getDistance())
        assertTrue(middle < go.getDistance())
        assertTrue(waveRadius(go,360f,800f,1f) > go.getDistance() + 100f)
    }

    @Test fun incomingElementsKeepMovingAfterTheCrestThenReturnToRest() {
        val origin = Offset(180f, 701f)
        fun arrival(y: Float) = waveArrival(Offset(180f, y), origin, 360f, 800f)
        val header = arrival(60f)
        val card = arrival(550f)
        assertTrue(header > card)
        assertTrue(waveImpulse(SWEEP_MS - header) < 0f)
        assertTrue(waveImpulse(SWEEP_MS - card) > 0f)
        assertEquals(0f, waveImpulse(TRANSITION_MS - header), 0.0001f)
    }

    @Test fun everyVisibleCornerSettlesBeforeTheOverlayIsRemoved() {
        for ((w, h) in listOf(360f to 800f, 800f to 360f, 800f to 800f)) {
            for (x in listOf(0f, w)) for (y in listOf(0f, h)) {
                val arrival = waveArrival(Offset(x, y), Offset(w / 2, h * .9f), w, h)
                assertEquals(0f, waveImpulse(TRANSITION_MS - arrival), .0001f)
            }
        }
    }
}
