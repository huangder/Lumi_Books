package com.huangder.lumibooks.ui.home

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ApplicationProvider
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.dataStore
import com.huangder.lumibooks.util.ExternalImportDestination
import com.huangder.lumibooks.util.ExternalImportDestination.CopyIntoApp
import com.huangder.lumibooks.util.ExternalImportDestination.Folder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ExternalImportDestinationTest {
    private val books = Folder("Books", "content://documents/tree/primary%3ABooks")
    private val other = Folder("Books", "content://documents/tree/primary%3AArchive%2FBooks")

    @Test fun onlyTheExactWritableFolderCanBeReused() {
        assertNull(ExternalImportDestination.resolve(null, listOf(books)))
        assertNull(ExternalImportDestination.resolve(books.key, listOf(other)))
        assertEquals(books, ExternalImportDestination.resolve(books.key, listOf(other, books)))
        assertEquals(CopyIntoApp, ExternalImportDestination.resolve(CopyIntoApp.key, emptyList()))
    }

    @Test fun destinationIsLocalAndClearedOnRemovalOrReset() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.dataStore.edit { it.clear() }
        val store = DataStoreManager(context)
        store.addAuthorizedBookDirectory(books.treeUri)
        store.addAuthorizedBookDirectory(other.treeUri)
        store.saveExternalImportDestination(books)
        store.removeAuthorizedBookDirectory(other.treeUri)
        assertEquals(books.key, DataStoreManager(context).externalImportDestinationKey.first())
        assertTrue(store.exportPortablePreferences("test").none { it.key == "external_import_destination" })
        store.removeAuthorizedBookDirectory(books.treeUri)
        assertNull(store.externalImportDestinationKey.first())
        store.saveExternalImportDestination(books)
        assertNull(store.externalImportDestinationKey.first())

        store.saveExternalImportDestination(CopyIntoApp)
        assertEquals(CopyIntoApp.key, store.externalImportDestinationKey.first())
        store.saveExternalImportDestination(null)
        assertNull(store.externalImportDestinationKey.first())
    }
}
