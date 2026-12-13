package com.huangder.lumibooks.ui.reader

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.ReaderCornerContent
import com.huangder.lumibooks.ui.reader.engine.RoundedHighlightTextView
import com.huangder.lumibooks.ui.settings.DetailActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdvancedSettingsSheetTest {
    @get:Rule val compose = createComposeRule()

    @Test fun imageOnlyBookStillShowsTextPreviewAndCommitsSpacingChanges() = verifyBookSpacing(withImage = true)

    @Test
    @Config(qualifiers = "en-rUS-w891dp-h411dp-xxhdpi")
    fun compactScreenKeepsBookSpacingAccessible() = verifyBookSpacing()

    @Test fun marginPreviewOnlyUpdatesDuringConfirmedHorizontalDrags() = verifyMarginPreview()

    @Test fun releasingMarginSliderRestoresPageAndScrollWhenSheetIsRebuilt() =
        verifyMarginPreview(rebuildOnCommit = true)

    private fun verifyMarginPreview(rebuildOnCommit: Boolean = false) {
        val overlayMounted = mutableStateOf(true)
        val margin = mutableFloatStateOf(38f)
        var previewCount = 0
        var commitCount = 0
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            val session = rememberSaveableStateHolder()
            if (overlayMounted.value) {
                session.SaveableStateProvider("advanced-settings") {
                    AdvancedSettingsSheet(
                        visible = true, previewText = "Live margin preview text.",
                        currentLineHeight = 1.5f, currentLetterSpacing = 0f,
                        currentFontType = "system", currentBackgroundSelection = "day", customBackgrounds = emptyList(),
                        currentMarginLeft = margin.floatValue, currentMarginRight = 38f,
                        currentMarginTop = 64f, currentMarginBottom = 64f,
                        currentBgColor = Color.White, currentBackgroundImagePath = null,
                        currentTextColor = Color.Black, currentTextColorOverride = null, currentFontSizeSp = 16f,
                        eInkModeEnabled = !rebuildOnCommit,
                        onLineHeightChange = {}, onLetterSpacingChange = {}, onFontTypeChange = {},
                        onBackgroundSelect = {}, onAddBackgroundColor = { _, _ -> },
                        onAddBackgroundImage = { _, _ -> }, onDeleteBackground = {},
                        onMarginLeftChange = {
                            margin.floatValue = it
                            commitCount++
                            if (rebuildOnCommit) overlayMounted.value = false
                        },
                        onMarginLeftPreview = { margin.floatValue = it; previewCount++ },
                        onMarginRightChange = {}, onMarginTopChange = {}, onMarginBottomChange = {},
                        readerTopLeftContent = ReaderCornerContent.NONE, readerTopRightContent = ReaderCornerContent.NONE,
                        readerBottomLeftContent = ReaderCornerContent.NONE, readerBottomRightContent = ReaderCornerContent.NONE,
                        onReaderCornerContentChange = { _, _ -> }, onTextColorChange = {}, onResetSettings = {}, onDismiss = {}
                    )
                }
            }
        }
        openTab(R.string.reader_settings_tab_page)
        val marginSlider = compose.onAllNodes(SemanticsMatcher("horizontal margin slider") {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == 0f..160f
        })[0]
        val label = compose.onNodeWithText(context.getString(R.string.label_margin_left))
        marginSlider.performScrollTo()
        marginSlider.performTouchInput { down(center) }
        label.assertIsDisplayed()
        marginSlider.performTouchInput { moveBy(Offset(0f, -120f)); up() }
        compose.runOnIdle {
            assertEquals(0, previewCount)
            assertEquals(0, commitCount)
        }

        marginSlider.performScrollTo()
        val sliderTop = marginSlider.fetchSemanticsNode().boundsInRoot.top
        marginSlider.performTouchInput { down(center); moveBy(Offset(120f, 0f)) }
        compose.runOnIdle { assertTrue(previewCount > 0) }
        marginSlider.performTouchInput { up() }
        if (rebuildOnCommit) {
            label.assertDoesNotExist()
            compose.runOnIdle { overlayMounted.value = true }
        }
        label.assertIsDisplayed()
        assertEquals(sliderTop, marginSlider.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.runOnIdle { assertEquals(1, commitCount) }
    }

    @Test fun typographyPreviewShowsOnlyTheActiveSliderAndCommitsOnRelease() {
        var previewCount = 0
        var commitCount = 0
        var latestPreview = 1.5f
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            AdvancedSettingsSheet(
                visible = true, previewText = "Live typography preview text.",
                currentLineHeight = latestPreview, currentLetterSpacing = 0f,
                currentFontType = "system", currentBackgroundSelection = "day", customBackgrounds = emptyList(),
                currentMarginLeft = 38f, currentMarginRight = 38f,
                currentMarginTop = 64f, currentMarginBottom = 64f,
                currentBgColor = Color.White, currentBackgroundImagePath = null,
                currentTextColor = Color.Black, currentTextColorOverride = null, currentFontSizeSp = 16f,
                preservePublisherLayout = true, eInkModeEnabled = true,
                onLineHeightChange = { latestPreview = it; commitCount++ },
                onLineHeightPreview = { latestPreview = it; previewCount++ },
                onLetterSpacingChange = {}, onFontTypeChange = {},
                onBackgroundSelect = {}, onAddBackgroundColor = { _, _ -> },
                onAddBackgroundImage = { _, _ -> }, onDeleteBackground = {},
                onMarginLeftChange = {}, onMarginRightChange = {}, onMarginTopChange = {}, onMarginBottomChange = {},
                readerTopLeftContent = ReaderCornerContent.NONE, readerTopRightContent = ReaderCornerContent.NONE,
                readerBottomLeftContent = ReaderCornerContent.NONE, readerBottomRightContent = ReaderCornerContent.NONE,
                onReaderCornerContentChange = { _, _ -> }, onTextColorChange = {}, onResetSettings = {}, onDismiss = {}
            )
        }
        openTab(R.string.reader_settings_tab_text)
        val lineSliderMatcher = SemanticsMatcher("line height slider") {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == 0.5f..2.5f
        }
        val lineSlider = compose.onNode(lineSliderMatcher).performScrollTo()
        lineSlider.performTouchInput { down(center); moveBy(Offset(120f, 0f)) }
        compose.runOnIdle {
            assertTrue("Dragging should update the reader before release", previewCount > 0)
            assertEquals(0, commitCount)
        }
        assertEquals(2, compose.onAllNodes(lineSliderMatcher).fetchSemanticsNodes().size)
        compose.onAllNodes(lineSliderMatcher)[0].performTouchInput { up() }
        compose.runOnIdle {
            assertEquals(1, commitCount)
        }
        assertEquals(1, compose.onAllNodes(lineSliderMatcher).fetchSemanticsNodes().size)
    }

    @Test fun settingsAreSplitIntoTabbedPages() {
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            AdvancedSettingsSheet(
                visible = true, previewText = "Tabbed settings preview.",
                currentLineHeight = 1.5f, currentLetterSpacing = 0f,
                currentFontType = "system", currentBackgroundSelection = "day", customBackgrounds = emptyList(),
                currentMarginLeft = 38f, currentMarginRight = 38f,
                currentMarginTop = 64f, currentMarginBottom = 64f,
                currentBgColor = Color.White, currentBackgroundImagePath = null,
                currentTextColor = Color.Black, currentTextColorOverride = null, currentFontSizeSp = 16f,
                eInkModeEnabled = true,
                onLineHeightChange = {}, onLetterSpacingChange = {}, onFontTypeChange = {},
                onBackgroundSelect = {}, onAddBackgroundColor = { _, _ -> },
                onAddBackgroundImage = { _, _ -> }, onDeleteBackground = {},
                onMarginLeftChange = {}, onMarginRightChange = {}, onMarginTopChange = {}, onMarginBottomChange = {},
                readerTopLeftContent = ReaderCornerContent.NONE, readerTopRightContent = ReaderCornerContent.NONE,
                readerBottomLeftContent = ReaderCornerContent.NONE, readerBottomRightContent = ReaderCornerContent.NONE,
                onReaderCornerContentChange = { _, _ -> }, onTextColorChange = {}, onResetSettings = {}, onDismiss = {}
            )
        }
        // E-ink without image adjustments has no appearance content, so that tab is dropped.
        compose.onNode(tabLabel(R.string.reader_settings_tab_appearance)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.reader_settings_text_spacing)).performScrollTo().assertIsDisplayed()
        openTab(R.string.reader_settings_tab_controls)
        compose.onNodeWithText("Turn pages by tapping the edges").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.reader_custom_taps_title))
            .performScrollTo().assertIsDisplayed().performClick()
        val intent = shadowOf(context).nextStartedActivity
        assertEquals(DetailActivity::class.java.name, intent?.component?.className)
        assertEquals(ReaderCustomization.CATEGORY_TAPS, intent?.getStringExtra("category"))
        compose.onNodeWithText(context.getString(R.string.reset_reader_settings))
            .performScrollTo().assertIsDisplayed()
        // The text page is two pages away and no longer composed.
        compose.onAllNodes(hasText(context.getString(R.string.reader_settings_text_spacing)))
            .assertCountEquals(0)
    }

    private fun tabLabel(label: Int): SemanticsMatcher =
        hasText(RuntimeEnvironment.getApplication().getString(label)) and
            hasAnyAncestor(hasTestTag("reader-advanced-settings-tabs"))

    private fun openTab(label: Int) {
        compose.onNode(tabLabel(label)).performClick()
        compose.waitForIdle()
    }

    private fun verifyBookSpacing(withImage: Boolean = false) {
        val lineHeight = mutableFloatStateOf(1.5f)
        val letterSpacing = mutableFloatStateOf(0f)
        val context = RuntimeEnvironment.getApplication()
        val previewImage = if (withImage) {
            BitmapDrawable(context.resources, Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888))
        } else null
        lateinit var composeView: View
        compose.setContent {
            composeView = LocalView.current
            AdvancedSettingsSheet(
                visible = true,
                previewText = if (withImage) "" else "A preview paragraph with enough words to fill several lines.",
                previewImage = previewImage, imageAdjustmentsEnabled = withImage,
                currentLineHeight = lineHeight.floatValue, currentLetterSpacing = letterSpacing.floatValue,
                currentFontType = "system", currentBackgroundSelection = "day", customBackgrounds = emptyList(),
                currentMarginLeft = 38f, currentMarginRight = 38f,
                currentMarginTop = 64f, currentMarginBottom = 64f,
                currentBgColor = Color.White, currentBackgroundImagePath = null,
                currentTextColor = Color.Black, currentTextColorOverride = null, currentFontSizeSp = 16f,
                preservePublisherLayout = true, publisherSuiteActive = true, eInkModeEnabled = true,
                onLineHeightChange = { lineHeight.floatValue = it },
                onLetterSpacingChange = { letterSpacing.floatValue = it },
                onFontTypeChange = {}, onBackgroundSelect = {}, onAddBackgroundColor = { _, _ -> },
                onAddBackgroundImage = { _, _ -> }, onDeleteBackground = {},
                onMarginLeftChange = {}, onMarginRightChange = {}, onMarginTopChange = {}, onMarginBottomChange = {},
                readerTopLeftContent = ReaderCornerContent.NONE, readerTopRightContent = ReaderCornerContent.NONE,
                readerBottomLeftContent = ReaderCornerContent.NONE, readerBottomRightContent = ReaderCornerContent.NONE,
                onReaderCornerContentChange = { _, _ -> }, onTextColorChange = {}, onResetSettings = {}, onDismiss = {}
            )
        }
        val editingLabel = compose.onNodeWithText(context.getString(R.string.reader_layout_editing_book))
        editingLabel.assertIsDisplayed()
        val labelTopDp = editingLabel.fetchSemanticsNode().boundsInRoot.top / context.resources.displayMetrics.density
        // The compact preview leaves the settings visible, even on a short screen.
        assertTrue("Settings start too low: $labelTopDp", labelTopDp < 400f)
        openTab(R.string.reader_settings_tab_text)
        for (label in listOf(R.string.label_line_height, R.string.label_letter_spacing,
            R.string.label_paragraph_spacing, R.string.label_first_line_indent)) {
            compose.onNodeWithText(context.getString(label)).performScrollTo().assertIsDisplayed()
        }
        val lineSlider = SemanticsMatcher("line height slider") {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == 0.5f..2.5f
        }
        compose.onNode(lineSlider).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.8f) }
        compose.runOnIdle { assertEquals(1.8f, lineHeight.floatValue, 0.01f) }
        compose.onNode(lineSlider).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        compose.runOnIdle { assertEquals(0.5f, lineHeight.floatValue, 0.01f) }
        val letterSlider = SemanticsMatcher("letter spacing slider") {
            it.config.getOrNull(SemanticsProperties.ProgressBarRangeInfo)?.range == -5f..10f
        }
        compose.onNode(letterSlider).performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-2f) }
        compose.runOnIdle { assertEquals(-2f, letterSpacing.floatValue, 0.01f) }
        if (withImage) {
            val sample = context.getString(R.string.preview_text).take(18)
            val imagePreview = compose.onNodeWithTag("reader-image-adjustment-preview")
            assertTextPreviewIsVisible(composeView, sample)
            imagePreview.assertDoesNotExist()
            openTab(R.string.reader_settings_tab_appearance)
            compose.onNodeWithText(context.getString(R.string.reader_image_adjustment))
                .performScrollTo().performClick()
            imagePreview.performScrollTo().assertIsDisplayed()
            assertTextPreviewIsVisible(composeView, sample)
        }
    }

    private fun assertTextPreviewIsVisible(root: View, sample: String) = compose.runOnIdle {
        fun descendants(view: View): Sequence<View> = sequence {
            yield(view)
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) yieldAll(descendants(view.getChildAt(index)))
            }
        }
        val preview = descendants(root).filterIsInstance<RoundedHighlightTextView>()
            .first { it.text.toString().contains(sample) }
        val visibleBounds = Rect()
        assertTrue("The native text preview should be visible", preview.getGlobalVisibleRect(visibleBounds))
        assertTrue("The preview should show at least one line", visibleBounds.height() >= preview.lineHeight)
    }
}
