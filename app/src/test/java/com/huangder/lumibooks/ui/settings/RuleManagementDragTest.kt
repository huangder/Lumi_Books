package com.huangder.lumibooks.ui.settings

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.huangder.lumibooks.domain.model.moveRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RuleManagementDragTest {
    @get:Rule val compose = createComposeRule()

    @Test fun longPressDragCommitsOnceWithinTheSourceGroupAndTapStillEdits() {
        val original = listOf("First", "Second", "Third").map { ManagedRule(it, it, "") }
        val rules = mutableStateOf(original)
        val moves = mutableListOf<Pair<String, Int>>()
        val edits = mutableListOf<String>()
        compose.setContent {
            RuleManagementPage(
                title = "Directory rules",
                onBack = {},
                description = "Chapter detection",
                groups = listOf(
                    ManagedRuleGroup("Custom", rules.value),
                    ManagedRuleGroup("Compatible", listOf(ManagedRule("compat", "Compatible rule", "")))
                ),
                onImport = {},
                onExportAll = {},
                onExportSelected = {},
                onDelete = {},
                onEdit = { edits += it },
                onMove = { id, delta ->
                    moves += id to delta
                    rules.value = rules.value.moveRule(id, delta, ManagedRule::id)
                }
            )
        }

        val first = compose.onNodeWithText("First")
        val otherGroup = compose.onNodeWithText("Compatible rule")
        val distance = otherGroup.fetchSemanticsNode().boundsInRoot.center.y -
            first.fetchSemanticsNode().boundsInRoot.center.y
        first.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(650)
        compose.onRoot().performTouchInput { moveBy(Offset(0f, distance)) }
        compose.runOnIdle {
            assertTrue(moves.isEmpty())
            assertTrue(edits.isEmpty())
        }
        compose.onRoot().performTouchInput { up() }

        compose.runOnIdle {
            assertEquals(listOf("First" to 2), moves)
            assertEquals(listOf("Second", "Third", "First"), rules.value.map(ManagedRule::id))
            assertTrue(edits.isEmpty())
        }
        first.performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("First"), edits) }
    }
}
