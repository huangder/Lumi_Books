package com.huangder.lumibooks.ui.space.compose

import android.app.Application
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class StickerCollectionsTest {
    @Test fun favoritesAndPacksSurviveReopeningWithoutCopyingOrDeletingArt() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("collections_test", 0)
        val store = StickerCollections(prefs)
        store.namePack("旅行")
        store.namePack("Book")
        store.namePack("book")
        store.namePack("  ")
        assertEquals(3, store.packs.size)
        store.toggle(FAVORITES, "c:cat")
        store.toggle("旅行", "c:cat")
        store.toggle("旅行", "i:cat")
        store.namePack("日记", "旅行")
        val reopened = StickerCollections(prefs)
        assertEquals(setOf("c:cat", "i:cat"), reopened.packs["日记"])
        reopened.toggle("日记", "i:cat")
        assertEquals(setOf("c:cat"), reopened.packs["日记"])
        reopened.remove("日记")
        reopened.remove(FAVORITES)
        assertEquals(setOf("c:cat"), StickerCollections(prefs).packs[FAVORITES])
        assertFalse("日记" in StickerCollections(prefs).packs)
    }
}
