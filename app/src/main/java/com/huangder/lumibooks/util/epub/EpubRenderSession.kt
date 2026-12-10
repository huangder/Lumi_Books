package com.huangder.lumibooks.util.epub

import com.huangder.lumibooks.replacement.ReplacementProgram
import com.huangder.lumibooks.replacement.ReplacementResult
import com.huangder.lumibooks.replacement.applyReplacementRules

import android.net.Uri
import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import com.huangder.lumibooks.util.performance.ReaderOpenPerformance
import com.huangder.lumibooks.util.ReaderFontFileFormat
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class EpubRenderSession private constructor(
    override val epubPackage: EpubPackage,
    private val zipFile: ZipFile,
    private val replacementProgram: ReplacementProgram
) : EpubResourceProvider, BookRenderSession {
    val sessionToken: String = UUID.randomUUID().toString()
    private data class LogicalChapter(
        val spineIndex: Int,
        val path: String,
        val startAnchor: String? = null,
        val endAnchor: String? = null
    )

    private val logicalChapters: List<LogicalChapter> = buildLogicalChapters()
    private val logicalChapterIndicesByPath: Map<String, List<Int>> =
        logicalChapters.indices.groupBy { index -> logicalChapters[index].path.lowercase() }
    override val chapterCount: Int
        get() = logicalChapters.size
    private val entriesByLowercase: Map<String, ZipEntry> =
        zipFile.entries().asSequence().associateBy { it.name.lowercase() }
    // Some legacy books request logo.png while declaring/providing only logo.jpg.
    // Only a unique, declared raster image in the same directory may repair that typo.
    private val imagePathsByStem by lazy {
        epubPackage.manifest.values.filter { item ->
            item.mediaType.startsWith("image/", ignoreCase = true) &&
                item.fullPath.substringAfterLast('.').lowercase() in RASTER_IMAGE_EXTENSIONS &&
                entriesByLowercase[item.fullPath.lowercase()]?.isDirectory == false
        }.map { it.fullPath }.distinctBy { it.lowercase() }
            .groupBy { it.substringBeforeLast('.').lowercase() }
    }
    private val spineByPath = epubPackage.spine.mapIndexed { index, item ->
        item.manifestItem.fullPath.lowercase() to index
    }.toMap()
    private val readerFontFiles = mutableMapOf<String, File>()
    private val readerFontKeysByPath = mutableMapOf<String, String>()
    private val readerBackgroundFiles = mutableMapOf<String, File>()
    private val readerBackgroundKeysByPath = mutableMapOf<String, String>()
    private val cssIndexByChapterPath = java.util.concurrent.ConcurrentHashMap<String, EpubCssIndex>()
    private val mediaOnlyByChapter = java.util.concurrent.ConcurrentHashMap<Int, Boolean>()
    private val replacementCache = android.util.LruCache<Int, ReplacementResult>(6)
    private val nativeCompilationCache = android.util.LruCache<Int, NativeEpubCompilation>(2)
    // Read without the session lock: WebView configuration asks for it on the main thread
    // while chapter preparation may hold the lock for ZIP and CSS work.
    private val presentationByChapter = java.util.concurrent.ConcurrentHashMap<Int, EpubPagePresentation>()
    private data class CoverReference(val path: String, val fragment: String?)
    private data class CoverMetadata(
        val documents: Set<CoverReference>,
        val images: Set<String>
    )
    private val coverMetadata by lazy { readCoverMetadata() }
    private val missingResourceLog = mutableSetOf<String>()
    private val documentCache = EpubDocumentCache()
    private val preparedOpeningDocuments = com.huangder.lumibooks.util.cache.WeightedLruCache<Int, EpubOpeningChapterCache.Document>(
        5L * 1024 * 1024
    ) { it.bytes.size.toLong() }
    private var openingChapterCache: EpubOpeningChapterCache? = null
    private var openingChapterIndex = -1
    // Images, fonts and styles are requested again by every WebView that loads a chapter;
    // keep their inflated bytes so a repeat request skips the ZIP and the session lock.
    private val resourceCache = EpubDocumentCache(maximumBytes = 24 * 1024 * 1024)
    // Striped by chapter: preparing the next chapter in the background must not hold up
    // the document request of the chapter a WebView is loading right now.
    private val documentPreparationLocks = Array(8) { Any() }
    private fun documentPreparationLock(chapterIndex: Int) =
        documentPreparationLocks[Math.floorMod(chapterIndex, documentPreparationLocks.size)]
    @Volatile private var closed = false

    override val assetLoader: WebViewAssetLoader = WebViewAssetLoader.Builder()
        .setDomain(ASSET_DOMAIN)
        .addPathHandler("/epub/$sessionToken/", WebViewAssetLoader.PathHandler { requestedPath ->
            val resource = logicalChapterIndex(requestedPath)?.let(::readLogicalChapter)
                ?: readSubresource(requestedPath)
                ?: run {
                    logMissingResource(requestedPath)
                    return@PathHandler null
                }
            // Only (X)HTML can carry the reader script; never decode image or font bytes as text.
            val isTransformedDocument = resource.mediaType.contains("html", ignoreCase = true) &&
                resource.bytes.containsReaderScript()
            WebResourceResponse(
                resource.mediaType,
                if (isTransformedDocument) "UTF-8" else null,
                ByteArrayInputStream(resource.bytes)
            ).apply {
                responseHeaders = buildMap {
                    put("Content-Security-Policy", CONTENT_SECURITY_POLICY)
                    put("X-Content-Type-Options", "nosniff")
                    put("Referrer-Policy", "no-referrer")
                    // URLs carry this session's token and the book cannot change underneath
                    // it, so WebView may reuse subresources instead of requesting them again.
                    if (!isTransformedDocument) put("Cache-Control", "private, max-age=86400, immutable")
                }
            }
        })
        .addPathHandler("/reader-font/$sessionToken/", WebViewAssetLoader.PathHandler { requestedPath ->
            openReaderFont(requestedPath)
        })
        .addPathHandler("/reader-background/$sessionToken/", WebViewAssetLoader.PathHandler { requestedPath ->
            openReaderBackground(requestedPath)
        })
        .build()

    @Synchronized
    override fun readerFontUrl(filePath: String?): String? {
        val file = filePath?.takeIf(String::isNotBlank)?.let(::File) ?: return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (!canonical.isFile || canonical.length() <= 0L || canonical.length() > MAX_READER_FONT_BYTES) return null
        val canonicalPath = canonical.path
        val key = readerFontKeysByPath.getOrPut(canonicalPath) {
            val extension = ReaderFontFileFormat.detect(canonical)?.extension ?: "ttf"
            UUID.randomUUID().toString() + "." + extension
        }
        readerFontFiles[key] = canonical
        return "https://$ASSET_DOMAIN/reader-font/$sessionToken/$key"
    }

    @Synchronized
    override fun readerBackgroundUrl(filePath: String?): String? {
        val file = filePath?.takeIf(String::isNotBlank)?.let(::File) ?: return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (!canonical.isFile || canonical.length() <= 0L) return null
        val extension = canonical.extension.lowercase().takeIf { it.isNotBlank() } ?: "jpg"
        val key = readerBackgroundKeysByPath.getOrPut(canonical.path) {
            UUID.randomUUID().toString() + "." + extension
        }
        readerBackgroundFiles[key] = canonical
        return "https://$ASSET_DOMAIN/reader-background/$sessionToken/$key"
    }

    @Synchronized
    private fun openReaderBackground(requestedPath: String): WebResourceResponse? {
        val file = readerBackgroundFiles[requestedPath] ?: return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (canonical != file || !canonical.isFile || canonical.length() <= 0L) return null
        val mimeType = when (canonical.extension.lowercase()) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            else -> "image/jpeg"
        }
        return WebResourceResponse(mimeType, null, FileInputStream(canonical)).apply {
            responseHeaders = mapOf(
                "Cache-Control" to "private, max-age=3600",
                "X-Content-Type-Options" to "nosniff"
            )
        }
    }

    @Synchronized
    private fun openReaderFont(requestedPath: String): WebResourceResponse? {
        val file = readerFontFiles[requestedPath] ?: return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (canonical != file || !canonical.isFile || canonical.length() <= 0L || canonical.length() > MAX_READER_FONT_BYTES) {
            return null
        }
        val mimeType = ReaderFontFileFormat.mimeTypeForExtension(requestedPath.substringAfterLast('.'))
        return WebResourceResponse(mimeType, null, FileInputStream(canonical)).apply {
            responseHeaders = mapOf(
                "Cache-Control" to "private, max-age=3600",
                "X-Content-Type-Options" to "nosniff"
            )
        }
    }

    override fun chapterUrl(chapterIndex: Int, fragment: String?): String {
        check(chapterIndex in logicalChapters.indices) { "Invalid EPUB chapter index: $chapterIndex" }
        return "https://$ASSET_DOMAIN/epub/$sessionToken/${logicalChapterPath(chapterIndex)}" +
            fragment?.takeIf(String::isNotBlank)?.let { "#${Uri.encode(it)}" }.orEmpty()
    }

    override fun chapterHref(chapterIndex: Int): String {
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return ""
        return chapter.path + chapter.startAnchor?.let { "#$it" }.orEmpty()
    }

    override fun renditionLayout(chapterIndex: Int): EpubRenditionLayout =
        logicalChapters.getOrNull(chapterIndex)?.spineIndex
            ?.let { epubPackage.spine.getOrNull(it)?.renditionLayout }
            ?: EpubRenditionLayout.REFLOWABLE

    override fun pagePresentation(chapterIndex: Int): EpubPagePresentation =
        presentationByChapter[chapterIndex] ?: computePagePresentation(chapterIndex)

    /** ZIP reads and cache publication share the session lock, including callers on IO threads. */
    @Synchronized
    private fun computePagePresentation(chapterIndex: Int): EpubPagePresentation {
        presentationByChapter[chapterIndex]?.let { return it }
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return EpubPagePresentation()
        val spineItem = epubPackage.spine[chapter.spineIndex]
        if (closed) return EpubPagePresentation(renditionLayout = spineItem.renditionLayout)
        val resource = readRawChapter(chapter.path)
        val source = resource?.bytes?.toString(Charsets.UTF_8).orEmpty()
        val document = Jsoup.parse(source, "", Parser.xmlParser())
        val viewport = EpubPresentationMetadata.viewport(document)
        val properties = spineItem.properties + spineItem.manifestItem.properties
        val spread = properties.asSequence()
            .filter { it.startsWith("rendition:spread-") }
            .mapNotNull { EpubRenditionSpread.fromMetadata(it.removePrefix("rendition:spread-")) }
            .firstOrNull()
            ?: EpubRenditionSpread.fromMetadata(epubPackage.renditionSpread)
            ?: EpubRenditionSpread.AUTO
        val side = when {
            "rendition:page-spread-center" in properties || "page-spread-center" in properties -> EpubPageSide.CENTER
            "page-spread-left" in properties || "rendition:page-spread-left" in properties -> EpubPageSide.LEFT
            "page-spread-right" in properties || "rendition:page-spread-right" in properties -> EpubPageSide.RIGHT
            else -> null
        }
        return EpubPagePresentation(
            renditionLayout = spineItem.renditionLayout,
            preferredSide = side,
            renditionSpread = spread,
            isCover = isDeclaredCover(chapterIndex, chapter, source, document),
            viewportWidth = viewport?.first,
            viewportHeight = viewport?.second,
            duokanPage = EpubDuokanPage.fromProperties(properties)
        ).also { if (!closed) presentationByChapter[chapterIndex] = it }
    }

    private fun readCoverMetadata(): CoverMetadata {
        val documents = linkedSetOf<CoverReference>()
        val images = linkedSetOf<String>()
        fun addItem(item: EpubManifestItem?) {
            if (item == null) return
            if (item.mediaType.startsWith("image/", ignoreCase = true)) images += item.fullPath.lowercase()
            else documents += CoverReference(item.fullPath.lowercase(), null)
        }
        fun reference(basePath: String, href: String) {
            if (href.isBlank()) return
            val resolved = EpubPathResolver.resolve(basePath, href) ?: return
            val root = EpubPathResolver.normalize(href.substringBefore('#'))
            val item = epubPackage.manifest.values.firstOrNull { it.fullPath.equals(resolved, true) }
                ?: epubPackage.manifest.values.firstOrNull { it.fullPath.equals(root, true) }
            val path = item?.fullPath ?: resolved
            if (item?.mediaType?.startsWith("image/", ignoreCase = true) == true) images += path.lowercase()
            else documents += CoverReference(path.lowercase(), EpubPathResolver.fragment(href))
        }
        epubPackage.manifest.values.filter { "cover-image" in it.properties }.forEach(::addItem)
        readRawChapter(epubPackage.opfPath)?.let { resource ->
            val opf = Jsoup.parse(resource.bytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
            opf.select("metadata meta").filter { it.attr("name").equals("cover", true) }
                .forEach { addItem(epubPackage.manifest[it.attr("content")]) }
            opf.select("guide reference").filter { EpubPresentationMetadata.hasToken(it.attr("type"), "cover") }
                .forEach { reference(epubPackage.opfPath, it.attr("href")) }
        }
        epubPackage.manifest.values.filter { "nav" in it.properties }.forEach { item ->
            val bytes = readRawChapter(item.fullPath)?.bytes ?: return@forEach
            val nav = Jsoup.parse(bytes.toString(Charsets.UTF_8), "", Parser.xmlParser())
            nav.select("a[href]").filter {
                EpubPresentationMetadata.hasToken(it.attr("epub:type"), "cover") ||
                    EpubPresentationMetadata.hasToken(it.attr("type"), "cover") ||
                    EpubPresentationMetadata.hasToken(it.attr("role"), "doc-cover")
            }.forEach { reference(item.fullPath, it.attr("href")) }
        }
        return CoverMetadata(documents, images)
    }

    private fun isDeclaredCover(
        chapterIndex: Int,
        chapter: LogicalChapter,
        source: String,
        physicalDocument: Document
    ): Boolean {
        val metadata = coverMetadata
        if (chapter.path.lowercase() in metadata.images) return true
        val document = if (chapter.startAnchor == null) physicalDocument else
            Jsoup.parse(sliceEpubLogicalChapter(source, chapter.startAnchor, chapter.endAnchor), "", Parser.xmlParser())
        if (metadata.documents.any { reference ->
                reference.path == chapter.path.lowercase() && when {
                    reference.fragment != null -> document.getElementById(reference.fragment) != null
                    else -> logicalChapterIndicesByPath[reference.path]?.firstOrNull() == chapterIndex
                }
            }) return true
        if (document.getAllElements().any {
                it.normalName() !in setOf("a", "link", "nav") &&
                    (EpubPresentationMetadata.hasToken(it.attr("epub:type"), "cover") ||
                        EpubPresentationMetadata.hasToken(it.attr("role"), "doc-cover"))
            }) return true
        return metadata.images.isNotEmpty() && document.select("img[src], image[href], image[xlink:href], object[data]")
            .any { element ->
                val reference = element.attr("src").ifBlank { element.attr("href") }
                    .ifBlank { element.attr("xlink:href") }.ifBlank { element.attr("data") }
                EpubPathResolver.resolve(chapter.path, reference)?.lowercase() in metadata.images
            }
    }

    override fun isMediaOnlyPage(chapterIndex: Int): Boolean =
        mediaOnlyByChapter.getOrPut(chapterIndex) {
            readLogicalSource(chapterIndex)?.let(EpubDocumentTransformer::isMediaOnlyPage) == true
        }

    internal fun hasLeadingProgressCover(): Boolean =
        chapterCount > 1 && epubPackage.renditionLayout == EpubRenditionLayout.REFLOWABLE &&
            pagePresentation(0).isCover && isMediaOnlyPage(0)

    override fun pageProgressionDirection(chapterIndex: Int): EpubPageProgressionDirection =
        epubPackage.pageProgressionDirection

    override fun searchText(chapterIndex: Int): String {
        if (replacementProgram.active) replacementResult(chapterIndex)?.let { return it.display }
        val resource = readLogicalSource(chapterIndex) ?: return ""
        return EpubDocumentTransformer.extractSearchText(resource)
    }

    override fun imageTextOffsets(chapterIndex: Int): List<Int> =
        readLogicalSource(chapterIndex)?.let { EpubDocumentTransformer.imageTextOffsets(replaceBody(chapterIndex, it)) }.orEmpty()

    override fun chapterIndexForUrl(url: String): Int? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        if (uri.host != ASSET_DOMAIN) return null
        val prefix = "/epub/$sessionToken/"
        val encodedPath = uri.encodedPath?.takeIf { it.startsWith(prefix) }?.removePrefix(prefix) ?: return null
        logicalChapterIndex(encodedPath)?.let { return it }
        val path = EpubPathResolver.normalize(Uri.decode(encodedPath)) ?: return null
        val candidates = logicalChapterIndicesByPath[path.lowercase()].orEmpty()
        val fragment = uri.fragment
        if (fragment != null) {
            candidates.firstOrNull {
                logicalChapters[it].startAnchor.equals(fragment, ignoreCase = true)
            }?.let { return it }
        }
        return candidates.firstOrNull()
    }

    /** Converts an image source from a chapter's original HTML into this session's safe asset URL. */
    override fun imageUrl(sourceChapterIndex: Int, source: String): String? {
        if (source.startsWith("data:", ignoreCase = true)) return source
        val uri = runCatching { Uri.parse(source) }.getOrNull() ?: return null
        if (uri.scheme == "https" && uri.host == ASSET_DOMAIN && uri.port == -1) return source
        if (!uri.scheme.isNullOrBlank() || source.startsWith("//")) return null
        val chapterPath = logicalChapters.getOrNull(sourceChapterIndex)?.path ?: return null
        val imagePath = EpubPathResolver.resolve(chapterPath, source) ?: return null
        val resource = read(imagePath) ?: return null
        if (!resource.mediaType.startsWith("image/", ignoreCase = true)) return null
        val encodedPath = imagePath.split('/').joinToString("/") { Uri.encode(it) }
        return "https://$ASSET_DOMAIN/epub/$sessionToken/$encodedPath"
    }

    /** Resolves a WebView image URL back to the original EPUB resource for preview/export. */
    @Synchronized
    override fun readImageUrl(url: String): EpubResource? {
        if (url.startsWith("data:", ignoreCase = true)) {
            val comma = url.indexOf(',')
            if (comma <= 5) return null
            val metadata = url.substring(5, comma)
            val mediaType = metadata.substringBefore(';').ifBlank { "image/png" }
            if (!mediaType.startsWith("image/", ignoreCase = true)) return null
            val payload = url.substring(comma + 1)
            val bytes = runCatching {
                if (metadata.split(';').any { it.equals("base64", ignoreCase = true) }) {
                    android.util.Base64.decode(payload, android.util.Base64.DEFAULT)
                } else {
                    Uri.decode(payload).toByteArray(Charsets.UTF_8)
                }
            }.getOrNull() ?: return null
            if (bytes.isEmpty() || bytes.size > MAX_RESOURCE_BYTES) return null
            return EpubResource("embedded-image", mediaType, bytes)
        }

        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host != ASSET_DOMAIN || uri.port != -1) return null
        val prefix = "/epub/$sessionToken/"
        val encodedPath = uri.encodedPath
            ?.takeIf { it.startsWith(prefix) }
            ?.removePrefix(prefix)
            ?: return null
        val normalized = EpubPathResolver.normalize(Uri.decode(encodedPath)) ?: return null
        val resource = read(normalized) ?: return null
        return resource.takeIf { it.mediaType.startsWith("image/", ignoreCase = true) }
    }

    override fun resolveInternalLink(sourceChapterIndex: Int, href: String): Pair<Int, String?>? {
        val uri = runCatching { Uri.parse(href) }.getOrNull()
        if (uri != null && uri.host == ASSET_DOMAIN) {
            val index = chapterIndexForUrl(href) ?: return null
            val fragment = uri.fragment
            val logicalIndex = fragment?.let {
                logicalChapterIndicesByPath[logicalChapters[index].path.lowercase()]
                    .orEmpty()
                    .firstOrNull { candidate ->
                        logicalChapters[candidate].startAnchor.equals(it, ignoreCase = true)
                    }
            } ?: index
            return logicalIndex to fragment
        }
        if (uri != null && !uri.scheme.isNullOrBlank()) return null
        val sourcePath = logicalChapters.getOrNull(sourceChapterIndex)?.path ?: return null
        val targetPath = EpubPathResolver.resolve(sourcePath, href) ?: return null
        val fragment = EpubPathResolver.fragment(href)
        val candidates = logicalChapterIndicesByPath[targetPath.lowercase()].orEmpty()
        val targetIndex = fragment?.let { anchor ->
            candidates.firstOrNull { logicalChapters[it].startAnchor.equals(anchor, ignoreCase = true) }
        } ?: candidates.firstOrNull()
        return targetIndex?.let { it to fragment }
    }

    @Synchronized
    override fun read(path: String): EpubResource? {
        val normalized = EpubPathResolver.normalize(path) ?: return null
        if (logicalChapterIndex(normalized) != null) return null
        return readPhysical(normalized)
    }

    /** [read] with an in-memory copy of non-document resources; hits skip the session lock. */
    private fun readSubresource(path: String): EpubResource? {
        val key = EpubPathResolver.normalize(path) ?: return null
        resourceCache[key]?.let { return it }
        val resource = read(path) ?: return null
        if (closed || resource.mediaType.contains("html", ignoreCase = true)) return resource
        return resourceCache.put(key, resource)
    }

    /** 书籍里引用了但压缩包中没有的资源记一条日志，方便区分「书本身缺图」和「没画出来」。 */
    @Synchronized
    private fun logMissingResource(requestedPath: String) {
        val key = requestedPath.lowercase()
        if (missingResourceLog.size >= MAX_MISSING_RESOURCE_LOGS) return
        if (!missingResourceLog.add(key)) return
        android.util.Log.w(TAG, "epub resource missing in package: $requestedPath")
    }

    @Synchronized
    private fun readPhysical(normalized: String): EpubResource? {
        if (closed) return null
        val exact = zipFile.getEntry(normalized) ?: entriesByLowercase[normalized.lowercase()]
        val repairedPath = if (exact == null &&
            normalized.substringAfterLast('.').lowercase() in RASTER_IMAGE_EXTENSIONS) {
            imagePathsByStem[normalized.substringBeforeLast('.').lowercase()]?.singleOrNull()
        } else null
        val entry = exact ?: repairedPath?.let { entriesByLowercase[it.lowercase()] } ?: return null
        if (entry.isDirectory) return null
        val bytes = runCatching {
            zipFile.getInputStream(entry).use { input -> input.readBytes(MAX_RESOURCE_BYTES) }
        }.getOrNull() ?: return null
        val resourcePath = repairedPath ?: normalized
        val item = epubPackage.manifestByPath[resourcePath]
        val mediaType = item?.mediaType?.ifBlank { null } ?: EpubMimeTypes.fromPath(resourcePath)
        val resource = EpubResource(resourcePath, mediaType, bytes)
        val spineItem = epubPackage.spine.firstOrNull {
            it.manifestItem.fullPath.equals(normalized, ignoreCase = true)
        }
        return if (spineItem != null && (mediaType.contains("html") || mediaType.contains("xhtml"))) {
            resource.copy(
                bytes = EpubDocumentTransformer.transform(
                    resource = resource,
                    layout = spineItem.renditionLayout,
                    isCoverCandidate = spineByPath[normalized.lowercase()] == 0,
                    cssIndex = cssIndexFor(normalized, bytes),
                    duokanPage = EpubDuokanPage.fromProperties(spineItem.properties + spineItem.manifestItem.properties)
                )
            )
        } else resource
    }

    private fun buildLogicalChapters(): List<LogicalChapter> = buildList {
        val navigationByPath = epubPackage.navigation.mapNotNull { item ->
            val path = EpubPathResolver.normalize(item.href.substringBefore('#')) ?: return@mapNotNull null
            val anchor = EpubPathResolver.fragment(item.href)
            Triple(path.lowercase(), item, anchor)
        }.groupBy { it.first }

        epubPackage.spine.forEachIndexed { spineIndex, spineItem ->
            val path = spineItem.manifestItem.fullPath
            val anchoredItems = navigationByPath[path.lowercase()].orEmpty()
                .filter { it.third != null }
                .distinctBy { it.third?.lowercase() }
            if (anchoredItems.size < 2) {
                add(LogicalChapter(spineIndex = spineIndex, path = path))
            } else {
                anchoredItems.forEachIndexed { index, (_, _, anchor) ->
                    add(
                        LogicalChapter(
                            spineIndex = spineIndex,
                            path = path,
                            startAnchor = anchor,
                            endAnchor = anchoredItems.getOrNull(index + 1)?.third
                        )
                    )
                }
            }
        }
    }

    private fun logicalChapterPath(chapterIndex: Int): String =
        "logical/$chapterIndex.xhtml"

    private fun logicalChapterIndex(path: String): Int? {
        val prefix = "logical/"
        if (!path.startsWith(prefix) || !path.endsWith(".xhtml")) return null
        return path.removePrefix(prefix).removeSuffix(".xhtml").toIntOrNull()
            ?.takeIf { it in logicalChapters.indices }
    }

    /** Raw logical DOM and ordered local styles for the optional native CSS reader. */
    internal fun nativeChapterSource(chapterIndex: Int): NativeEpubSource? = synchronized(documentPreparationLock(chapterIndex)) {
        if (closed) return@synchronized null
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return@synchronized null
        val resource = readLogicalSource(chapterIndex)?.let { replaceBody(chapterIndex, it) } ?: return@synchronized null
        val dom = org.jsoup.Jsoup.parse(resource.bytes.toString(Charsets.UTF_8))
        val sheets = mutableListOf<Pair<String, String>>()
        var failure: String? = null
        var totalCssBytes = 0
        fun load(path: String, chain: Set<String>) {
            if (path in chain || chain.size >= 8 || sheets.size >= 64) { failure = "CSS import limit"; return }
            val css = synchronized(this) { if (closed) null else readStyleSheet(path) }
            if (css == null) return
            totalCssBytes += css.length
            if (totalCssBytes > 1024 * 1024) { failure = "CSS size limit"; return }
            EpubCssIndex.imports(css).forEach { reference ->
                EpubPathResolver.resolve(path, reference)?.let { load(it, chain + path) }
                    ?: run { failure = "external stylesheet" }
            }
            // Import media queries are not flattened into unconditional styles.
            if (Regex("@import[^;]+\\)\\s+[^;\\s][^;]*;", RegexOption.IGNORE_CASE).containsMatchIn(css)) failure = "conditional import"
            sheets += path to css.replace(Regex("@import\\s+[^;]+;", RegexOption.IGNORE_CASE), "")
        }
        dom.select("head link, head style").forEach { element ->
            if (element.attr("media").isNotBlank() && element.attr("media") !in setOf("all", "screen")) failure = "conditional stylesheet"
            if (element.normalName() == "style") sheets += resource.path to element.data()
            else if (element.attr("rel").split(' ').any { it.equals("stylesheet", true) }) {
                val path = EpubPathResolver.resolve(resource.path, element.attr("href"))
                if (path == null) failure = "external stylesheet" else load(path, emptySet())
            }
        }
        NativeEpubSource(chapterHref(chapterIndex), resource, sheets,
            epubPackage.spine[chapter.spineIndex].renditionLayout, failure,
            EpubDuokanPage.fromProperties(epubPackage.spine[chapter.spineIndex].let {
                it.properties + it.manifestItem.properties
            }))
    }

    internal fun compileNativeChapter(chapterIndex: Int): NativeEpubCompilation? {
        if (closed) return null
        nativeCompilationCache.get(chapterIndex)?.let { return it }
        val source = nativeChapterSource(chapterIndex) ?: return null
        val result = NativeEpubCompiler.compile(source, ::nativeResource)
        synchronized(this) { if (!closed) nativeCompilationCache.put(chapterIndex, result) }
        return result
    }

    internal fun nativeResource(path: String): EpubResource? {
        val normalized = EpubPathResolver.normalize(path) ?: return null
        val key = "native:$normalized"
        resourceCache[key]?.let { return it }
        val resource = readRawChapter(normalized) ?: return null
        if (!closed) resourceCache.put(key, resource)
        return resource
    }
    internal fun nativeImageUrl(path: String): String = physicalChapterUrl(path)

    private fun readLogicalSource(chapterIndex: Int): EpubResource? {
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return null
        val spineItem = epubPackage.spine.getOrNull(chapter.spineIndex) ?: return null
        val raw = readRawChapter(chapter.path) ?: return null
        // Generated Markdown is a single, already sanitized document. Comic annotation would
        // parse and serialize its entire DOM again and introduce locator-changing whitespace.
        if (chapter.startAnchor == null && raw.bytes.take(4096).toByteArray().toString(Charsets.UTF_8)
                .contains("<body data-lumi-markdown=\"true\">")) return raw
        val sliced = sliceEpubLogicalChapter(
            EpubComicIndexer.annotate(epubPackage, chapter.path, chapterIndex, raw.bytes), chapter.startAnchor, chapter.endAnchor
        )
        return raw.copy(
            bytes = sliced.toByteArray(Charsets.UTF_8),
            mediaType = spineItem.manifestItem.mediaType
        )
    }

    internal fun replacementResult(
        chapterIndex: Int,
        program: ReplacementProgram = replacementProgram,
        previewRule: String? = null
    ): ReplacementResult? {
        if (renditionLayout(chapterIndex) != EpubRenditionLayout.REFLOWABLE) return null
        val cacheable = program === replacementProgram && previewRule == null
        if (cacheable) replacementCache.get(chapterIndex)?.let { return it }
        val source = readLogicalSource(chapterIndex) ?: return null
        return replacementDocument(source).applyReplacementRules(program, previewRule).also {
            if (cacheable) replacementCache.put(chapterIndex, it)
        }
    }

    private fun replacementDocument(source: EpubResource) =
        EpubDocumentTransformer.parseAndSanitize(source.bytes, source.path)

    private fun replaceBody(chapterIndex: Int, source: EpubResource): EpubResource {
        if (!replacementProgram.active || renditionLayout(chapterIndex) != EpubRenditionLayout.REFLOWABLE) return source
        val document = replacementDocument(source)
        val result = document.applyReplacementRules(replacementProgram)
        replacementCache.put(chapterIndex, result)
        if (!result.offsets.changed) return source
        document.body().attr("data-lumi-replacement", "")
        return source.copy(bytes = document.outerHtml().toByteArray(Charsets.UTF_8))
    }

    internal fun prepareWebChapter(chapterIndex: Int) {
        // The WebView asks for the presentation on the main thread when it configures the
        // chapter; resolve it here, off the main thread, while the chapter is being prepared.
        if (readLogicalChapter(chapterIndex) != null) pagePresentation(chapterIndex)
    }

    internal fun configureOpeningWebChapter(context: android.content.Context, source: String, chapterIndex: Int) {
        if (replacementProgram.active) return
        openingChapterIndex = chapterIndex
        openingChapterCache = EpubOpeningChapterCache(context.applicationContext, source)
    }

    internal fun keepOpeningWebChapter(chapterIndex: Int) {
        val cache = openingChapterCache ?: return
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return
        val candidate = preparedOpeningDocuments[chapterIndex] ?: return
        cache.save(chapter.openingCacheKey(), candidate)
    }

    private fun LogicalChapter.openingCacheKey(): String =
        listOf(path, spineIndex, startAnchor, endAnchor).joinToString("\u0001")

    internal fun prepareOpeningWebChapter(chapterIndex: Int) {
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return
        val sourceSize = synchronized(this) {
            if (closed) return
            (zipFile.getEntry(chapter.path) ?: entriesByLowercase[chapter.path.lowercase()])?.size
        } ?: return
        // Keep speculative work bounded when a book stores its entire text in a single entry.
        if (sourceSize in 1L..MAX_OPENING_PREFETCH_SOURCE_BYTES) prepareWebChapter(chapterIndex)
    }

    private fun readLogicalChapter(chapterIndex: Int): EpubResource? = synchronized(documentPreparationLock(chapterIndex)) {
        if (closed) return@synchronized null
        val cacheKey = "logical:$chapterIndex"
        documentCache[cacheKey]?.let { return@synchronized it }
        val chapter = logicalChapters.getOrNull(chapterIndex) ?: return@synchronized null
        val spineItem = epubPackage.spine.getOrNull(chapter.spineIndex) ?: return@synchronized null
        val openingCache = openingChapterCache
        if (chapterIndex == openingChapterIndex && openingCache != null) {
            val prepared = runCatching { openingCache.load(chapter.openingCacheKey()) }.getOrNull()
            if (prepared != null) {
                return@synchronized publishWebChapter(chapterIndex, cacheKey, chapter,
                    spineItem.manifestItem.mediaType, prepared)
            }
        }
        ReaderOpenPerformance.trace("reader_epub_transform_document") {
            val original = readLogicalSource(chapterIndex) ?: return@trace null
            val source = replaceBody(chapterIndex, original)
            val mediaOnly = mediaOnlyByChapter[chapterIndex] ?: EpubDocumentTransformer.isMediaOnlyPage(original)
            val cssIndex = cssIndexFor(chapter.path, source.bytes)
            val transformed = EpubDocumentTransformer.transform(
                resource = source,
                layout = spineItem.renditionLayout,
                isCoverCandidate = chapterIndex == 0,
                cssIndex = cssIndex,
                duokanPage = EpubDuokanPage.fromProperties(spineItem.properties + spineItem.manifestItem.properties)
            )
            publishWebChapter(chapterIndex, cacheKey, chapter, source.mediaType,
                EpubOpeningChapterCache.Document(transformed, mediaOnly))
        }
    }

    private fun publishWebChapter(
        chapterIndex: Int,
        cacheKey: String,
        chapter: LogicalChapter,
        mediaType: String,
        prepared: EpubOpeningChapterCache.Document
    ): EpubResource? {
        val document = EpubResource(chapter.path, mediaType, prepared.bytes.withBaseHref(physicalChapterUrl(chapter.path)))
        // Closing never waits for conversion; publish only while the ZIP session is still live.
        return synchronized(this) {
            if (closed) return@synchronized null
            if (openingChapterCache != null && prepared.bytes.size <= EpubOpeningChapterCache.MAX_DOCUMENT_BYTES) {
                preparedOpeningDocuments.put(chapterIndex, prepared)
            }
            mediaOnlyByChapter.putIfAbsent(chapterIndex, prepared.mediaOnly)
            documentCache.put(cacheKey, document)
        }
    }

    @Synchronized
    private fun readRawChapter(path: String): EpubResource? {
        if (closed) return null
        val normalized = EpubPathResolver.normalize(path) ?: return null
        val entry = zipFile.getEntry(normalized) ?: entriesByLowercase[normalized.lowercase()] ?: return null
        if (entry.isDirectory) return null
        val bytes = runCatching {
            zipFile.getInputStream(entry).use { input -> input.readBytes(MAX_RESOURCE_BYTES) }
        }.getOrNull() ?: return null
        val item = epubPackage.manifestByPath[normalized]
        return EpubResource(
            normalized,
            item?.mediaType?.ifBlank { null } ?: EpubMimeTypes.fromPath(normalized),
            bytes
        )
    }

    private fun physicalChapterUrl(path: String): String {
        val encodedPath = path.split('/').joinToString("/") { Uri.encode(it) }
        return "https://$ASSET_DOMAIN/epub/$sessionToken/$encodedPath"
    }

    /**
     * 章节实际引用的样式表规则索引（含一层 `@import`）。
     *
     * 原排版用它判断「发布方显式声明铺满宽的图片」，因此必须在转换阶段就能拿到规则，
     * 不能在 WebView 里再读一遍 CSS。解析结果按章节路径缓存。
     */
    private fun cssIndexFor(chapterPath: String, chapterBytes: ByteArray): EpubCssIndex {
        val cacheKey = chapterPath.lowercase()
        cssIndexByChapterPath[cacheKey]?.let { return it }
        val linkedPaths = linkedStyleSheetPaths(chapterPath, String(chapterBytes, Charsets.UTF_8))
        // Only the ZIP reads need the session lock. Parsing runs outside it so main-thread
        // callers of the session are not held up by a neighbouring chapter's stylesheets.
        val styleSheets = synchronized(this) {
            if (closed) return EpubCssIndex.parse(emptyList())
            val sheets = mutableListOf<Pair<String, String>>()
            linkedPaths.forEach sheetLoop@{ cssPath ->
                val css = readStyleSheet(cssPath) ?: return@sheetLoop
                // @import 的规则排在导入它的样式表之前（CSS 语义），因此先收集再追加。
                EpubCssIndex.imports(css).forEach importLoop@{ imported ->
                    val importedPath = EpubPathResolver.resolve(cssPath, imported) ?: return@importLoop
                    readStyleSheet(importedPath)?.let { sheets += importedPath to it }
                }
                sheets += cssPath to css
            }
            sheets
        }
        val index = EpubCssIndex.parse(styleSheets)
        if (closed) return index
        return cssIndexByChapterPath.putIfAbsent(cacheKey, index) ?: index
    }

    private fun linkedStyleSheetPaths(chapterPath: String, html: String): List<String> {
        if (!html.contains("stylesheet", ignoreCase = true)) return emptyList()
        return LINK_TAG_REGEX.findAll(html)
            .filter { it.value.contains("stylesheet", ignoreCase = true) }
            .mapNotNull { tag -> HREF_REGEX.find(tag.value)?.groupValues?.get(1)?.trim() }
            .filter { reference ->
                reference.isNotEmpty() &&
                    !reference.startsWith("data:", ignoreCase = true) &&
                    !reference.startsWith("http://", ignoreCase = true) &&
                    !reference.startsWith("https://", ignoreCase = true)
            }
            .mapNotNull { reference -> EpubPathResolver.resolve(chapterPath, reference) }
            .distinct()
            .toList()
    }

    private fun readStyleSheet(path: String): String? {
        val normalized = EpubPathResolver.normalize(path) ?: return null
        val entry = zipFile.getEntry(normalized) ?: entriesByLowercase[normalized.lowercase()] ?: return null
        if (entry.isDirectory) return null
        val bytes = runCatching {
            zipFile.getInputStream(entry).use { input -> input.readBytes(MAX_RESOURCE_BYTES) }
        }.getOrNull() ?: return null
        return String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
    }

    private fun ByteArray.withBaseHref(baseUrl: String): ByteArray {
        val html = String(this, Charsets.UTF_8)
        val head = Regex("<head\\b[^>]*>", RegexOption.IGNORE_CASE).find(html)
            ?: return this
        val insertion = "<base href=\"$baseUrl\" />"
        return (html.substring(0, head.range.last + 1) + insertion +
            html.substring(head.range.last + 1)).toByteArray(Charsets.UTF_8)
    }

    private fun ByteArray.containsReaderScript(): Boolean =
        String(this, Charsets.UTF_8).contains("id=\"lumi-reader-script\"")

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        documentCache.clear()
        preparedOpeningDocuments.clear()
        replacementCache.evictAll()
        nativeCompilationCache.evictAll()
        resourceCache.clear()
        mediaOnlyByChapter.clear()
        presentationByChapter.clear()
        missingResourceLog.clear()
        cssIndexByChapterPath.clear()
        readerBackgroundFiles.clear()
        readerBackgroundKeysByPath.clear()
        readerFontFiles.clear()
        readerFontKeysByPath.clear()
        zipFile.close()
    }

    companion object {
        private val RASTER_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "avif")
        const val ASSET_DOMAIN = BookRenderSession.ASSET_DOMAIN
        private const val TAG = "EpubRenderSession"
        private const val MAX_MISSING_RESOURCE_LOGS = 20
        private const val MAX_RESOURCE_BYTES = 64 * 1024 * 1024
        private const val MAX_OPENING_PREFETCH_SOURCE_BYTES = 1024L * 1024L
        private const val MAX_READER_FONT_BYTES = 64L * 1024L * 1024L
        private val LINK_TAG_REGEX = Regex("""<link\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val HREF_REGEX = Regex("""href\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private const val CONTENT_SECURITY_POLICY =
            "default-src 'none'; style-src 'self' 'unsafe-inline'; font-src 'self' data:; " +
                "img-src 'self' data: blob:; media-src 'self' data: blob:; " +
                "script-src 'unsafe-inline'; connect-src 'self'; frame-src 'none'; object-src 'none'"

        fun open(filePath: String, parsedPackage: EpubPackage? = null): EpubRenderSession {
            return open(filePath, parsedPackage, ReplacementProgram.Empty)
        }

        internal fun open(filePath: String, parsedPackage: EpubPackage?, program: ReplacementProgram): EpubRenderSession {
            val epubPackage = parsedPackage ?: EpubPackageReader.read(filePath)
            return EpubRenderSession(epubPackage, ZipFile(filePath), program)
        }
    }
}

