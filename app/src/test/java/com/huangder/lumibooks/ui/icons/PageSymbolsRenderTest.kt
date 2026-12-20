package com.huangder.lumibooks.ui.icons

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.domain.model.AppUiIconStyle
import com.huangder.lumibooks.ui.components.SettingsIconTile
import com.huangder.lumibooks.ui.components.SettingsTileColors
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w520dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PageSymbolsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun settingsAndInsightsUseLumiInEveryStyle() {
        val tiles = with(AppIcons.Tile) { listOf(Folders, Tags, Reading, Display, Language,
            Privacy, Storage, Backup, Services, About, Sponsor, Feedback) }
        val metrics = with(AppIcons) { listOf(Timer, ChartBar, Books, Lightning, CheckCircle,
            Headphones, PencilSimple, Pulse, BookOpen, Archive, Cloud, Sun) }
        val colors = with(SettingsTileColors) { listOf(Blue, Green, Orange, Blue, Gray, Indigo,
            Green, Teal, Cyan, Gray, Pink, Red) }
        assertSame(LumiSymbols.translateBold, AppIcons.Tile.Language)
        val styles = listOf(AppUiIconStyle.FILLED_COLORFUL, AppUiIconStyle.OUTLINE_COLORFUL,
            AppUiIconStyle.FILLED_MONOCHROME, AppUiIconStyle.OUTLINE_MONOCHROME)
        for (style in styles) {
            for (pair in LumiPageSymbols.all) {
                for (input in listOf(pair.regular, pair.filled)) {
                    val output = AppIcons.styled(input, style)
                    assertSame(pair.resolve(style.usesFilledGlyph), output)
                    assertSame(output, controlIcon(output))
                }
            }
            for (icon in tiles + metrics) assertTrue(AppIcons.styled(icon, style).name.startsWith("Lumi."))
        }
        lateinit var view: View
        compose.setContent {
            view = LocalView.current
            EBookReaderTheme(darkTheme = false) {
                Column(Modifier.background(Color.White).padding(14.dp), Arrangement.spacedBy(16.dp)) {
                    for (style in styles) CompositionLocalProvider(LocalAppUiIconStyle provides style) {
                        Column {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                tiles.forEachIndexed { i, icon -> SettingsIconTile(icon, colors[i]) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                metrics.forEachIndexed { i, icon ->
                                    Box(Modifier.size(30.dp), Alignment.Center) {
                                        ControlIcon(AppIcons.styled(icon, style), null, Modifier.size(17.dp),
                                            if (style.isColorful) colors[i] else Color.Black)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.runOnIdle {
            val bitmap = Bitmap.createBitmap(996, 632, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val out = File("build/reports/lumi-symbols/settings-stats.png")
            out.parentFile.mkdirs()
            out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            for (style in styles.indices) for (row in 0..1) for (i in tiles.indices) {
                val x = 28 + i * 80
                val y = 28 + style * 152 + row * 60
                val base = bitmap.getPixel(x + 9, y + 9)
                assertTrue("Missing icon $style/$row/$i", (12..47).any { dx ->
                    (12..47).any { dy -> bitmap.getPixel(x + dx, y + dy) != base }
                })
            }
            bitmap.recycle()
        }
    }
}
