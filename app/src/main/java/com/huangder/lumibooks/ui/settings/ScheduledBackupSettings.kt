package com.huangder.lumibooks.ui.settings

import com.huangder.lumibooks.ui.components.LumiTimePicker
import android.content.Context
import androidx.compose.animation.*
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.components.LumiRow
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.backup.BackupScope
import com.huangder.lumibooks.data.backup.BackupOutcome
import com.huangder.lumibooks.data.backup.BackupSchedule
import com.huangder.lumibooks.data.backup.backupLimits
import com.huangder.lumibooks.ui.components.LumiSegmentedControl
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import java.util.Calendar
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun BackupScopeSettings() {
    val context = LocalContext.current
    var selection by remember(context) { mutableStateOf(BackupScope.read(context)) }
    fun update(next: BackupScope) {
        if (next.isEmpty) {
            Toast.makeText(context, R.string.backup_scope_required, Toast.LENGTH_SHORT).show()
            return
        }
        next.save(context)
        selection = next
    }

    DetailCard {
        Column(Modifier.fillMaxWidth().settingsSearchAnchor(R.string.backup_contents_title).padding(AppSpace.md)) {
            Text(stringResource(R.string.backup_contents_title), fontSize = AppType.Body, color = AppColors.TextPrimary)
            Spacer(Modifier.height(AppSpace.xs))
            Text(stringResource(R.string.backup_scope_shared), fontSize = AppType.Caption, color = AppColors.TextSecondary)
        }
        SettingsDivider()
        SettingsSwitchRow(
            stringResource(R.string.backup_scope_reading),
            stringResource(R.string.backup_scope_reading_detail),
            selection.reading
        ) { update(selection.copy(reading = it)) }
        SettingsDivider()
        SettingsSwitchRow(
            stringResource(R.string.backup_scope_books),
            stringResource(R.string.backup_scope_books_detail),
            selection.books
        ) { update(selection.copy(books = it)) }
        SettingsDivider()
        SettingsSwitchRow(
            stringResource(R.string.backup_scope_settings),
            stringResource(R.string.backup_scope_settings_detail),
            selection.settings
        ) { update(selection.copy(settings = it)) }
    }
}

@Composable
internal fun ScheduledBackupSettings(schedule: BackupSchedule) {
    val context = LocalContext.current
    val plan by schedule.plan.collectAsState()
    val scope = rememberCoroutineScope()
    var enableOnPick by rememberSaveable { mutableStateOf(false) }
    fun errorMessage() = Toast.makeText(context, R.string.scheduled_backup_error, Toast.LENGTH_LONG).show()
    fun update(folder: Uri? = null, enabled: Boolean? = null, minutes: Int? = null, keep: Int? = null) {
        scope.launch {
            try {
                schedule.configure(folder, enabled, minutes, keep)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                errorMessage()
            }
        }
    }
    val picker = rememberLauncherForActivityResult(remember {
        object : ActivityResultContracts.OpenDocumentTree() {
            override fun createIntent(context: Context, input: Uri?): Intent =
                super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
        }
    }) { uri ->
        if (uri != null) update(folder = uri, enabled = if (enableOnPick) true else null)
        enableOnPick = false
    }
    fun chooseFolder(enable: Boolean) {
        enableOnPick = enable
        runCatching { picker.launch(null) }.onFailure { errorMessage() }
    }
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, plan.minutes / 60)
        set(Calendar.MINUTE, plan.minutes % 60)
    }
    var showTime by rememberSaveable { mutableStateOf(false) }
    if (showTime) LumiTimePicker(
        title = stringResource(R.string.scheduled_backup_time),
        initialMinutes = plan.minutes,
        onDismiss = { showTime = false },
        onConfirm = {
            showTime = false
            if (it != plan.minutes) update(minutes = it)
        }
    )
    DetailCard {
        SettingsSwitchRow(
            label = stringResource(R.string.scheduled_backup),
            supportingText = stringResource(R.string.scheduled_backup_hint),
            checked = plan.enabled,
            searchLabel = R.string.scheduled_backup
        ) { enabled ->
            if (enabled && plan.tree.isEmpty()) chooseFolder(true) else update(enabled = enabled)
        }
        SettingsDivider()
        SettingsNavigationRow(
            label = stringResource(R.string.scheduled_backup_folder),
            supportingText = if (plan.tree.isEmpty()) stringResource(R.string.scheduled_backup_pick)
                else DocumentsContract.getTreeDocumentId(Uri.parse(plan.tree)).removePrefix("primary:"),
            icon = AppIcons.Folder
        ) { chooseFolder(false) }
        SettingsDivider()
        LumiRow(
            title = stringResource(R.string.scheduled_backup_time),
            icon = AppIcons.Timer,
            showChevron = true,
            onClick = { showTime = true }
        ) {
            val stamp = DateFormat.getTimeFormat(context).format(time.time)
            com.huangder.lumibooks.ui.components.LumiMorphText(stamp,
                fontSize = AppType.BodySmall, color = AppColors.TextSecondary)
        }
        SettingsDivider()
        Column(Modifier.fillMaxWidth().padding(AppSpace.md)) {
            Text(stringResource(R.string.scheduled_backup_keep), fontSize = AppType.Body, color = AppColors.TextPrimary)
            Spacer(Modifier.height(AppSpace.sm))
            LumiSegmentedControl(
                labels = backupLimits.map { if (it == 0) stringResource(R.string.scheduled_backup_all) else it.toString() },
                selectedIndex = backupLimits.indexOf(plan.keep),
                onSelect = { update(keep = backupLimits[it]) }
            )
            Spacer(Modifier.height(AppSpace.sm))
            Text(stringResource(R.string.scheduled_backup_policy), fontSize = AppType.Caption, color = AppColors.TextSecondary)
            plan.outcome?.let { outcome ->
                val message = when (outcome) {
                    BackupOutcome.SAVED -> R.string.scheduled_backup_saved
                    BackupOutcome.ACCESS -> R.string.scheduled_backup_access
                    BackupOutcome.FAILED -> R.string.scheduled_backup_failed
                    BackupOutcome.CLEANUP_PENDING -> R.string.scheduled_backup_pending
                }
                val date = Date(plan.lastAttempt)
                val stamp = DateFormat.getDateFormat(context).format(date) + " " + DateFormat.getTimeFormat(context).format(date)
                Spacer(Modifier.height(AppSpace.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (outcome == BackupOutcome.SAVED) {
                        Icon(AppIcons.CheckCircle, null, tint = AppColors.Accent,
                            modifier = Modifier.padding(end = AppSpace.sm).size(16.dp))
                    }
                    Text(stringResource(message, stamp), fontSize = AppType.Caption,
                        color = if (outcome == BackupOutcome.SAVED) AppColors.TextSecondary else AppColors.Destructive)
                }
            }
        }
    }
}
