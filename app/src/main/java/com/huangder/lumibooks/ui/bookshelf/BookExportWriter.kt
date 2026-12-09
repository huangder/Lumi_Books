package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.data.remote.RemoteBookFiles
import com.huangder.lumibooks.domain.model.BookFormat
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

internal fun bookExportFileName(
    format: BookFormat,
    title: String,
    storedName: String?,
    originalName: String?
): String {
    val storedExtension = storedName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
    val extension = when {
        storedExtension != null && BookFormat.fromExtension(storedExtension) == format -> storedExtension
        format == BookFormat.MARKDOWN -> "md"
        else -> format.name.lowercase(Locale.ROOT)
    }
    val base = sequenceOf(originalName, storedName)
        .filterNotNull()
        .firstOrNull { it.substringAfterLast('.', "").equals(extension, ignoreCase = true) }
        ?.substringBeforeLast('.') ?: title
    val safeBase = RemoteBookFiles.sanitizeFileName(base) ?: "book"
    // Leave space for the extension and a duplicate-name suffix on filesystems with a byte limit.
    val end = safeBase.offsetByCodePoints(0, minOf(56, safeBase.codePointCount(0, safeBase.length)))
    return "${safeBase.substring(0, end).trimEnd(' ', '.')}.$extension"
}

internal data class BookExportFile(
    val name: String,
    val location: String,
    val hasMarkdownAssets: Boolean = false
)

internal suspend fun writeBookExport(
    files: List<BookExportFile>,
    output: OutputStream,
    openBook: (String) -> InputStream,
    markdownAssets: (String) -> Map<String, File>
) {
    val single = files.singleOrNull()
    if (single != null && !single.hasMarkdownAssets) {
        openBook(single.location).use { it.copyForExport(output) }
        return
    }

    ZipOutputStream(output).use { zip ->
        val names = mutableSetOf<String>()
        for (file in files) {
            val folder = if (file.hasMarkdownAssets && single == null) {
                val name = uniqueExportName(file.name.substringBeforeLast('.'), names)
                "$name/"
            } else ""
            val name = if (file.hasMarkdownAssets) file.name else uniqueExportName(file.name, names)
            zip.writeBookEntry(folder + name) { openBook(file.location) }
            if (file.hasMarkdownAssets) {
                for ((path, asset) in markdownAssets(file.location)) {
                    zip.writeBookEntry(folder + path) { asset.inputStream() }
                }
            }
        }
    }
}

private fun uniqueExportName(name: String, used: MutableSet<String>): String {
    val base = name.substringBeforeLast('.')
    val extension = name.substring(base.length)
    return generateSequence(1) { it + 1 }
        .map { if (it == 1) name else "$base ($it)$extension" }
        .first { used.add(it.lowercase(Locale.ROOT)) }
}

private suspend fun ZipOutputStream.writeBookEntry(name: String, open: () -> InputStream) {
    open().use { input ->
        putNextEntry(ZipEntry(name))
        input.copyForExport(this)
        closeEntry()
    }
}

private suspend fun InputStream.copyForExport(output: OutputStream) {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        coroutineContext.ensureActive()
        val count = read(buffer)
        if (count < 0) break
        output.write(buffer, 0, count)
    }
}
