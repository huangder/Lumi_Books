package com.huangder.lumibooks.ui.theme

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.components.lumiCardSurface
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w420dp-h920dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppCardOutlineTest {
    @get:Rule val compose = createComposeRule()

    @Test fun contentCardsDrawAnOutlineWithEitherThemeAndControlSurfacesKeepTheirEdge() {
        val outlines = mutableStateOf(false)
        val theme = mutableStateOf("lumi")
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            CompositionLocalProvider(LocalCardOutlinesEnabled provides outlines.value, LocalAppTheme provides theme.value) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(60.dp).testTag("card").lumiCardSurface(Color.White))
                    Box(Modifier.size(60.dp).testTag("control").lumiCardSurface(Color.White, role = AppSurfaceRole.Control))
                }
            }
        }
        val card = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        val control = compose.onNodeWithTag("control").fetchSemanticsNode().boundsInRoot
        fun verify(cardEdge: Color) = compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                assertEquals(cardEdge.toArgb(), bitmap.getPixel(card.center.x.toInt(), card.top.toInt()))
                assertEquals(Color.White.toArgb(), bitmap.getPixel(card.center.x.toInt(), card.center.y.toInt()))
                assertEquals(Color.White.toArgb(), bitmap.getPixel(control.center.x.toInt(), control.top.toInt()))
            } finally { bitmap.recycle() }
        }
        verify(Color.White)
        compose.runOnIdle { outlines.value = true }
        verify(Color.Black)
        compose.runOnIdle { theme.value = "liquid_glass" }
        verify(Color.Black)
    }
}
