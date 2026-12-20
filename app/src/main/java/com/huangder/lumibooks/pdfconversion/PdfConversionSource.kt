package com.huangder.lumibooks.pdfconversion

import android.content.Context
import com.huangder.lumibooks.mineru.MineruApiException
import com.huangder.lumibooks.util.BookFileAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

// Reopen the authorized document for each conversion. Validation and upload must
// see the same bytes, even if the provider changes the document during the job.
internal suspend fun <T> withPdfSource(
    context: Context,
    location: String,
    maxBytes: Long = Long.MAX_VALUE,
    convert: suspend (File) -> T
): T = withContext(Dispatchers.IO) {
    fun checkSize(bytes: Long) {
        if (bytes > maxBytes) {
            throw MineruApiException(MineruApiException.Kind.FILE_LIMIT, "PDF exceeds MinerU file limit")
        }
    }

    if (!BookFileAccess.isContentUri(location)) {
        val file = File(location)
        if (!file.isFile) throw FileNotFoundException()
        checkSize(file.length())
        return@withContext convert(file)
    }

    val snapshot = File.createTempFile("conversion_", ".pdf", context.cacheDir)
    try {
        try {
            BookFileAccess.openInputStream(context, location).use { input ->
                snapshot.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        checkSize(total)
                        output.write(buffer, 0, count)
                    }
                }
            }
        } catch (denied: SecurityException) {
            throw FileNotFoundException("PDF access denied").apply { initCause(denied) }
        }
        ensureActive()
        convert(snapshot)
    } finally {
        snapshot.delete()
    }
}
