package com.huangder.lumibooks.ui.space

import android.app.Application
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity as Item
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w400dp-h800dp-mdpi")
class SpaceYearReviewTest {
    @get:Rule val compose = createComposeRule()
    private val zone = ZoneId.of("Asia/Shanghai")
    private val row = Item("a", Item.TYPE_NOTE, x = 12f, y = 18f, rotation = 6f, z = 1,
        createdAt = Instant.parse("2025-12-31T16:00:00Z").toEpochMilli(), text = "Test")

    @Test fun localYearsOnlyIncludeSurvivingItemsAndPreserveCurrentPositions() {
        val rows = listOf(row.copy(id = "b"), row.copy(id = "old", createdAt = row.createdAt - 1),
            row.copy(id = "gone", deleted = true), row.copy(id = "missing", type = Item.TYPE_BOOK),
            row.copy(id = "book", type = Item.TYPE_BOOK, refId = "available", createdAt = row.createdAt + 1), row)
        val years = reviewYears(rows, setOf("available"), zone)
        assertEquals(listOf(2025, 2026), years.keys.toList())
        assertEquals(listOf("old"), years.getValue(2025).map { it.id })
        assertEquals(listOf("a", "b", "book"), years.getValue(2026).map { it.id })
        assertSame(row, years.getValue(2026).first())
    }

    @Test fun pauseScrubAndResume() {
        val rows = List(4) { row.copy(id = "$it", x = it * 125f) }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalMotionEnabled provides true) {
                Column { YearPlayback(rows, emptyMap(), rememberSpaceColors(), zone) }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithContentDescription("暂停").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.mainClock.advanceTimeBy(1400)
        compose.onNodeWithText("1 / 4").assertExists()
        compose.onNodeWithContentDescription("回顾进度").performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        compose.mainClock.advanceTimeBy(100)
        compose.onNodeWithText("3 / 4").assertExists()
        compose.onNodeWithContentDescription("播放").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.mainClock.advanceTimeBy(1100)
        compose.onNodeWithText("4 / 4").assertExists()
        compose.onNodeWithContentDescription("重新播放").assertExists()
    }

    @Test fun onlyWideLandscapeSplitsAndLargeTypeStacksCards() {
        assertEquals(0.dp, spaceSidePanelWidth(840.dp, 599.dp))
        assertEquals(0.dp, spaceSidePanelWidth(900.dp, 1100.dp))
        assertEquals(360.dp, spaceSidePanelWidth(840.dp, 600.dp))
        assertEquals(480.dp, spaceSidePanelWidth(1600.dp, 900.dp))
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.5f)) {
                SpacePanelPair({ Box(it.height(50.dp).testTag("first")) }, { Box(it.height(50.dp).testTag("second")) })
            }
        }
        val first = compose.onNodeWithTag("first").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("second").fetchSemanticsNode().boundsInRoot
        assertTrue(second.top > first.bottom)
        assertEquals(first.width, second.width)
    }
}
