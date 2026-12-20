package com.huangder.lumibooks.ui.bookshelf

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.domain.model.BookshelfLayout
import com.huangder.lumibooks.ui.components.CollapsingPageState
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.MotionPreference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w360dp-h740dp-mdpi")
class BookshelfHeaderLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val state = CollapsingPageState()

    private fun shelf(theme: String = "lumi") = compose.setContent {
        EBookReaderTheme(appTheme = theme, motionPreference = MotionPreference.REDUCED) {
            var editing by remember { mutableStateOf(false) }
            Column {
                BookshelfCapsuleHeader(
                    allSelected = false, filterTabs = emptyList(), selectedFilter = BookshelfFilter.All,
                    isEditing = editing, selectedCount = 0, libraryBookCount = 100, libraryFinishedBookCount = 5,
                    onFilterSelected = {}, onEditToggle = { editing = !editing }, onDeleteSelected = {},
                    onTagSelected = {}, onMoveSelected = {}, onHideSelected = {}, onRepairMetadata = {},
                    onExportSelected = {}, folderPath = emptyList(), onNavigateToFolder = {},
                    onCreateFolder = {}, onBrowseFilters = {}, onSearchClick = {}, onSyncClick = {},
                    onRefreshClick = {}, onSelectAll = {}, layoutMode = BookshelfLayout.Grid,
                    isWebdavSyncing = false, onLayoutModeChange = {}, onSearchBoundsChanged = {},
                    collapseState = state
                )
                Spacer(Modifier.height(40.dp).testTag("books"))
            }
        }
    }

    @Test fun materialToolbarRetainsBothActionsWhenCollapsed() {
        shelf("material3")
        val edit = compose.onNodeWithContentDescription("Edit")
        val more = compose.onNodeWithContentDescription("More options")
        edit.assertIsDisplayed().assertHasClickAction()
        more.assertIsDisplayed().assertHasClickAction()
        compose.runOnIdle { state.collapse() }
        assertTrue(edit.getUnclippedBoundsInRoot().right < more.getUnclippedBoundsInRoot().left)
        edit.performClick()
        compose.onNodeWithText("Done").assertIsDisplayed()
    }

    @Test fun actionsMoveBelowTheFilterAndEditKeepsTheSameContentInset() {
        shelf()
        val edit = compose.onNodeWithContentDescription("Edit")
        val more = compose.onNodeWithContentDescription("More options")
        val filter = compose.onNodeWithText("All")
        val top = edit.getUnclippedBoundsInRoot()
        assertTrue(top.bottom < filter.getUnclippedBoundsInRoot().top)
        compose.runOnIdle { state.collapse() }
        val docked = edit.assertIsDisplayed().getUnclippedBoundsInRoot()
        val menu = more.assertIsDisplayed().assertHasClickAction().getUnclippedBoundsInRoot()
        assertTrue(docked.top > filter.getUnclippedBoundsInRoot().bottom)
        assertEquals(menu.top, docked.top)
        assertTrue(docked.right < menu.left)
        val books = compose.onNodeWithTag("books")
        val inset = books.getUnclippedBoundsInRoot().top
        assertTrue(menu.bottom < inset)
        edit.performTouchInput { click() }
        compose.onNodeWithText("Done").assertIsDisplayed()
        edit.assertDoesNotExist()
        assertEquals(inset, books.getUnclippedBoundsInRoot().top)
        compose.onNodeWithText("Done").performClick()
        assertEquals(docked, edit.getUnclippedBoundsInRoot())
        compose.runOnIdle { state.consumeDelta(state.titleHeightPx) }
        assertEquals(top, edit.getUnclippedBoundsInRoot())
    }

    @Test fun releasingAShortDragSettlesOnEitherSideOfTheFilter() = runBlocking {
        state.updateTitleHeight(80f)
        state.consumeDelta(-24f)
        state.settleBookshelfHeader(motionEnabled = false)
        assertEquals(0f, state.progress, 0.001f)
        state.consumeDelta(-48f)
        state.settleBookshelfHeader(motionEnabled = false)
        assertEquals(1f, state.progress, 0.001f)
    }
}
