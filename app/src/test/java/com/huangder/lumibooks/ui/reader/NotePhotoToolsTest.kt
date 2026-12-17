package com.huangder.lumibooks.ui.reader

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w320dp-h640dp-xhdpi")
class NotePhotoToolsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun glassSheetHugsInputAndAnimatesStyles() {
        compose.setContent {
            EBookReaderTheme(appTheme = "liquid_glass") {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.huangder.lumibooks.ui.theme.LocalAppTheme provides "liquid_glass",
                    com.huangder.lumibooks.ui.theme.LocalMotionEnabled provides true
                ) {
                    NoteInputSheet(visible = true, initialText = "abc", onTextChange = {},
                        onConfirm = {}, onDismiss = {}, saveDraft = {})
                }
            }
        }
        val field = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        val button = compose.onNodeWithText("圆角框")
        val closed = button.getUnclippedBoundsInRoot()
        val gap = (closed.top - field.bottom).value
        assertTrue("Unexpected input gap $gap", gap in 0f..36f)
        compose.mainClock.autoAdvance = false
        button.performClick()
        compose.mainClock.advanceTimeBy(64)
        val midway = compose.onNodeWithText("照片").getUnclippedBoundsInRoot().top
        compose.mainClock.advanceTimeBy(1200)
        val open = compose.onNodeWithText("照片").getUnclippedBoundsInRoot().top
        assertTrue("Expected intermediate animation frame $open $midway ${closed.top}",
            open < midway && midway < closed.top)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("划线").assertIsDisplayed()
    }

    @Test fun compactDarkEditorExposesStylesPaletteAndTags() {
        val draft = NoteDraft(RuntimeEnvironment.getApplication(), null)
        var tags = false
        compose.setContent {
            EBookReaderTheme(darkTheme = true) {
                Column { NoteTools(draft) { tags = true } }
            }
        }
        compose.onNodeWithText("照片").assertIsDisplayed()
        compose.onNodeWithText("圆角框").performClick()
        compose.onNodeWithText("划线").performClick()
        compose.onNodeWithContentDescription("颜色 6").performClick()
        compose.runOnIdle {
            assertEquals("underline", draft.type)
            assertEquals(5, readerHighlightSlotForColor(draft.color))
        }
        compose.onNodeWithText("标签").performClick()
        compose.runOnIdle {
            assertTrue(tags)
            assertFalse(draft.expanded)
        }
    }
}
