package com.huangder.lumibooks.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import com.huangder.lumibooks.data.local.ReaderPreferencesSnapshot
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.repository.HighlightRuleRepository
import com.huangder.lumibooks.domain.repository.ReadingRepository
import com.huangder.lumibooks.util.cache.BookFingerprint
import com.huangder.lumibooks.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Window traits that decide how a settled page is drawn. A saved page only stands in for the
 * reader when the next opening happens in the same window, theme and app font.
 */
internal data class ReaderOpeningDisplay(
    val width: Int,
    val height: Int,
    val density: Float,
    val fontScale: Float,
    val locale: String,
    val appIsDark: Boolean,
    val globalFontMode: String
)
internal fun readerOpeningDisplay(
    view: View,
    density: Float,
    fontScale: Float,
    appIsDark: Boolean,
    globalFontMode: String
): ReaderOpeningDisplay? {
    if (view.width <= 0 || view.height <= 0) return null
    return ReaderOpeningDisplay(
        width = view.width,
        height = view.height,
        density = density,
        fontScale = fontScale,
        locale = view.resources.configuration.locales[0]?.toLanguageTag().orEmpty(),
        appIsDark = appIsDark,
        globalFontMode = globalFontMode
    )
}

/** Brightness and one-time hints change while reading without changing the page pixels. */
internal fun ReaderPreferencesSnapshot.openingSnapshotFingerprint(): String = copy(
    brightness = 0f,
    txtEncodingHintShown = false,
    epubLayoutHintShown = false,
    mobiLayoutHintShown = false,
    readerFirstOpenHintAcknowledgementCount = 0
).toString()

internal data class ReaderOpeningSnapshotKey(
    val version: Int,
    val source: String,
    val position: String,
    val appearance: String,
    val viewport: String
) {
    fun mismatch(other: ReaderOpeningSnapshotKey): String? = when {
        version != other.version -> "version"
        source != other.source -> "source"
        position != other.position -> "position"
        appearance != other.appearance -> "appearance"
        viewport != other.viewport -> "viewport"
        else -> null
    }
}

/** Everything that must still match for a stored page to replace the opening placeholder. */
internal fun readerOpeningSnapshotKey(
    book: Book,
    preferencesFingerprint: String,
    display: ReaderOpeningDisplay,
    sourceFingerprint: String = "",
    version: Int = OPENING_SNAPSHOT_VERSION
): ReaderOpeningSnapshotKey = ReaderOpeningSnapshotKey(
    version = version,
    source = snapshotDigest(book.id, book.format.name, book.filePath, book.sourceLastModified, sourceFingerprint),
    position = snapshotDigest(book.locatorJson, book.readingProgress),
    appearance = snapshotDigest(preferencesFingerprint),
    viewport = snapshotDigest(display)
)

private fun snapshotDigest(vararg fields: Any?): String =
    MessageDigest.getInstance("SHA-256").digest(fields.joinToString("\u0001").toByteArray())
        .toHexString()

private const val OPENING_SNAPSHOT_VERSION = 2
private const val TAG = "ReaderOpeningPage"

internal fun traceOpeningSnapshot(event: String) {
    if (BuildConfig.DEBUG) Log.d(TAG, event)
}

internal data class ReaderOpeningPosition(
    val chapter: Int,
    val page: Int,
    val pageCount: Int,
    val rightChapter: Int?,
    val rightPage: Int?,
    val locator: String?,
    val contentRevision: Long
)

internal fun ReaderUiState.openingPosition(): ReaderOpeningPosition = ReaderOpeningPosition(
    currentChapterIndex, currentPageIndex, totalPages, rightChapterIndex, rightPageIndex,
    epubLocatorJson, contentRevision
)

/**
 * Holds the reader's newest settled page until the reader leaves. A page is handed out only
 * if the reader still shows the same identity; anything else would make the next opening jump.
 */
internal class ReaderOpeningSnapshotSink {
    private var page: Bitmap? = null
    private var pageIdentity: Any? = null
    private var pageDisplay: ReaderOpeningDisplay? = null
    private var pagePosition: ReaderOpeningPosition? = null
    var unobstructedPosition: ReaderOpeningPosition? = null
    private var closed = false
    var currentIdentity: Any? = null
    var rendererPageSettled: ((ReaderOpeningPosition) -> Boolean)? = null

    fun hasPage(identity: Any, display: ReaderOpeningDisplay?): Boolean =
        page != null && pageIdentity == identity && pageDisplay == display

    fun isRendererPageSettled(position: ReaderOpeningPosition): Boolean =
        rendererPageSettled?.invoke(position) != false

