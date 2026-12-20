package com.huangder.lumibooks.ui.components

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BottomBarLabelsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun hidingLabelsKeepsTheAccessibleTabAndTapTarget() {
        val visible = mutableStateOf(true)
        var title = ""
        compose.setContent {
            title = stringResource(tabs[1].titleRes)
            EBookReaderTheme(darkTheme = false, showBottomBarLabels = visible.value) {
                FloatingTabBar(selectedIndex = 1, onTabSelected = {})
            }
        }
        compose.onAllNodesWithText(title, useUnmergedTree = true).onFirst().assertExists()
        compose.runOnIdle { visible.value = false }
        compose.onAllNodesWithText(title, useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag("bookshelf_tab").assertHasClickAction()
        compose.onAllNodesWithContentDescription(title, useUnmergedTree = true).onFirst().assertExists()
    }
}
