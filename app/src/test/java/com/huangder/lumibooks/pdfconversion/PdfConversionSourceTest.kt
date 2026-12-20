package com.huangder.lumibooks.pdfconversion

import android.app.Application
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import com.huangder.lumibooks.mineru.MineruApiException
import com.huangder.lumibooks.util.BookFileAccessTest.TreeOnlyProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PdfConversionSourceTest {
    @get:Rule val temporary = TemporaryFolder()
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val tree = DocumentsContract.buildTreeDocumentUri("pdf.test", "primary:Books")
    private val document = DocumentsContract.buildDocumentUriUsingTree(tree, "primary:Books/原书.pdf")

    private fun registerPdf(): File {
        val provider = Robolectric.setupContentProvider(TreeOnlyProvider::class.java, "pdf.test")
        provider.grantedDocument = document
        provider.file = temporary.newFile("book.pdf").apply { writeText("%PDF-1.7") }
        return provider.file
    }

    @Test fun treeDocumentIsStableDuringUploadAndReopenedForRetry() = runBlocking {
        val original = registerPdf()
        val snapshot = withPdfSource(context, document.toString(), original.length()) { source ->
            original.writeText("updated")
            assertEquals("%PDF-1.7", source.readText())
            source
        }
        assertFalse(snapshot.exists())
        withPdfSource(context, document.toString()) { assertEquals("updated", it.readText()) }
    }

    @Test fun oversizedDocumentStopsBeforeConversionAndCleansUp() {
        val original = registerPdf()
        val before = context.cacheDir.listFiles()?.toSet()
        val error = assertThrows(MineruApiException::class.java) {
            runBlocking { withPdfSource(context, document.toString(), 7) { error("Unexpected upload") } }
        }
        assertEquals(MineruApiException.Kind.FILE_LIMIT, error.kind)
        assertEquals(before, context.cacheDir.listFiles()?.toSet())
        assertTrue(original.isFile)
    }

    @Test fun cancellationRemovesOnlyTheSnapshot() {
        val original = registerPdf()
        lateinit var snapshot: File
        assertThrows(CancellationException::class.java) {
            runBlocking {
                withPdfSource(context, document.toString()) {
                    snapshot = it
                    throw CancellationException()
                }
            }
        }
        assertFalse(snapshot.exists())
        assertTrue(original.isFile)
    }

    @Test fun inaccessibleDocumentReportsMissingWithoutUploading() {
        registerPdf()
        val inaccessible = DocumentsContract.buildDocumentUriUsingTree(tree, "primary:Books/other.pdf")
        assertThrows(FileNotFoundException::class.java) {
            runBlocking { withPdfSource(context, inaccessible.toString()) { error("Unexpected upload") } }
        }
    }

    @Test fun localFileIsUsedInPlaceAndMissingFileFails() {
        val original = temporary.newFile()
        runBlocking { withPdfSource(context, original.path) { assertEquals(original, it) } }
        assertTrue(original.isFile)
        assertThrows(FileNotFoundException::class.java) {
            runBlocking { withPdfSource(context, original.path + ".missing") { error("Unexpected upload") } }
        }
    }
}
