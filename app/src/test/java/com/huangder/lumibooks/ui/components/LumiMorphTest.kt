package com.huangder.lumibooks.ui.components

import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LumiMorphTest {
    @get:Rule val compose = createComposeRule()

    @Test fun keepsLabelsAndMatchesNumericPlaces() {
        assertArrayEquals(intArrayOf(-1,0,1), morphOrigins("复制","已复制"))
        assertArrayEquals(intArrayOf(-1,0,1,2,3,4), morphOrigins("12.5%","112.5%"))
        assertArrayEquals(intArrayOf(-1,-1,2,3,-1), morphOrigins("09:51","10:52"))
        assertArrayEquals(intArrayOf(-1,-1,-1,2,-1,-1,5), morphOrigins("99.99%","100.00%"))
    }

    @Test fun repeatedUpdatesAndReducedMotionExposeOnlyTheLatestValue() {
        var label by mutableStateOf("99.99%")
        var motion by mutableStateOf(true)
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) { LumiMorphText(label) }
        }
        compose.mainClock.autoAdvance = false
        for (next in listOf("100.00%", "9.50%", "复制", "已复制", "📖 1", "1.25x")) {
            compose.runOnIdle { label = next }
            repeat(3) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
            }
            compose.onNodeWithText(next).assertExists()
        }
        compose.runOnIdle { motion = false; label = "00:01" }
        repeat(3) { compose.mainClock.advanceTimeByFrame(); compose.waitForIdle() }
        compose.onNodeWithText("00:01").assertExists()
        compose.onNodeWithText("1.25x").assertDoesNotExist()
    }
}
