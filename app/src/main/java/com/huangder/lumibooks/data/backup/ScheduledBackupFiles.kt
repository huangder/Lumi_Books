package com.huangder.lumibooks.data.backup

import android.content.ContentResolver
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject

internal data class OwnedBackup(val id: String, val name: String, val bytes: Long, val sha: String, val isFull: Boolean)

internal class ScheduledBackupFiles(
    private val resolver: ContentResolver,
    private val tree: Uri,
    private val prefs: SharedPreferences
) {
    // Only this installation's receipts in this exact folder authorize rotation. Never scan by prefix.
    private val key = "files:$tree"
    private fun document(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    private fun receipts(): List<OwnedBackup> {
        val array = JSONArray(prefs.getString(key, "[]"))
        return List(array.length()) { i ->
            val row = array.getJSONObject(i)
            OwnedBackup(row.getString("id"), row.getString("name"), row.getLong("bytes"), row.getString("sha"),
                // Every receipt written before category selection represented a full backup.
                row.optBoolean("full", true))
        }
    }

    private fun persist(files: List<OwnedBackup>) {
        val array = JSONArray()
        files.forEach { file ->
            array.put(JSONObject().put("id", file.id).put("name", file.name)
                .put("bytes", file.bytes).put("sha", file.sha).put("full", file.isFull))
        }
        check(prefs.edit().putString(key, array.toString()).commit())
    }

    private suspend fun checksum(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        checkNotNull(resolver.openInputStream(uri)).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun matches(file: OwnedBackup): Boolean {
        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE)
        return checkNotNull(resolver.query(document(file.id), columns, null, null, null)).use {
            it.moveToFirst() && it.getString(0) == file.name &&
                (it.isNull(1) || it.getLong(1) == file.bytes) && it.getString(2) != Document.MIME_TYPE_DIR
        }
    }

    suspend fun writeAndRotate(
        write: suspend (Uri) -> Pair<BackupArchiveResult, String>,
        limit: () -> Int
    ): BackupOutcome {
        val previous = receipts()
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT))
        val name = "lumi_auto_${stamp}_${UUID.randomUUID().toString().take(8)}.zip"
        val root = document(DocumentsContract.getTreeDocumentId(tree))
        val uri = checkNotNull(DocumentsContract.createDocument(resolver, root, "application/zip", name))
        val id = DocumentsContract.getDocumentId(uri)
        check(uri != root && previous.none { it.id == id })
        val fresh = try {
            val (result, sha) = write(uri)
            check(result.sizeBytes > 0 && checksum(uri) == sha)
            OwnedBackup(id, name, result.sizeBytes, sha, result.isFull)
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw e
        }

        val all = listOf(fresh) + previous
        persist(all)
        if (limit() == 0) return BackupOutcome.SAVED
        val retained = mutableListOf(fresh)
        var pending = false
        val lastFullIndex = previous.indexOfLast { it.isFull }
        var hasVerifiedFull = fresh.isFull
        for ((index, file) in previous.withIndex()) {
            currentCoroutineContext().ensureActive()
            try {
                // Forget missing, renamed or replaced documents. Only remove unchanged archives.
                if (!matches(file)) continue
                // Protect the latest intact full archive even outside the normal limit.
                // Verify it before allowing rotation to delete any older full archive.
                if (file.isFull && !hasVerifiedFull) {
                    // The sole full backup can be very large. Never reread it on every partial run.
                    if (index < lastFullIndex && checksum(document(file.id)) != file.sha) continue
                    hasVerifiedFull = true
                    retained += file
                    continue
                }
                val keep = limit()
                if (keep == 0 || retained.size < keep) {
                    retained += file
                } else {
                    val old = document(file.id)
                    if (checksum(old) != file.sha) continue
                    currentCoroutineContext().ensureActive()
                    val latest = limit()
                    if (latest == 0 || retained.size < latest) retained += file
                    else check(DocumentsContract.deleteDocument(resolver, old))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                pending = true
                retained += file
                // An inaccessible archive must not displace a good one in the retention count.
                retained += previous.drop(index + 1)
                break
            }
        }
        if (retained != all) persist(retained)
        return if (pending) BackupOutcome.CLEANUP_PENDING else BackupOutcome.SAVED
    }
}
