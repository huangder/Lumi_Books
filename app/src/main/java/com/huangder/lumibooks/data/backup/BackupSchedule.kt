package com.huangder.lumibooks.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal val backupLimits = listOf(3, 7, 14, 0)

internal data class BackupPlan(
    val enabled: Boolean = false,
    val tree: String = "",
    val minutes: Int = 120,
    val keep: Int = 3,
    val lastAttempt: Long = 0L,
    val outcome: BackupOutcome? = null
) {
    fun nextRun(now: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.ofSecondOfDay(minutes * 60L)
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today.isAfter(now)) today
        else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }
}

internal enum class BackupOutcome { SAVED, ACCESS, FAILED, CLEANUP_PENDING }

@Singleton
class BackupSchedule @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val prefs = context.getSharedPreferences("scheduled_backup", Context.MODE_PRIVATE)
    private val changes = Mutex()
    private val current = MutableStateFlow(
        BackupPlan(
            enabled = prefs.getBoolean("enabled", false),
            tree = prefs.getString("tree", "").orEmpty(),
            minutes = prefs.getInt("minutes", 120),
            keep = prefs.getInt("keep", 3),
            lastAttempt = prefs.getLong("lastAttempt", 0),
            outcome = prefs.getString("outcome", null)?.let { BackupOutcome.valueOf(it) }
        )
    )
    internal val plan = current.asStateFlow()

    internal suspend fun configure(
        folder: Uri? = null,
        enabled: Boolean? = null,
        minutes: Int? = null,
        keep: Int? = null
    ) = withContext(Dispatchers.IO) {
        changes.withLock {
            val old = current.value
            val next = old.copy(
                tree = folder?.toString() ?: old.tree,
                enabled = enabled ?: old.enabled,
                minutes = minutes ?: old.minutes,
                keep = keep ?: old.keep
            )
            require(next.keep in backupLimits && next.minutes in 0 until 1440)
            require(!next.enabled || next.tree.isNotBlank())
            if (folder != null) {
                context.contentResolver.takePersistableUriPermission(folder,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            if (next.enabled && (folder != null || !old.enabled)) {
                checkWritable(Uri.parse(next.tree))
            }
            if (next.enabled != old.enabled || next.tree != old.tree || next.minutes != old.minutes) {
                schedule(next)
            }
            save(if (next.tree == old.tree) next else next.copy(lastAttempt = 0L, outcome = null))
        }
    }

    private fun checkWritable(tree: Uri) {
        val resolver = context.contentResolver
        if (resolver.persistedUriPermissions.none { it.uri == tree && it.isReadPermission && it.isWritePermission }) {
            throw SecurityException()
        }
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val flags = resolver.query(root, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)
            ?.use { if (it.moveToFirst()) it.getInt(0) else 0 } ?: 0
        if (flags and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE == 0) throw SecurityException()
    }

    private fun save(value: BackupPlan) {
        check(prefs.edit().putBoolean("enabled", value.enabled).putString("tree", value.tree)
            .putInt("minutes", value.minutes).putInt("keep", value.keep)
            .putLong("lastAttempt", value.lastAttempt).putString("outcome", value.outcome?.name).commit())
        current.value = value
    }

    // Re-anchor to wall time after each attempt. A deferred job must not shift all future backups.
    private fun schedule(value: BackupPlan) {
        val manager = WorkManager.getInstance(context)
        if (!value.enabled) {
            manager.cancelUniqueWork(WORK).result.get()
            return
        }
        val next = value.nextRun(ZonedDateTime.now()).toInstant().toEpochMilli()
        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(1, TimeUnit.DAYS)
            .setNextScheduleTimeOverride(next)
            .build()
        manager.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request).result.get()
    }

    internal suspend fun run(archives: BackupArchiveManager) = withContext(Dispatchers.IO) {
        val start = current.value
        if (!start.enabled) return@withContext
        val result = try {
            val tree = Uri.parse(start.tree)
            checkWritable(tree)
            val files = ScheduledBackupFiles(context.contentResolver, tree, prefs)
            files.writeAndRotate(archives::createScheduled) {
                current.value.takeIf { it.enabled && it.tree == start.tree }?.keep ?: 0
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: SecurityException) {
            BackupOutcome.ACCESS
        } catch (_: Exception) {
            BackupOutcome.FAILED
        }
        changes.withLock {
            val latest = current.value
            if (latest.enabled && latest.tree == start.tree) {
                save(latest.copy(lastAttempt = System.currentTimeMillis(), outcome = result))
                schedule(latest)
            }
        }
    }

    private companion object {
        const val WORK = "lumi.local.daily.backup"
    }
}
