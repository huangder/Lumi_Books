package com.huangder.lumibooks.ui.components

import android.app.Application
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.huangder.lumibooks.data.local.DataStoreManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TabIconMotionTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val files = TemporaryFolder()

    // Give the process-wide DataStore delegate a separate Robolectric sandbox so
    // its file belongs to this application even after other preference tests.
    @Config(sdk = [32], instrumentedPackages = ["com.huangder.lumibooks.ui.components"])
    @Test fun motionPreferencePersistsIndependentlyOfLabels() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val settings = DataStoreManager(context)
        assertTrue(settings.animateBottomBarIcons.first())
        assertFalse(settings.showBottomBarLabels.first())
        settings.saveAnimateBottomBarIcons(false)
        settings.saveShowBottomBarLabels(true)

        // A second manager shares the process-wide DataStore. Read a cold copy instead.
        val snapshot = context.preferencesDataStoreFile("settings")
            .copyTo(files.root.resolve("reopened.preferences_pb"))
        val job = SupervisorJob()
        try {
            val disk = PreferenceDataStoreFactory.create(
                scope = CoroutineScope(job + Dispatchers.IO), produceFile = { snapshot }
            ).data.first()
            assertEquals(false, disk[booleanPreferencesKey("animate_bottom_bar_icons")])
            assertEquals(true, disk[booleanPreferencesKey("show_bottom_bar_labels")])
        } finally {
            job.cancelAndJoin()
        }
        settings.saveAnimateBottomBarIcons(true)
        assertTrue(settings.animateBottomBarIcons.first())
        assertTrue(settings.showBottomBarLabels.first())
        settings.saveShowBottomBarLabels(false)
        assertTrue(settings.animateBottomBarIcons.first())
        assertFalse(settings.showBottomBarLabels.first())
    }

    @Test fun dragPreviewsOnlyTheNearbyIconAndRapidSelectionCancelsThePreviousMotion() {
        val selected = mutableIntStateOf(0)
        lateinit var indicator: LiquidGlassTabMotionState
        lateinit var icons: List<TabIconMotion>
        compose.setContent {
            val scope = rememberCoroutineScope()
            indicator = remember { LiquidGlassTabMotionState(scope, 0f, 0f..2f, motionEnabled = true) }
            icons = rememberTabIconMotions(selected.intValue, indicator)
        }
        compose.mainClock.autoAdvance = false
        compose.runOnIdle {
            assertTrue(icons.all { it.elapsed == 0f })
            indicator.press()
            indicator.updateValue(1f)
        }
        compose.mainClock.advanceTimeBy(400)
        compose.runOnIdle {
            assertTrue(icons[1].compression > .5f)
            assertTrue(icons[0].compression < .01f && icons[2].compression < .01f)
            assertTrue(icons.all { it.elapsed == 0f })
            indicator.release()
            selected.intValue = 1
        }
        compose.mainClock.advanceTimeBy(112)
        compose.runOnIdle {
            assertTrue(icons[1].elapsed > 0f)
            selected.intValue = 2
        }
        compose.mainClock.advanceTimeBy(112)
        compose.runOnIdle {
            assertEquals(0f, icons[1].elapsed, 0f)
            assertTrue(icons[2].elapsed > 0f)
        }
        compose.mainClock.advanceTimeBy(600)
        compose.runOnIdle { assertTrue(icons.all { it.elapsed == 0f && it.compression == 0f }) }
    }
}