internal object EpubPresentationMetadata {
    fun hasToken(value: String, token: String): Boolean =
        value.split(Regex("\\s+")).any { it.equals(token, ignoreCase = true) }

    fun viewport(document: Document): Pair<Float, Float>? {
        document.select("meta[name]").filter { it.attr("name").equals("viewport", true) }
            .forEach { meta ->
                val values = VIEWPORT_DIMENSION.findAll(meta.attr("content")).associate { match ->
                    match.groupValues[1].lowercase() to positiveDimension(match.groupValues[2])
                }
                val width = values["width"]
                val height = values["height"]
                if (width != null && height != null) return width to height
            }
        // Only a standalone SVG or the chapter body's sole SVG describes the page.
        // An icon embedded in a text chapter is not a design viewport.
        val body = document.selectFirst("body")
        val svg = if (body == null) document.children().firstOrNull { it.normalName() == "svg" }
            else body.select("svg").singleOrNull()?.takeIf {
                body.clone().also { copy -> copy.select("svg").remove() }.text().isBlank() &&
                    body.select("img, video, audio, object, iframe, canvas").isEmpty()
            }
        if (svg != null) {
            val viewBox = svg.attributes().asList().firstOrNull { it.key.equals("viewBox", true) }?.value
                ?.trim()?.split(Regex("[\\s,]+"))?.map { it.toFloatOrNull() }
            if (viewBox?.size == 4 && viewBox.all { it != null && it.isFinite() }) {
                val width = viewBox[2]?.takeIf { it > 0f }
                val height = viewBox[3]?.takeIf { it > 0f }
                if (width != null && height != null) return width to height
            }
            val width = positiveDimension(svg.attr("width"))
            val height = positiveDimension(svg.attr("height"))
            if (width != null && height != null) return width to height
        }
        return null
    }

    private fun positiveDimension(value: String): Float? = value.trim()
        .let { if (it.endsWith("px", ignoreCase = true)) it.dropLast(2) else it }
        .toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }

    private val VIEWPORT_DIMENSION = Regex(
        """(?:^|[,;\s])(width|height)\s*=\s*([+]?(?:\d+(?:\.\d*)?|\.\d+)(?:px)?)(?=\s*(?:[,;]|$|(?:width|height)\s*=))""",
        RegexOption.IGNORE_CASE
    )
}

private fun java.io.InputStream.readBytes(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        total += count
        require(total <= limit) { "EPUB resource exceeds the safety limit" }
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
