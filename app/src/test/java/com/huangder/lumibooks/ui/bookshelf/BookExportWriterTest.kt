package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.domain.model.BookFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BookExportWriterTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun singleExportPreservesBytesAndStoredFormat() = runBlocking {
        val bytes = byteArrayOf(0, 1, -1)
        val name = bookExportFileName(BookFormat.AZW3, "Edited title", "copy.azw3", "Original.epub")
        val output = ByteArrayOutputStream()

        writeBookExport(listOf(BookExportFile(name, "book")), output, { bytes.inputStream() }) { emptyMap() }

        assertEquals("copy.azw3", name)
        assertArrayEquals(bytes, output.toByteArray())
    }

    @Test
    fun batchKeepsBothCopiesOfCaseInsensitiveDuplicateNames() = runBlocking {
        val files = listOf(
            BookExportFile("Book.epub", "first"),
            BookExportFile("Book (2).epub", "second"),
            BookExportFile("book.epub", "third")
        )

        assertEquals(
            mapOf("Book.epub" to "first", "Book (2).epub" to "second", "book (3).epub" to "third"),
            readArchive(files)
        )
    }

    @Test
    fun markdownArchiveKeepsRelativeImagePathsAndSeparatesBooks() = runBlocking {
        val asset = temporaryFolder.newFile().apply { writeText("image") }
        val files = listOf(BookExportFile("Book.md", "document", hasMarkdownAssets = true))
        val assets = mapOf("images/cover.png" to asset)
        assertEquals(
            mapOf("Book.md" to "document", "images/cover.png" to "image"),
            readArchive(files, assets)
        )
        assertEquals(
            mapOf("Book/Book.md" to "document", "Book/images/cover.png" to "image", "Reader.pdf" to "pdf"),
            readArchive(files + BookExportFile("Reader.pdf", "pdf"), assets)
        )
    }

    private suspend fun readArchive(
        files: List<BookExportFile>,
        assets: Map<String, File> = emptyMap()
    ): Map<String, String> {
        val output = ByteArrayOutputStream()
        writeBookExport(files, output, { it.byteInputStream() }) { assets }
        return ZipInputStream(output.toByteArray().inputStream()).use { zip ->
            buildMap {
                while (true) {
                    val entry = zip.nextEntry ?: break
                    put(entry.name, zip.readBytes().decodeToString())
                }
            }
        }
    }
}
