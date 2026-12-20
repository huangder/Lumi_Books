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
import androidx.compose.ui.unit.IntSize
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

    @Test fun trayKeepsItsStickerUntilTheMatchingWallBitmapIsReady() {
        val interaction = WallInteraction()
        var handedOff = false
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                interaction.land("sticker-new", fromLift = true, motion = true, bend = .36f) { handedOff = true }
            }
        }
        compose.mainClock.advanceTimeBy(60)
        compose.runOnIdle { interaction.stickerReady("old") }
        compose.mainClock.advanceTimeBy(200)
        compose.runOnIdle {
            assertFalse(handedOff)
            assertEquals(0f, interaction.pop.value, 0f)
            assertEquals(.36f, interaction.initialBend, 0f)
            interaction.stickerReady("sticker-new")
        }
        compose.mainClock.advanceTimeBy(180)
        compose.runOnIdle {
            assertTrue(handedOff)
            assertTrue("landing progress = ${interaction.pop.value}", interaction.pop.value > 0f && interaction.pop.value < 1f)
        }
        compose.mainClock.advanceTimeBy(900)
        compose.runOnIdle {
            assertNull(interaction.poppedId)
            assertEquals(1f, interaction.pop.value, 0f)
        }
    }

    @Test fun smallPansShareCullingBoundsAndLargeOffsetsNeverClipVisibleItems() {
        val size = IntSize(1080, 2400)
        val start = wallWindow(Offset(110f, 110f), size, 3f)
        repeat(90) {
            assertEquals(start, wallWindow(Offset(110f + it, 110f + it), size, 3f))
        }
        for (ppu in listOf(.25f, 1f, 2.75f, 12f)) {
            for (x in -10000..10000 step 67) {
                val origin = Offset(x.toFloat(), -x / 2f)
                val bounds = wallWindow(origin, size, ppu)
                assertTrue(bounds.left <= -origin.x / ppu && bounds.top <= -origin.y / ppu)
                assertTrue(bounds.right >= (size.width - origin.x) / ppu)
                assertTrue(bounds.bottom >= (size.height - origin.y) / ppu)
            }
        }
    }

    @Test fun pinchOverAnotherItemHonorsSelectionInEditMode() {
        val items = listOf(60f, 150f).mapIndexed { i, x ->
            Item("$i", Item.TYPE_TEXT, x = x, y = 150f, text = "Entry $i",
                rotation = 0f, z = i, createdAt = 1, styleJson = """{"w":80,"h":80}""")
        }
        val camera = WallCamera().apply { offset = Offset.Zero }
        val interaction = WallInteraction().apply { editMode = true }
        val commits = mutableListOf<String>()
        val actions = WallActions({}, {}, {}, { id, _ -> commits += id }, { fail("unexpected deletion") })
        compose.setContent {
            WallCanvas(items, emptyMap(), rememberSpaceColors(), camera, interaction, { 1f },
                actions, Modifier.size(300.dp, 300.dp).testTag("wall"))
        }
        fun pinchOverSecond() = compose.onNodeWithTag("wall").performTouchInput {
            pinch(percentOffset(.45f, .5f), percentOffset(.55f, .5f), percentOffset(.30f, .5f), percentOffset(.70f, .5f))
        }
        pinchOverSecond()
        compose.runOnIdle {
            assertTrue(camera.scale > 1f)
            assertTrue(commits.isEmpty())
            camera.offset = Offset.Zero
            camera.scale = 1f
            interaction.selectedId = "0"
        }
        pinchOverSecond()
        compose.runOnIdle {
            assertEquals(1f, camera.scale, 0f)
            assertEquals(listOf("0"), commits)
            assertTrue(interaction.transformOf(items[0]).scale > 1f)
            assertEquals(1f, interaction.transformOf(items[1]).scale, 0f)
        }
    }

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
        compose.onAllNodesWithContentDescription("Entry ", substring = true).fetchSemanticsNodes().size.let {
            assertTrue("Only nearby items should be composed, got $it", it in 1..50)
        }
        compose.onNodeWithContentDescription("Entry 299", substring = true).assertDoesNotExist()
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
        compose.onAllNodesWithContentDescription("Entry 299", substring = true).onFirst().assertExists()
    }
}
