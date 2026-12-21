package com.huangder.lumibooks.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.ui.navigation.HomeBottomBar
import com.huangder.lumibooks.ui.navigation.rememberHomeBarCollapseState
import com.huangder.lumibooks.ui.theme.LiquidGlassCapability
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassCapability
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h850dp-mdpi")
class TabMenuGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dragFromStatisticsIntoGlassMenu() = exercise("liquid_glass")
    @Test fun dragFromStatisticsIntoFlatMenu() = exercise("lumi")

    private fun exercise(theme: String) {
        val picked = mutableListOf<Int>()
        val switched = mutableListOf<Int>()
        lateinit var menu: TabMenuState
        compose.setContent {
            CompositionLocalProvider(
                LocalAppTheme provides theme,
                LocalLiquidGlassCapability provides LiquidGlassCapability(true, false)
            ) {
                menu = rememberTabMenuState()
                Box(Modifier.fillMaxSize().testTag("root"), contentAlignment = Alignment.BottomCenter) {
                    HomeBottomBar(
                        selectedTab = 0, onTabSelected = { switched += it }, onImportClick = {},
                        collapseState = rememberHomeBarCollapseState(), player = null, onOpenPlayer = {},
                        onTogglePlay = {}, onClosePlayer = {}, hazeState = null,
                        liquidGlassBackdrop = rememberLayerBackdrop(), statisticsMenu = menu,
                        statisticsShortcuts = List(3) { row -> LiquidGlassMenuItem("Row $row") { picked += row } }
                    )
                }
            }
        }
        val root = compose.onNodeWithTag("root")
        val origin = compose.onNodeWithTag("statistics_tab").fetchSemanticsNode().boundsInRoot.center
        fun hold() {
            root.performTouchInput { down(origin) }
            compose.mainClock.advanceTimeBy(1100)
            compose.runOnIdle { assertTrue("menu did not open", menu.isOpen) }
        }
        fun row(index: Int) = compose.onNodeWithText("Row $index").fetchSemanticsNode().boundsInRoot.center

        hold()
        val first = row(0)
        root.performTouchInput { moveTo(first) }
        compose.runOnIdle { assertEquals(0, menu.highlightedRow) }
        val middle = row(1)
        root.performTouchInput { moveTo(middle); up() }
        compose.runOnIdle { assertEquals(listOf(1), picked); assertFalse(menu.isOpen) }

        hold()
        root.performTouchInput { moveTo(first); moveTo(Offset(5f, 5f)); up() }
        compose.runOnIdle { assertFalse(menu.isOpen); assertEquals(listOf(1), picked) }

        hold()
        root.performTouchInput { moveTo(origin + Offset(1f, -2f)); up() }
        compose.runOnIdle { assertTrue(menu.isOpen); assertEquals(listOf(1), picked) }
        root.performTouchInput { click(first) }
        compose.runOnIdle {
            assertEquals(listOf(1, 0), picked)
            assertTrue(switched.isEmpty())
        }
        root.performTouchInput { click(origin) }
        compose.runOnIdle { assertEquals(listOf(2), switched) }
    }
}
