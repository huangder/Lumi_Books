package com.huangder.lumibooks.util.epub

import android.content.Context
import android.util.Log
import com.huangder.lumibooks.BuildConfig
import com.huangder.lumibooks.util.cache.BookFingerprint
import com.huangder.lumibooks.util.cache.ReaderCacheStore
import com.huangder.lumibooks.util.cache.WeightedLruCache
import org.json.JSONObject

/** A prepared chapter before its resources are bound to a particular WebView session. */
internal class EpubOpeningChapterCache(private val context: Context, private val source: String) {
    data class Document(val bytes: ByteArray, val mediaOnly: Boolean)
    private data class MemoryKey(val directory: String, val generation: Long, val source: String, val chapter: String)

    private val store by lazy { ReaderCacheStore.get(context) }
    private val fingerprint by lazy { BookFingerprint.resolve(context, source) }
    private val generation by lazy { store.currentGeneration() }
    private var lastPersistedChapter: String? = null

    @Synchronized
    fun load(chapter: String): Document? {
        val key = memoryKey(chapter) ?: return null
        memory[key]?.let {
            trace("memory_hit")
            return it
        }
        val file = store.metadataFile(NAMESPACE, fingerprint)
        val data = if (file.length() in 1L..MAX_ENVELOPE_BYTES) store.readMetadata(NAMESPACE, fingerprint) else null
        if (data == null || data.optString("chapter") != chapter) {
            trace("disk_miss")
            return null
        }
        val bytes = data.optString("html").takeIf { it.contains("id=\"lumi-reader-script\"") }
            ?.toByteArray(Charsets.UTF_8)?.takeIf { it.size <= MAX_DOCUMENT_BYTES } ?: return null
        val document = Document(bytes, data.optBoolean("mediaOnly"))
        memory.put(key, document)
        lastPersistedChapter = chapter
        trace("disk_hit")
        return document
    }

    @Synchronized
    fun save(chapter: String, document: Document) {
        if (document.bytes.size > MAX_DOCUMENT_BYTES || lastPersistedChapter == chapter) return
        val key = memoryKey(chapter) ?: return
        memory.put(key, document)
        val data = JSONObject()
            .put("chapter", chapter)
            .put("mediaOnly", document.mediaOnly)
            .put("html", document.bytes.toString(Charsets.UTF_8))
        if (store.writeMetadata(NAMESPACE, fingerprint, data, expectedGeneration = generation)) {
            lastPersistedChapter = chapter
            trace("disk_saved")
        }
    }

    private fun memoryKey(chapter: String): MemoryKey? {
        if (!fingerprint.reliable || generation != store.currentGeneration()) return null
        return MemoryKey(context.cacheDir.absolutePath, generation, fingerprint.key, chapter)
    }

    private fun trace(event: String) {
        if (BuildConfig.DEBUG) Log.d("ReaderOpeningChapter", event)
    }

    companion object {
        // Bump when document transformation, Kindle conversion or the cached payload changes.
        private const val NAMESPACE = "epub_chapter_v1_opening_web"
        const val MAX_DOCUMENT_BYTES = 2 * 1024 * 1024
        private const val MAX_ENVELOPE_BYTES = 13L * 1024 * 1024
        private val memory = WeightedLruCache<MemoryKey, Document>(8L * 1024 * 1024) { it.bytes.size.toLong() }
    }
}
