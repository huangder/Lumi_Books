package com.huangder.lumibooks.data.backup

import android.app.Application
import com.huangder.lumibooks.edition.EditionAppThemeBackup
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppThemeBackupCompatibilityTest {
    @Test fun retainedOfficialThemeFilesCanBeBackedUpAgain() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val root = AppThemeBackup.directory(app)
        val library = File(root, AppThemeBackup.LIBRARY)
        val photoEntry = "assets/photo.webp"
        val photo = File(root, photoEntry)
        val staging = File(app.cacheDir, "theme-staging").apply { mkdirs() }
        photo.parentFile?.mkdirs()
        val libraryJson = """{"version":1,"activeId":"evening","themes":[{"id":"evening","name":"Evening"}]}"""
        library.writeText(libraryJson)
        photo.writeText("artwork")
        File(photo.parentFile, "draft.tmp").writeText("partial")

        val captured = EditionAppThemeBackup.capture(app, staging)
        assertEquals(setOf(AppThemeBackup.LIBRARY, photoEntry), captured.keys)
        assertEquals(libraryJson, captured.getValue(AppThemeBackup.LIBRARY).readText())
        assertEquals("artwork", captured.getValue(photoEntry).readText())
        assertNotEquals(photo, captured.getValue(photoEntry))
    }
}
