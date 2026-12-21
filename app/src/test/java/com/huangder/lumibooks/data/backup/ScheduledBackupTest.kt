package com.huangder.lumibooks.data.backup

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.File
import java.security.MessageDigest
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ScheduledBackupTest {
    private val app = RuntimeEnvironment.getApplication()
    private val tree = DocumentsContract.buildTreeDocumentUri("test.backups", "root")
    private val provider = Robolectric.setupContentProvider(Folder::class.java, "test.backups")
    private val prefs = app.getSharedPreferences("rotation", 0)
    private val files = ScheduledBackupFiles(app.contentResolver, tree, prefs)
    private var seq = 0

    @Test fun defaultsAndWallClockSurviveLateRunsAndDst() {
        val plan = BackupSchedule(app).plan.value
        assertFalse(plan.enabled)
        assertEquals(3, plan.keep)
        assertEquals(listOf(3, 7, 14, 0), backupLimits)
        val now = ZonedDateTime.parse("2026-03-07T23:45:00-05:00[America/New_York]")
        val gap = plan.nextRun(now)
        assertEquals(3, gap.hour)
        assertEquals(2, plan.nextRun(gap.plusMinutes(55)).hour)
        assertEquals(9, plan.nextRun(gap).dayOfMonth)
        assertEquals(7, plan.copy(minutes = 1430).nextRun(now).dayOfMonth)
    }

    @Test fun rotationRequiresThisInstallReceiptAndUnchangedContents() = runBlocking {
        repeat(5) { save(0) }
        val backups = provider.entries.values.toList()
        backups[0].writeText("X")
        provider.rename[backups[1].name] = "manual.zip"
        val other = ScheduledBackupFiles(app.contentResolver, tree, app.getSharedPreferences("other", 0))
        other.writeAndRotate(::write) { 3 }
        val foreign = provider.entries.values.last()
        save(3)
        assertTrue(backups[0].exists())
        assertTrue(backups[1].exists())
        assertFalse(backups[2].exists())
        assertTrue(backups[3].exists() && backups[4].exists() && foreign.exists())
    }

    @Test fun successfulArchivesRotateOnlyAfterReadBack() = runBlocking {
        repeat(16) { save(0) }
        assertEquals(16, provider.entries.size)
        for (keep in listOf(14, 7, 3)) {
            save(keep)
            assertEquals(keep, provider.entries.size)
        }
        val before = provider.entries.keys.toList()
        assertTrue(runCatching { files.writeAndRotate({ error("disk full") }) { 3 } }.isFailure)
        assertTrue(runCatching { files.writeAndRotate({ write(it).first to "corrupt" }) { 3 } }.isFailure)
        assertEquals(before, provider.entries.keys.toList())
    }

    @Test fun revokedPermissionAndFailedDeleteDoNotCascade() = runBlocking {
        repeat(5) { save(0) }
        provider.blockDelete = true
        assertEquals(BackupOutcome.CLEANUP_PENDING, save(3))
        assertEquals(6, provider.entries.size)
        provider.blockDelete = false
        provider.blockCreate = true
        assertTrue(runCatching { save(3) }.isFailure)
        assertEquals(6, provider.entries.size)
        provider.blockCreate = false
        assertEquals(BackupOutcome.SAVED, save(3))
        assertEquals(3, provider.entries.size)
    }

    @Test fun defaultsAndLegacyScopeAreIndependentAcrossProfiles() {
        assertTrue(BackupScope.read(app).isFull)
        assertEquals(BackupScope(books = false), BackupScope.read(app, scheduled = true))
        app.getSharedPreferences("scheduled_backup", 0).edit().putInt("archive_scope", 1).commit()
        val old = BackupScope(books = false, settings = false)
        assertEquals(old, BackupScope.read(app))
        assertEquals(old, BackupScope.read(app, true))
        val custom = BackupScope(mode = BookBackupMode.CUSTOM,
            selection = BookSelection(setOf("shelf"), setOf("a"), setOf("b")))
        custom.save(app, true)
        assertEquals(custom, BackupScope.read(app, true))
        assertFalse(custom.isFull)
        assertEquals(old, BackupScope.read(app))
        BackupScope().save(app)
        assertEquals(custom, BackupScope.read(app, true))
    }

    @Test fun manualScopeDefaultsToFullAndPersistsEveryNonemptySelection() {
        assertTrue(BackupScope.read(app).isFull)
        for (mask in 1..7) {
            val choice = BackupScope(mask and 1 != 0, mask and 2 != 0, mask and 4 != 0)
            choice.save(app)
            assertEquals(choice, BackupScope.read(app))
        }
        assertTrue(runCatching { BackupScope(false, false, false).save(app) }.isFailure)
        assertTrue(BackupScope.read(app).isFull)
    }

    private suspend fun savePartial() = files.writeAndRotate({ uri ->
        val (result, sha) = write(uri)
        result.copy(isFull = false) to sha
    }) { 3 }

    @Test fun protectLegacyFullUntilVerifiedReplacement() = runBlocking {
        save(3)
        val full = provider.entries.values.single()
        val rows = org.json.JSONArray(prefs.getString("files:$tree", "[]"))
        rows.getJSONObject(0).remove("full")
        prefs.edit().putString("files:$tree", rows.toString()).apply()
        repeat(5) { savePartial() }
        assertEquals(4, provider.entries.size)
        assertTrue(full.exists())
        assertTrue(runCatching { files.writeAndRotate({ write(it).first to "bad" }) { 3 } }.isFailure)
        assertTrue(full.exists())
        save(3)
        assertFalse(full.exists())
        assertEquals(3, provider.entries.size)
    }

    @Test fun alteredFullArchiveCannotDisplaceOlderIntactFull() = runBlocking {
        save(3)
        val full = provider.entries.values.single()
        save(3)
        val altered = provider.entries.values.last()
        altered.writeText("X")
        repeat(5) { savePartial() }
        assertTrue(full.exists())
        assertTrue(altered.exists())
    }

    private suspend fun save(count: Int) = files.writeAndRotate(::write) { count }

    private fun write(uri: Uri): Pair<BackupArchiveResult, String> {
        val data = byteArrayOf((++seq).toByte())
        provider.entries.getValue(DocumentsContract.getDocumentId(uri)).writeBytes(data)
        val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        return BackupArchiveResult(1, 1) to sha
    }

    class Folder : ContentProvider() {
        val entries = linkedMapOf<String, File>()
        val rename = mutableMapOf<String, String>()
        var blockCreate = false
        var blockDelete = false
        override fun onCreate() = true
        override fun getType(uri: Uri) = "application/zip"
        override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
            val result = Bundle()
            when (method) {
                "android:createDocument" -> {
                    if (blockCreate) throw SecurityException()
                    val name = extras!!.getString(Document.COLUMN_DISPLAY_NAME)!!
                    val file = File(context!!.cacheDir, name)
                    file.createNewFile()
                    entries[name] = file
                    val parent = extras.getParcelable("uri", Uri::class.java)!!
                    result.putParcelable("uri", DocumentsContract.buildDocumentUriUsingTree(parent, name))
                }
                "android:deleteDocument" -> {
                    if (blockDelete) throw SecurityException()
                    val uri = extras!!.getParcelable("uri", Uri::class.java)!!
                    entries.remove(DocumentsContract.getDocumentId(uri))!!.delete()
                }
                else -> error(method)
            }
            return result
        }
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?) = MatrixCursor(projection!!).apply {
            val id = DocumentsContract.getDocumentId(uri)
            entries[id]?.let { addRow(arrayOf(rename[id] ?: id, it.length(), "application/zip")) }
        }
        override fun openFile(uri: Uri, mode: String) = ParcelFileDescriptor.open(
            entries.getValue(DocumentsContract.getDocumentId(uri)), ParcelFileDescriptor.MODE_READ_ONLY)
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    }
}
