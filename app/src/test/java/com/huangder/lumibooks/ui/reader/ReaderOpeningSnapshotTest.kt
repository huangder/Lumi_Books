package com.huangder.lumibooks.ui.reader

import android.app.Application
import android.graphics.Bitmap
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.repository.HighlightRuleRepository
import com.huangder.lumibooks.domain.repository.ReadingRepository
import java.io.DataOutputStream
import java.io.File
import java.lang.reflect.Proxy
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReaderOpeningSnapshotTest {
    private fun page() = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)

    @Test fun `settled page is handed over while the reader still shows it`() {
        val sink = ReaderOpeningSnapshotSink()
        sink.currentIdentity = listOf(3, 7)
        val bitmap = page()
        sink.offer(listOf(3, 7), bitmap)
        assertSame(bitmap, sink.takeMatching())
        assertTrue(!bitmap.isRecycled)
    }

    @Test fun `page is dropped once the reader moved away from it`() {
        val sink = ReaderOpeningSnapshotSink()
        sink.currentIdentity = listOf(3, 7)
        val bitmap = page()
        sink.offer(listOf(3, 7), bitmap)
        sink.currentIdentity = listOf(3, 8)
        assertNull(sink.takeMatching())
        assertTrue(bitmap.isRecycled)
    }

    @Test fun `copies that finish late or after leaving are discarded`() {
        val sink = ReaderOpeningSnapshotSink()
        sink.currentIdentity = listOf(3, 8)
        val stale = page()
        sink.offer(listOf(3, 7), stale)
        assertTrue(stale.isRecycled)
        assertNull(sink.takeMatching())
        val afterExit = page()
        sink.offer(listOf(3, 8), afterExit)
        assertTrue(afterExit.isRecycled)
    }

    @Test fun `a page turn must settle at the requested position before it can be cached`() {
        val sink = ReaderOpeningSnapshotSink()
        val oldPosition = ReaderOpeningPosition(3, 7, 11, null, null, null, 0L)
        val newPosition = oldPosition.copy(page = 8)
        var settledPosition: ReaderOpeningPosition? = null
        sink.rendererPageSettled = { it == settledPosition }
        sink.unobstructedPosition = oldPosition

        assertFalse(sink.canCaptureOnClose(oldPosition))
        settledPosition = newPosition
        assertFalse(sink.canCaptureOnClose(oldPosition))
        assertFalse(sink.canCaptureOnClose(newPosition))
        sink.unobstructedPosition = newPosition
        assertTrue(sink.canCaptureOnClose(newPosition))
    }

    @Test fun `key changes whenever the opening would show a different page`() {
        val book = Book("b", "B", "Author", "/books/b.epub", null, BookFormat.EPUB, 0, 0.25f,
            locatorJson = "{\"chapter\":3}", createdAt = 0, sourceLastModified = 10)
        val display = ReaderOpeningDisplay(1080, 2400, 3f, 1f, "zh-CN", false, "system")
        val fingerprint = "source-fingerprint"
        val key = readerOpeningSnapshotKey(book, "prefs", display, fingerprint)
        assertEquals(key, readerOpeningSnapshotKey(book.copy(title = "Renamed"), "prefs", display, fingerprint))
        assertEquals(64, key.source.length)
        assertEquals(64, key.position.length)
        assertEquals(64, key.appearance.length)
        assertEquals(64, key.viewport.length)
        listOf(
            readerOpeningSnapshotKey(book.copy(readingProgress = 0.26f), "prefs", display, fingerprint),
            readerOpeningSnapshotKey(book.copy(locatorJson = "{\"chapter\":4}"), "prefs", display, fingerprint),
            readerOpeningSnapshotKey(book.copy(sourceLastModified = 11), "prefs", display, fingerprint),
            readerOpeningSnapshotKey(book, "prefs-larger-font", display, fingerprint),
            readerOpeningSnapshotKey(book, "prefs", display.copy(width = 1200), fingerprint),
            readerOpeningSnapshotKey(book, "prefs", display.copy(appIsDark = true), fingerprint),
            readerOpeningSnapshotKey(book, "prefs", display, "changed-source-fingerprint")
        ).forEach { assertNotEquals(key, it) }
    }

    @Test fun `a matching legacy screenshot survives cache eviction and process recreation`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        fun store() = ReaderOpeningSnapshotStore(
            context, DataStoreManager(context), unusedRepository<ReadingRepository>(),
            unusedRepository<HighlightRuleRepository>()
        )
        val bookId = "previously-read"
        val key = ReaderOpeningSnapshotKey(2, "source", "position", "appearance", "viewport")
        val name = MessageDigest.getInstance("SHA-1").digest(bookId.toByteArray()).toHexString() + ".page"
        val legacy = File(context.cacheDir, "reader_opening_pages/$name")
        legacy.parentFile!!.mkdirs()
        DataOutputStream(legacy.outputStream()).use {
            it.writeInt(key.version)
            it.writeUTF(key.source)
            it.writeUTF(key.position)
            it.writeUTF(key.appearance)
            it.writeUTF(key.viewport)
            assertTrue(page().compress(Bitmap.CompressFormat.PNG, 100, it))
        }

        val firstProcess = store()
        assertNull(firstProcess.load(bookId, key.copy(position = "different")))
        assertTrue(legacy.isFile)
        assertNotNull(firstProcess.load(bookId, key))
        assertFalse(legacy.exists())

        val nextProcess = store()
        assertNotNull(nextProcess.load(bookId, key))
        nextProcess.clear()
        assertNull(nextProcess.load(bookId, key))
    }

    private inline fun <reified T> unusedRepository(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("Unexpected repository call: ${method.name}")
        } as T
}
