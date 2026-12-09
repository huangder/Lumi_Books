package com.huangder.lumibooks.ui.components

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalAppThemeVariant
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppLoadingIndicatorTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun glassGlyphUsesTheActualSurfaceTone() {
        assertEquals(Color.White, glassLoadingColor(Color(0xFF332B23)))
        assertEquals(Color(0xFF202124), glassLoadingColor(Color(0xFFF6E7CB)))
    }

    @Test
    fun staticIndicatorsStillExposeIndeterminateProgress() {
        compose.setContent {
            Column {
                CompositionLocalProvider(
                    LocalAppTheme provides "liquid_glass",
                    LocalAppThemeVariant provides "liquid_glass",
                    LocalMotionEnabled provides false
                ) {
                    AppLoadingIndicator(Modifier.testTag("reduced-motion"))
                }
                CompositionLocalProvider(LocalEInkMode provides true) {
                    AppLoadingIndicator(Modifier.testTag("e-ink"))
                }
            }
        }

        val indeterminate = SemanticsMatcher.expectValue(
            SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo.Indeterminate
        )
        compose.onNodeWithTag("reduced-motion").assert(indeterminate)
        compose.onNodeWithTag("e-ink").assert(indeterminate)
    }
}
