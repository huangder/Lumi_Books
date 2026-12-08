package com.huangder.lumibooks.data.sync

internal data class ManifestVersion(val manifest: SyncManifest, val fingerprint: String, val etag: String?)

internal class ManifestConflict : IllegalStateException("WebDAV manifest changed during synchronization")

internal suspend fun WebdavClient.downloadVersionedOrNull(
    url: String,
    username: String,
    password: String
): WebdavVersionedData? = try {
    downloadVersioned(url, username, password)
} catch (error: WebdavException) {
    if (error.statusCode in setOf(404, 410)) null else throw error
}

internal suspend fun WebdavClient.commitVersionedJson(
    url: String,
    payload: ByteArray,
    username: String,
    password: String,
    etag: String?,
    expectedFingerprint: String?
) {
    val strongEtag = etag?.takeUnless { it.startsWith("W/") }
    if (expectedFingerprint == null || strongEtag != null) {
        try {
            uploadConditional(url, payload, username, password, strongEtag, "application/json")
            return
        } catch (error: WebdavException) {
            if (error.statusCode == 412) throw ManifestConflict()
            if (error.statusCode !in setOf(400, 405, 501)) throw error
        }
    }
    // A server without strong validators can still be checked for a change before writing.
    val current = downloadVersionedOrNull(url, username, password)
    if (current?.let { syncJsonFingerprint(it.data.toString(Charsets.UTF_8)) } != expectedFingerprint) throw ManifestConflict()
    upload(url, payload, username, password, "application/json")
}

internal fun String.isSafeWebdavFileName(): Boolean = isNotBlank() && this != "." && this != ".." &&
    none { it == '/' || it == '\\' || it.isISOControl() }

internal fun SyncManifest.unreferencedDeletedFiles(): Set<Pair<String, String>> {
    val active = buildSet {
        for (entry in activeRemoteBooks().values) {
            add("books" to entry.fileName)
            entry.cover?.let { add("covers" to it.fileName) }
        }
        for ((id, entry) in data) if (id !in deletedBooks) add("data" to entry.fileName)
    }
    return buildSet {
        fun target(directory: String, name: String?) {
            if (name != null && name.isSafeWebdavFileName()) add(directory to name)
        }
        for (entry in deletedBooks.values) {
            target("books", entry.fileName)
            target("covers", entry.coverFileName)
            target("data", entry.dataFileName)
        }
    } - active
}

/** Bodies replaced by an edit may go only once no active book entry still points at them. */
internal fun SyncManifest.unreferencedBookFiles(names: Set<String>): Set<String> {
    val active = activeRemoteBooks().values.mapTo(mutableSetOf()) { it.fileName }
    return names.filterTo(mutableSetOf()) { it.isSafeWebdavFileName() && it !in active }
}
