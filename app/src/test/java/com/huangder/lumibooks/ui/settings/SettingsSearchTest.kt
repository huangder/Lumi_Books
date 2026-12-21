package com.huangder.lumibooks.ui.settings

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.MotionPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "en-w360dp-h800dp-mdpi")
class SettingsSearchTest {
    @get:Rule val compose = createComposeRule()

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun clearRecents() {
        context.getSharedPreferences("settings_search", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun matchesLocalizedTermsAndPinyinInOrder() {
        val terms = SettingsSearchTerms("軟體字級", listOf("字体大小", "字體大小"), "ruan ti zi ji | zi ti da xiao")
        assertEquals(0, terms.rank(normalizeSettingsQuery("軟體字級")))
        assertEquals(1, terms.rank(normalizeSettingsQuery("字体大小")))
        assertEquals(2, terms.rank(normalizeSettingsQuery("體大")))
        assertEquals(3, terms.rank(normalizeSettingsQuery("ＺＩ ＴＩ")))
        assertEquals(4, terms.rank(normalizeSettingsQuery("ZT")))
        assertNull(terms.rank(normalizeSettingsQuery("unknown")))
    }

    @Test fun storesFiveUniqueSuccessfulDestinationsAcrossInstances() {
        val history = SettingsSearchHistory(context)
        listOf("a", "b", "c", "d", "e", "f", "c").forEach(history::record)
        assertEquals(listOf("c", "f", "e", "d", "b"), SettingsSearchHistory(context).load())
    }

    @Test fun catalogOrdersExactResultsAndOmitsUnavailableControls() {
        val index = catalog().map { IndexedSetting(context, it) }
        assertEquals(index.size, index.map(IndexedSetting::id).distinct().size)
        assertEquals(R.string.category_webdav, findSettings(index, "  WEBdav ").first().entry.title)
        assertTrue(findSettings(index, "ziti").any { it.entry.title == R.string.label_app_font_size })
        assertTrue(findSettings(index, "zt").any { it.entry.title == R.string.label_app_font_size })
        assertTrue(findSettings(index, "记住本次选择").any { it.entry.title == R.string.external_import_method })
        for (query in listOf("Animated icons", "dongtaitubiao", "底栏动画")) {
            assertEquals(R.string.animate_bottom_bar_icons, findSettings(index, query).first().entry.title)
        }
        for (query in listOf("震动", "振动", "haptics")) {
            assertTrue(findSettings(index, query).any { it.entry.title == R.string.space_haptics_enabled })
        }
        assertTrue(index.none { it.entry.title == R.string.liquid_glass_hdr_highlight })
    }

    @Test fun opensSpecificRowFromSearchAndKeepsQuery() {
        lateinit var intent: Intent
        val navigationContext = object : ContextWrapper(context) {
            override fun startActivity(activityIntent: Intent) {
                intent = activityIntent
            }
        }
        val entries = catalog(navigationContext)
        compose.setContent {
            EBookReaderTheme(appTheme = "lumi", motionPreference = MotionPreference.REDUCED) {
                SettingsSearchLayout(entries) { Box(Modifier.fillMaxSize()) }
            }
        }
        compose.onNodeWithTag("settings-search-launcher").performClick()
        compose.onNodeWithText(context.getString(R.string.settings_search_suggestions)).assertIsDisplayed()
        compose.onNodeWithTag("settings-search-input").performTextInput("zzzzz")
        compose.onNodeWithText(context.getString(R.string.search_no_results)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.clear)).performClick()
        compose.onNodeWithTag("settings-search-input").performTextInput("Font size")
        val title = context.getString(R.string.label_app_font_size)
        compose.onNodeWithText(title).performClick()
        assertEquals("display", intent.getStringExtra("category"))
        assertEquals("row-label_app_font_size", intent.getStringExtra("target_section"))
        assertEquals(listOf("label_app_font_size"), SettingsSearchHistory(context).load())
        compose.onNodeWithText(title).assertIsDisplayed()
    }

    @Test fun searchPillFollowsTheKeyboardAndLeavesResultsAboveIt() {
        val keyboardHeight = mutableIntStateOf(0)
        compose.setContent {
            EBookReaderTheme(appTheme = "lumi", motionPreference = MotionPreference.STANDARD) {
                SettingsSearchLayout(catalog(), keyboardInsets = WindowInsets(bottom = keyboardHeight.intValue)) {
                    Box(Modifier.fillMaxSize())
                }
            }
        }
        val launcher = compose.onNodeWithTag("settings-search-launcher")
        val field = compose.onNodeWithTag("settings-search-field")
        val restingBounds = launcher.getUnclippedBoundsInRoot()
        launcher.performClick()
        assertEquals(restingBounds, field.getUnclippedBoundsInRoot())

        compose.runOnIdle { keyboardHeight.intValue = 120 }
        val openingBounds = field.getUnclippedBoundsInRoot()
        compose.runOnIdle { keyboardHeight.intValue = 280 }
        val openBounds = field.getUnclippedBoundsInRoot()
        assertEquals(160.dp, openingBounds.bottom - openBounds.bottom)
        val keyboardTop = compose.onRoot().getUnclippedBoundsInRoot().bottom - 280.dp
        assertTrue(keyboardTop - openBounds.bottom in 0.dp..16.dp)
        val results = compose.onNodeWithTag("settings-search-results").getUnclippedBoundsInRoot()
        assertTrue(results.bottom <= openBounds.top)

        compose.runOnIdle { keyboardHeight.intValue = 0 }
        assertEquals(restingBounds, field.getUnclippedBoundsInRoot())
        compose.onNodeWithContentDescription(context.getString(R.string.close)).performClick()
        assertEquals(restingBounds, launcher.getUnclippedBoundsInRoot())
    }

    private fun catalog(context: Context = this.context) = settingsSearchCatalog(
        context,
        showAccentColor = true,
        showGlassControls = false,
        showGlassHdr = false,
        showWebdavSyncControls = false,
        onEditNickname = {},
        onSelectAvatar = { true }
    )
}
