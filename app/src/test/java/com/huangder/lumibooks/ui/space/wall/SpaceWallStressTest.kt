package com.huangder.lumibooks.ui.space.wall

import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity as Item
import com.huangder.lumibooks.ui.space.rememberSpaceColors
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SpaceWallStressTest {
    @get:Rule val compose = createComposeRule()

    @Test fun threeHundredItemsLandZoomAndDrag() {
        val items = List(300) { i ->
            Item("$i", if (i % 3 == 0) Item.TYPE_NOTE else Item.TYPE_TEXT,
                x = (i % 15) * 150f, y = (i / 15) * 150f, text = "Entry $i",
                rotation = (i % 11 - 5).toFloat(), z = i, createdAt = 1,
                styleJson = """{"w":100,"h":80,"id":$i}""")
        }
        val camera = WallCamera().apply { offset = Offset.Zero }
        val interaction = WallInteraction()
        val progress = mutableFloatStateOf(0f)
        var moved: String? = null
        val actions = WallActions({}, {}, {}, { id, _ -> moved = id }, { fail("unexpected deletion") })
        compose.setContent {
            WallCanvas(items, emptyMap(), rememberSpaceColors(), camera, interaction, { progress.floatValue },
                actions, Modifier.size(300.dp, 400.dp).testTag("wall"))
        }
        compose.onAllNodesWithText("Entry ", substring = true).fetchSemanticsNodes().size.let {
            assertTrue("Only nearby items should be composed, got $it", it in 1..50)
        }
        compose.onNodeWithText("Entry 299").assertDoesNotExist()
        repeat(12) { frame ->
            compose.runOnIdle { progress.floatValue = (frame + 1) / 12f }
        }
        compose.runOnIdle {
            items.forEachIndexed { i, item ->
                assertEquals(1f, entranceLocal(1f, i), 0f)
                assertEquals(item.id, hitTest(items, interaction, Offset(item.x, item.y))?.id)
            }
            interaction.editMode = true
        }
        val wall = compose.onNodeWithTag("wall")
        wall.performTouchInput { swipe(percentOffset(.5f, .375f), percentOffset(.86f, .375f), 300) }
        compose.runOnIdle {
            assertEquals("16", moved)
            assertTrue(interaction.transformOf(items[16]).x > 150f)
            interaction.editMode = false
        }
        wall.performTouchInput {
            pinch(percentOffset(.4f,.5f), percentOffset(.6f,.5f), percentOffset(.1f,.5f), percentOffset(.9f,.5f))
        }
        compose.runOnIdle {
            assertTrue(camera.scale > 1f)
            val last = items.last()
            camera.zoomAround(Offset.Zero, WALL_MIN_SCALE)
            camera.offset = Offset(120f, 120f) - Offset(last.x, last.y) * interaction.pixelsPerUnit()
            assertEquals(last.id, hitTest(items, interaction, interaction.toWall(Offset(120f,120f)))?.id)
        }
        compose.onAllNodesWithText("Entry 299").onFirst().assertExists()
    }
}
