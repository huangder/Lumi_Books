package com.huangder.lumibooks.ui

import android.app.Application
import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DiscoveryTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun remembersOpenedFeaturesIndependentlyAndKeepsEarlierReadEntries() {
        context.getSharedPreferences("feature_tours", Context.MODE_PRIVATE)
            .edit().putStringSet("seen", setOf("toc.19")).commit()

        val discovery = Discovery(context)
        assertTrue(discovery.unread(NewFeature.SETTINGS))
        assertTrue(discovery.unread(NewFeature.SETTINGS_SEARCH))
        assertFalse(discovery.unread(NewFeature.TOC))

        discovery.read(NewFeature.SETTINGS)
        val reopened = Discovery(context)
        assertFalse(reopened.unread(NewFeature.SETTINGS))
        assertFalse(reopened.unread(NewFeature.TOC))
        assertTrue(reopened.unread(NewFeature.SETTINGS_SEARCH))
    }
}
