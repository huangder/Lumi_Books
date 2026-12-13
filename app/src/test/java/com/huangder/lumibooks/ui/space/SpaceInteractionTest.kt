package com.huangder.lumibooks.ui.space

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.space.wall.WallTextStyle
import com.huangder.lumibooks.ui.space.wall.parseWallStyle
import com.huangder.lumibooks.ui.space.wall.toJson
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SpaceInteractionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rightFromFirstWrapsAndLeftReturns() = exerciseStack(true)
    @Test fun reducedMotionRetainsDirections() = exerciseStack(false)

    private fun exerciseStack(motion: Boolean) {
        val changes = mutableListOf<Int>()
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                SpaceCardStack(6, rememberSpaceColors(), 24.dp, Modifier.size(180.dp).testTag("pile"),
                    onFrontChange = { changes += it }) { _, _ -> Box(Modifier) }
            }
        }
        val stack = compose.onNodeWithTag("pile")
        stack.performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(listOf(5), changes) }
        stack.performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(listOf(5, 0), changes) }
        stack.performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(listOf(5, 0), changes) }
    }

    @Test fun fontKeysSurviveEditingAndMissingFonts() {
        for (font in listOf("system", "serif", "kaiti", "fangsong", "custom:local", "unknown")) {
            val style = WallTextStyle(font = font, clip = true)
            assertEquals(font, parseWallStyle(style.toJson()).copy(size = 28f).font)
        }
        assertEquals("kaiti", parseWallStyle("").font)
    }
}
