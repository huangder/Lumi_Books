package com.huangder.lumibooks.ui.reader

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDestinationNameTreeNode
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDDocumentNameDictionary
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionGoTo
import com.tom_roush.pdfbox.pdmodel.interactive.action.PDActionURI
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDNamedDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26], application = Application::class)
class PdfOutlineTest {
    @Test
    fun readsNestedDirectAndNamedDestinationsInDocumentOrder() = runBlocking {
        val entries = readFixture { document ->
            val pages = List(4) { PDPage().also(document::addPage) }
            val catalog = document.documentCatalog
            catalog.names = PDDocumentNameDictionary(catalog).apply {
                dests = PDDestinationNameTreeNode().apply {
                    names = mapOf("section" to PDPageFitDestination().apply { page = pages[2] })
                }
            }
            catalog.documentOutline = PDDocumentOutline().apply {
                val preface = PDOutlineItem().apply { title = "序章"; setDestination(pages[0]) }
                val part = PDOutlineItem().apply { title = "第一部" }
                val section = PDOutlineItem().apply {
                    title = "第一节"
                    action = PDActionGoTo().apply { destination = PDNamedDestination("section") }
                }
                val subsection = PDOutlineItem().apply {
                    title = "小节"
                    setDestination(PDPageFitDestination().apply { pageNumber = 3 })
                }
                val external = PDOutlineItem().apply {
                    title = "外部网址"
                    action = PDActionURI().apply { uri = "https://example.org" }
                }
                val appendix = PDOutlineItem().apply { title = "附录"; setDestination(pages[1]) }
                addLast(preface)
                addLast(part)
                part.addLast(section)
                section.addLast(subsection)
                part.addLast(external)
                addLast(appendix)
            }
        }

        assertEquals(
            listOf(
                PdfOutlineEntry("序章", 0, 0),
                PdfOutlineEntry("第一部", 0, null),
                PdfOutlineEntry("第一节", 1, 2),
                PdfOutlineEntry("小节", 2, 3),
                PdfOutlineEntry("附录", 0, 1)
            ),
            entries
        )
    }

    @Test
    fun skipsInvalidTargetsAndStopsAtCyclicSiblings() = runBlocking {
        val entries = readFixture { document ->
            val page = PDPage().also(document::addPage)
            document.documentCatalog.documentOutline = PDDocumentOutline().apply {
                val part = PDOutlineItem().apply { title = "Empty group" }
                val invalid = PDOutlineItem().apply {
                    title = "Invalid"
                    setDestination(PDPageFitDestination().apply { pageNumber = 12 })
                }
                val valid = PDOutlineItem().apply { title = "Valid"; setDestination(page) }
                addLast(part)
                part.addLast(invalid)
                addLast(valid)
                valid.cosObject.setItem(COSName.NEXT, part)
            }
        }

        assertEquals(listOf(PdfOutlineEntry("Valid", 0, 0)), entries)
    }

    @Test
    fun returnsEmptyForPdfWithoutOutline() = runBlocking {
        assertEquals(emptyList<PdfOutlineEntry>(), readFixture { it.addPage(PDPage()) })
    }

    private suspend fun readFixture(createDocument: (PDDocument) -> Unit): List<PdfOutlineEntry> {
        val context = RuntimeEnvironment.getApplication()
        PDFBoxResourceLoader.init(context)
        val file = File.createTempFile("pdf-outline-test", ".pdf", context.cacheDir)
        try {
            PDDocument().use { document ->
                createDocument(document)
                document.save(file)
            }
            return loadPdfOutline(context, file.path)
        } finally {
            file.delete()
        }
    }
}