    fun canCaptureOnClose(position: ReaderOpeningPosition): Boolean =
        unobstructedPosition == position && isRendererPageSettled(position)

    fun offer(
        identity: Any,
        bitmap: Bitmap,
        display: ReaderOpeningDisplay? = null,
        position: ReaderOpeningPosition? = null
    ) {
        if (closed || identity != currentIdentity) {
            traceOpeningSnapshot(if (closed) "capture_discarded_closed" else "capture_discarded_identity_changed")
            bitmap.recycle()
            return
        }
        bitmap.prepareToDraw()
        page?.takeIf { it !== bitmap }?.recycle()
        page = bitmap
        pageIdentity = identity
        pageDisplay = display
        pagePosition = position
        traceOpeningSnapshot("capture_stored_in_memory")
    }

    /** Ownership of the returned bitmap moves to the caller; later offers are discarded. */
    fun takeMatching(display: ReaderOpeningDisplay? = null, position: ReaderOpeningPosition? = null): Bitmap? {
        closed = true
        val reason = when {
            page == null -> "capture_missing"
            pageIdentity != currentIdentity -> "capture_identity_changed"
            pageDisplay != display -> "capture_display_changed"
            pagePosition != position -> "capture_position_changed"
            else -> "capture_handoff_ready"
        }
        val result = page?.takeIf {
            pageIdentity != null && pageIdentity == currentIdentity && pageDisplay == display && pagePosition == position
        }
        traceOpeningSnapshot(reason)
        if (result == null) page?.recycle()
        page = null
        pageIdentity = null
        pageDisplay = null
        pagePosition = null
        return result
    }

    fun release() {
        closed = true
        page?.recycle()
        page = null
        pageIdentity = null
        pageDisplay = null
        pagePosition = null
    }
}

internal val LocalReaderOpeningSnapshotSink = staticCompositionLocalOf<ReaderOpeningSnapshotSink?> { null }
internal val LocalReaderOpeningDisplay = staticCompositionLocalOf<ReaderOpeningDisplay?> { null }

private const val OPENING_SNAPSHOT_SETTLE_MS = 240L

/**
 * Copies the window once a page has stayed unobstructed for a moment. Quick flips never wait
 * long enough to pay for a copy, and an overlay or a page change cancels the pending one.
 */
@Composable
internal fun ReaderOpeningSnapshotCapture(
    enabled: Boolean,
    unobstructed: Boolean,
    identity: Any,
    position: ReaderOpeningPosition,
    blockedReason: String = ""
) {
    val sink = LocalReaderOpeningSnapshotSink.current ?: return
    val display = LocalReaderOpeningDisplay.current
    val view = LocalView.current
    SideEffect {
        sink.currentIdentity = identity
        sink.unobstructedPosition = position.takeIf { unobstructed }
    }
    LaunchedEffect(sink, identity, position, display, enabled) {
        if (!enabled) {
            traceOpeningSnapshot("capture_skipped_disabled_$blockedReason")
            return@LaunchedEffect
        }
        if (display == null) {
            traceOpeningSnapshot("capture_skipped_display_unavailable")
            return@LaunchedEffect
        }
        if (sink.hasPage(identity, display)) {
            traceOpeningSnapshot("capture_skipped_has_page")
            return@LaunchedEffect
        }
        delay(OPENING_SNAPSHOT_SETTLE_MS)
        withFrameNanos { }
        if (!sink.canCaptureOnClose(position)) {
            traceOpeningSnapshot(
                if (sink.unobstructedPosition != position) "capture_skipped_position_changed"
                else "capture_skipped_renderer_unsettled"
            )
            return@LaunchedEffect
        }
        traceOpeningSnapshot("capture_started")
        val bitmap = captureReaderWindow(view)
        if (bitmap == null) {
            traceOpeningSnapshot("capture_failed")
        } else if (sink.canCaptureOnClose(position)) {
            sink.offer(identity, bitmap, display, position)
        } else {
            bitmap.recycle()
            traceOpeningSnapshot("capture_discarded_unsettled")
        }
    }
}

internal suspend fun captureReaderWindow(view: View): Bitmap? {
    val window = view.context.findReaderActivity()?.window ?: run {
        traceOpeningSnapshot("capture_failed_activity_unavailable")
        return null
    }
    if (!view.isAttachedToWindow || view.width <= 0 || view.height <= 0) {
        traceOpeningSnapshot("capture_failed_view_unavailable")
        return null
    }
    val origin = IntArray(2).also(view::getLocationInWindow)
    val rect = Rect(origin[0], origin[1], origin[0] + view.width, origin[1] + view.height)
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(window, rect, bitmap, { result ->
                if (result == PixelCopy.SUCCESS && continuation.isActive) {
                    traceOpeningSnapshot("capture_pixel_copy_success")
                    continuation.resume(bitmap) { _, undelivered, _ -> undelivered.recycle() }
                } else {
                    traceOpeningSnapshot("capture_pixel_copy_failed_$result")
                    bitmap.recycle()
                    if (continuation.isActive) continuation.resume(null)
                }
            }, Handler(Looper.getMainLooper()))
        } catch (error: IllegalArgumentException) {
            traceOpeningSnapshot("capture_pixel_copy_invalid_rect")
            bitmap.recycle()
            continuation.resume(null)
        }
    }
}

