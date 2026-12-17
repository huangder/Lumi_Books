package com.huangder.lumibooks.ui.space

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.width
import com.huangder.lumibooks.ui.space.wall.WallCamera
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpaceTopBarTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: android.view.View

    private fun show(handbook: Boolean, width: Int, scale: Float, onShare: () -> Unit = {}, onEdit: () -> Unit = {}) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
                view = LocalView.current
                Box(Modifier.width(width.dp).background(Color.Magenta)) {
                    SpaceTopBar(rememberSpaceColors(), remember { WallCamera() }, handbook, List(7) { false }, 0,
                        onBack = {}, onOpenGoal = {}, onFitAll = {}, onReset = {}, onHaptic = {},
                        glass = null, editMode = false, onEditToggle = onEdit, onExport = onShare,
                        screenCenter = Offset.Zero, modifier = Modifier)
                }
            }
        }
    }

    @Test fun homeLeavesTheWallVisibleAndRespectsSmallFonts() {
        show(handbook = false, width = 380, scale = .8f)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("LUMI").performSemanticsAction(
            androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult
        ) { it(layouts) }
        assertEquals(22.sp, layouts.single().layoutInput.style.fontSize)
        compose.runOnIdle {
            val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            assertEquals(Color.Magenta.toArgb(), image.getPixel(1, 1))
        }
    }

    @Test fun narrowJournalKeepsBothOriginalSizeButtonsAndTheirActions() {
        val clicks = mutableListOf<String>()
        show(true, 320, 1f, { clicks += "share" }, { clicks += "edit" })
        val share = compose.onNodeWithText("分享")
        val edit = compose.onNodeWithText("编辑")
        share.assertIsDisplayed().assertWidthIsAtLeast(65.dp).assertHeightIsEqualTo(44.dp).performClick()
        edit.assertIsDisplayed().assertWidthIsAtLeast(65.dp).assertHeightIsEqualTo(44.dp).performClick()
        assertEquals(share.getUnclippedBoundsInRoot().width, edit.getUnclippedBoundsInRoot().width)
        assertEquals(listOf("share", "edit"), clicks)
    }
}
