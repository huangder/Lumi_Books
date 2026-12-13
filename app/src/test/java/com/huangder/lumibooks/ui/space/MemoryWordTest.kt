package com.huangder.lumibooks.ui.space

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.LiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.LiquidGlassMenuHostState
import com.huangder.lumibooks.ui.components.LocalLiquidGlassMenuHost
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MemoryWordTest {
    @get:Rule val compose = createComposeRule()

    @Test fun onlyExplicitDeleteRemovesThePressedWordAndUndoRestoresIt() {
        val app = RuntimeEnvironment.getApplication()
        val delete = app.getString(R.string.space_delete)
        val undoLabel = app.getString(R.string.space_undo)
        val deleted = app.getString(R.string.space_memory_word_deleted)
        lateinit var menu: LiquidGlassMenuHostState
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides false) {
                LiquidGlassMenuHost(Modifier.fillMaxSize()) {
                    menu = checkNotNull(LocalLiquidGlassMenuHost.current)
                    var words by remember { mutableStateOf(listOf("First", "Second")) }
                    var undo by remember { mutableStateOf<SpaceUndo?>(null) }
                    Column {
                        words.forEach { word ->
                            MemoryWordRow(word, "12/13", Color.Black, Color.Gray, delete, 132.dp) {
                                val before = words
                                words = words - word
                                undo = SpaceUndo(deleted, 1) { words = before }
                            }
                        }
                    }
                    SpaceUndoBar(undo, rememberSpaceColors(), {
                        undo?.undo?.invoke()
                        undo = null
                    }, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        val first = compose.onNodeWithText("First")
        val second = compose.onNodeWithText("Second")
        first.assertHeightIsAtLeast(44.dp).performTouchInput { click() }
        compose.runOnIdle { assertNull(menu.activeMenu) }
        first.performSemanticsAction(SemanticsActions.OnLongClick)
        compose.onNodeWithText(delete).assertIsDisplayed()
        compose.runOnIdle { menu.dismiss() }
        first.assertIsDisplayed()
        second.performTouchInput { longClick() }
        second.assertIsDisplayed()
        compose.onNodeWithText(delete).performClick()
        second.assertDoesNotExist()
        first.assertIsDisplayed()
        compose.onNodeWithText(deleted).assertIsDisplayed()
        compose.onNodeWithText(undoLabel).assertHeightIsAtLeast(44.dp).performClick()
        first.assertIsDisplayed()
        second.assertIsDisplayed()
        compose.onNodeWithText(deleted).assertDoesNotExist()
    }
}
