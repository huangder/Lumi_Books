package com.huangder.lumibooks.dictionary

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.MotionPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w320dp-h640dp-mdpi")
class DictionaryManagementLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun fourActionsKeepTwoAlignedColumnsWithLargeText() {
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                EBookReaderTheme(appTheme = "lumi", motionPreference = MotionPreference.REDUCED) {
                    Box(Modifier.padding(horizontal = 40.dp)) {
                        DictionaryManagementActions(false, {}, {},
                            importButton = { DictionaryManagementButton("Import dictionary", {}, it.testTag("import")) },
                            personalButton = { DictionaryManagementButton("Personal dictionary", {}, it.testTag("personal")) })
                    }
                }
            }
        }

        val left = compose.onNodeWithText(context.getString(R.string.translation_settings))
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val right = compose.onNodeWithText(context.getString(R.string.dictionary_refresh))
            .assertIsDisplayed().getUnclippedBoundsInRoot()
        val lowerLeft = compose.onNodeWithTag("import").assertIsDisplayed().getUnclippedBoundsInRoot()
        val lowerRight = compose.onNodeWithTag("personal").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(left.left, lowerLeft.left)
        assertEquals(left.right, lowerLeft.right)
        assertEquals(right.left, lowerRight.left)
        assertEquals(right.right, lowerRight.right)
        assertEquals(left.top, right.top)
        assertEquals(left.bottom, right.bottom)
        assertEquals(lowerLeft.top, lowerRight.top)
        assertEquals(lowerLeft.bottom, lowerRight.bottom)
        assertTrue(left.right < right.left)
        assertTrue(left.bottom < lowerLeft.top)
    }
}
