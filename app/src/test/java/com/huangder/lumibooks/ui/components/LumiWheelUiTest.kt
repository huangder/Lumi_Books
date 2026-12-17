package com.huangder.lumibooks.ui.components

import android.app.Application
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.reader.HighlightSwatches
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LumiWheelUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun minuteWrapIsPreviewOnlyUntilConfirmation() {
        var saved = -1
        var confirm = ""
        compose.setContent {
            confirm = stringResource(R.string.confirm)
            LumiTimePicker("Time", 3 * 60 + 59, {}, { saved = it })
        }
        compose.onNodeWithText("00").performClick()
        compose.waitForIdle()
        assertEquals(-1, saved)
        compose.onNodeWithText(confirm).performClick()
        compose.runOnIdle { assertEquals(180, saved) }
    }

    @Test fun slideAcrossPaletteCommitsOnlyLastColor() {
        val picks = mutableListOf<Int>()
        compose.setContent { HighlightSwatches(null, Color.Black, { picks.add(it) }) }
        compose.onNodeWithTag("highlightSwatches").performTouchInput {
            swipe(centerLeft + androidx.compose.ui.geometry.Offset(3f, 0f),
                centerRight - androidx.compose.ui.geometry.Offset(3f, 0f), 300)
        }
        compose.runOnIdle { assertEquals(listOf(5), picks) }
    }
}
