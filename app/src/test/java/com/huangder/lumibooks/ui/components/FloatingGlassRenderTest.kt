package com.huangder.lumibooks.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.icons.LumiSymbols
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingGlassRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun toolbarAndNavigationInkSurviveBothWashes() {
        lateinit var view: View
        val icons = with(LumiSymbols) { listOf(edit, more, search, down, list, add, home, library, stats) }
        compose.setContent {
            view = LocalView.current
            Column {
                for (dark in listOf(false, true)) {
                    val base = if (dark) Color(0xFF1C1C1E) else Color(0xFFF4EACF)
                    val ink = if (dark) Color.White else Color.Black
                    Row(Modifier.background(base).padding(vertical = 6.dp)) {
                        icons.forEachIndexed { i, icon ->
                            val profile = if (i < 5) FloatingGlass.Action else FloatingGlass.Navigation
                            Box(Modifier.size(44.dp).padding(2.dp)
                                .liquidGlassControlEdge(CircleShape, base, dark, soft = true)
                                .background(profile.wash(0.55f, dark), CircleShape), Alignment.Center) {
                                ControlIcon(icon, null, Modifier.size(if (i < 5) 20.dp else 24.dp), ink)
                            }
                        }
                    }
                }
            }
        }
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(792, 224, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val out = File("build/reports/floating-glass/icons.png")
            out.parentFile.mkdirs()
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            for (row in 0..1) for (i in icons.indices) {
                var ink = 0
                for (x in 0..87) for (y in 0..87) {
                    val value = android.graphics.Color.red(bitmap.getPixel(i * 88 + x, row * 112 + 12 + y))
                    if (if (row == 0) value < 90 else value > 180) ink++
                }
                assertTrue(icons[i].name, ink in 80..2000)
            }
            bitmap.recycle()
        }
    }
}
