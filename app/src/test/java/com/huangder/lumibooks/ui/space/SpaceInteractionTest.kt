package com.huangder.lumibooks.ui.space

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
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

    @Test fun continueReadingFollowsTheFourthBookToTheFrontAfterReading() {
        val recent = mutableStateOf((1..6).map { i ->
            Book("$i", "Book $i", "", "", null, BookFormat.EPUB,
                lastReadTime = 10L - i, readingProgress = .1f, createdAt = 1L)
        })
        val opened = mutableListOf<String>()
        compose.setContent {
            Box(Modifier.size(360.dp)) {
                SpaceTodayRow(rememberSpaceColors(), recent.value, 0L, 30, 0,
                    onOpenBook = { book, _ -> opened += book.id }, onImportClick = {}, onGoalClick = {})
            }
        }
        for (i in 1..3) compose.onNodeWithText("Book $i").performTouchInput { swipeLeft() }
        compose.runOnIdle {
            recent.value = recent.value.map { if (it.id == "1") it.copy(readingProgress = .2f) else it }
        }
        compose.onNodeWithText("Book 4").performClick()
        compose.runOnIdle {
            assertEquals(listOf("4"), opened)
            recent.value = recent.value.map { if (it.id == "4") it.copy(lastReadTime = 11L) else it }
                .sortedByDescending { it.lastReadTime }
        }
        compose.onNodeWithText("Book 4").performClick()
        compose.runOnIdle { assertEquals(listOf("4", "4"), opened) }
        compose.onNodeWithText("Book 4").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Book 1").assertIsDisplayed()
    }

    @Test fun onlyCommittedSwipesTickAndSwitchTakesEffectWithoutRecreatingStack() {
        val enabled = mutableStateOf(true)
        val ticks = mutableListOf<HapticFeedbackType>()
        val recorder = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks += hapticFeedbackType
            }
        }
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides recorder) {
                SpaceHaptics(enabled.value) {
                    SpaceCardStack(3, rememberSpaceColors(), 24.dp, Modifier.size(180.dp).testTag("cards")) {
                        _, _ -> Box(Modifier)
                    }
                }
            }
        }
        val cards = compose.onNodeWithTag("cards")
        cards.performTouchInput { swipe(center, center - Offset(width * .2f, 0f), 500) }
        cards.performTouchInput { swipeUp() }
        compose.runOnIdle { assertEquals(0, ticks.size) }
        cards.performTouchInput { swipeLeft() }
        compose.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.SegmentTick), ticks)
            enabled.value = false
        }
        cards.performTouchInput { swipeRight() }
        compose.runOnIdle {
            assertEquals(1, ticks.size)
            enabled.value = true
        }
        cards.performTouchInput { swipeRight() }
        compose.runOnIdle { assertEquals(2, ticks.size) }
    }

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