private tailrec fun Context.findReaderActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> if (baseContext === this) null else baseContext.findReaderActivity()
    else -> null
}

/**
 * Remembers the page each recently closed book showed, so the next hero opening can grow into
 * it. The newest captured page stays decoded in memory; older ones are read back from the cache.
 * The header and the image are replaced together so a reader can decode while a newer page encodes.
 */
@Singleton
class ReaderOpeningSnapshotStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val data: DataStoreManager,
    private val reading: ReadingRepository,
    private val highlightRules: HighlightRuleRepository
) {
    private class Entry(val bookId: String, val key: ReaderOpeningSnapshotKey, val page: Bitmap)

    private val lock = Any()
    private val diskRead = Mutex()
    private var recent: Entry? = null
    private var mutation = 0L
    private val pending = HashMap<String, Entry>()
    private val deleting = HashSet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val directory: File get() = File(context.noBackupFilesDir, DIRECTORY_NAME)
    private val legacyDirectory: File get() = File(context.cacheDir, DIRECTORY_NAME)

    /** Source checks can touch a document provider. Call off the main thread. */
    internal suspend fun keyFor(
        book: Book,
        preferences: ReaderPreferencesSnapshot,
        display: ReaderOpeningDisplay
    ): ReaderOpeningSnapshotKey? = coroutineScope {
        val fingerprint = BookFingerprint.resolve(context, book.filePath)
        if (!fingerprint.reliable) {
            traceOpeningSnapshot("key_source_unverifiable_size_${fingerprint.size}_modified_${fingerprint.lastModified}")
            return@coroutineScope null
        }
        val notes = async { reading.getNotesByBookId(book.id).first().sortedBy { it.id }.map { it.id to it.updatedAt } }
        val bookmarks = async { reading.getBookmarksByBookId(book.id).first().sortedBy { it.id }.map { it.id to it.updatedAt } }
        val highlight = async { highlightRules.getRulesForBook(book.id) }
        val replacement = data.replacementRules(book.id).first()
        val appearance = snapshotDigest(preferences.openingSnapshotFingerprint(), notes.await(), bookmarks.await(),
            highlight.await(), replacement.takeIf { it.enabled }?.rules?.filter { it.enabled })
        readerOpeningSnapshotKey(book, appearance, display, fingerprint.key).also {
            traceOpeningSnapshot("key_ready")
        }
    }

    private fun memoryPage(bookId: String, key: ReaderOpeningSnapshotKey, logMiss: Boolean = false): Bitmap? {
        val memoryEntry = synchronized(lock) { pending[bookId] ?: recent?.takeIf { it.bookId == bookId } }
        memoryEntry?.takeIf { it.key == key }?.let {
            traceOpeningSnapshot("memory_hit")
            return it.page
        }
        if (logMiss && memoryEntry != null) {
            traceOpeningSnapshot("memory_miss_${memoryEntry.key.mismatch(key) ?: "unknown"}")
        }
        return null
    }

    internal suspend fun load(bookId: String, key: ReaderOpeningSnapshotKey): Bitmap? {
        memoryPage(bookId, key)?.let { return it }
        return withContext(Dispatchers.IO) {
            diskRead.withLock { memoryPage(bookId, key, logMiss = true) ?: readSavedPage(bookId, key) }
        }
    }

    private fun readSavedPage(bookId: String, key: ReaderOpeningSnapshotKey): Bitmap? {
        val name = "${fileStem(bookId)}.page"
        val savedFile = File(directory, name)
        val (pageFile, readGeneration) = synchronized(lock) {
            if (bookId in deleting) return null
            (if (savedFile.isFile) savedFile else File(legacyDirectory, name)) to mutation
        }
        if (!pageFile.isFile) {
            traceOpeningSnapshot("disk_missing")
            return null
        }
        val decoded = runCatching {
            DataInputStream(pageFile.inputStream().buffered()).use { input ->
                val stored = ReaderOpeningSnapshotKey(input.readInt(), input.readUTF(), input.readUTF(),
                    input.readUTF(), input.readUTF())
                val mismatch = stored.mismatch(key)
                if (mismatch != null) {
                    traceOpeningSnapshot("disk_miss_$mismatch")
                    return null
                }
                BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.HARDWARE
                })
            }
        }.getOrNull()
        if (decoded == null) {
            traceOpeningSnapshot("decode_failed")
            return null
        }
        decoded.prepareToDraw()
        return synchronized(lock) {
            if (readGeneration != mutation) {
                decoded.recycle()
                traceOpeningSnapshot("disk_read_invalidated")
                return@synchronized null
            }
            if (pageFile != savedFile) {
                directory.mkdirs()
                if (pageFile.renameTo(savedFile)) {
                    savedFile.setLastModified(System.currentTimeMillis())
                    trim(directory)
                    traceOpeningSnapshot("disk_migrated")
                }
            }
            (if (savedFile.isFile) savedFile else pageFile).setLastModified(System.currentTimeMillis())
            recent = Entry(bookId, key, decoded)
            traceOpeningSnapshot("disk_hit")
            decoded
        }
    }

    /** Takes ownership of [page] and publishes it before returning to the shelf. */
    internal fun save(bookId: String, key: ReaderOpeningSnapshotKey, page: Bitmap) {
        val entry = Entry(bookId, key, page)
        synchronized(lock) {
            mutation++
            deleting.remove(bookId)
            pending[bookId] = entry
            recent = entry
        }
        traceOpeningSnapshot("save_queued")
        scope.launch {
            var temporary: File? = null
            try {
                page.prepareToDraw()
                // The decoded frame is already available to reopening. Keep PNG encoding off
                // the closing animation and skip pages replaced in the meantime.
                delay(500)
                if (synchronized(lock) { pending[bookId] !== entry }) return@launch
                val target = directory.apply { mkdirs() }
                val file = File.createTempFile("page-", ".tmp", target)
                temporary = file
                DataOutputStream(file.outputStream().buffered()).use { output ->
                    output.writeInt(key.version)
                    output.writeUTF(key.source)
                    output.writeUTF(key.position)
                    output.writeUTF(key.appearance)
                    output.writeUTF(key.viewport)
                    val compressed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        page.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 0, output)
                    } else page.compress(Bitmap.CompressFormat.PNG, 100, output)
                    check(compressed)
                }
                synchronized(lock) {
                    if (pending[bookId] === entry) {
                        val name = "${fileStem(bookId)}.page"
                        check(file.renameTo(File(target, name)))
                        File(legacyDirectory, name).delete()
                        traceOpeningSnapshot("disk_saved")
                        trim(target)
                    }
                }
            } catch (_: Exception) {
                traceOpeningSnapshot("save_failed")
            } finally {
                temporary?.delete()
                synchronized(lock) { if (pending[bookId] === entry) pending.remove(bookId) }
            }
        }
    }

    /** Hidden and deleted books must not leave a readable page behind. */
    fun delete(bookIds: Collection<String>) {
        if (bookIds.isEmpty()) return
        synchronized(lock) {
            mutation++
            if (recent?.bookId?.let(bookIds::contains) == true) recent = null
            bookIds.forEach { id ->
                pending.remove(id)
                deleting.add(id)
            }
        }
        scope.launch {
            synchronized(lock) {
                bookIds.forEach { id ->
                    if (!deleting.remove(id)) return@forEach
                    val stem = fileStem(id)
                    for (location in listOf(directory, legacyDirectory)) {
                        File(location, "$stem.page").delete()
                        File(location, "$stem.png").delete()
                        File(location, "$stem.key").delete()
                    }
                }
            }
        }
    }

    internal fun clear() = synchronized(lock) {
        mutation++
        recent = null
        pending.clear()
        deleting.clear()
        directory.deleteRecursively()
        legacyDirectory.deleteRecursively()
        Unit
    }

    internal fun diskSizeBytes(): Long =
        directory.listFiles()?.sumOf(File::length) ?: 0L

    private fun trim(target: File) {
        val pages = target.listFiles { file ->
            if (file.extension == "png" || file.extension == "key") file.delete()
            file.extension == "page"
        }.orEmpty()
            .sortedByDescending(File::lastModified)
        var total = 0L
        pages.forEachIndexed { index, file ->
            total += file.length()
            if (index >= MAX_PAGES || total > MAX_BYTES) {
                file.delete()
            }
        }
    }

    private fun fileStem(bookId: String): String =
        MessageDigest.getInstance("SHA-1").digest(bookId.toByteArray()).toHexString()

    private companion object {
        const val DIRECTORY_NAME = "reader_opening_pages"
        const val MAX_PAGES = 24
        const val MAX_BYTES = 64L * 1024 * 1024
    }
}
