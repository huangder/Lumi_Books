package com.huangder.lumibooks.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalAppTheme

@Composable
fun AppUpdateDialog(
    appVersion: String,
    downloadUrl: String,
    updateTitle: String = "",
    updateMessage: String = "",
    changelog: String = "",
    force: Boolean = false,
    isBeta: Boolean = false,
    onDownloadStarted: () -> Unit,
    onLater: () -> Unit,
    onIgnoreVersion: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var choosingChannel by rememberSaveable(appVersion, downloadUrl) { mutableStateOf(false) }
    if (choosingChannel) {
        UpdateDownloadSheet(
            githubUrl = downloadUrl,
            isBeta = isBeta,
            onDismiss = { choosingChannel = false },
            onOpenChannel = { url ->
                val opened = url.isNotBlank() && runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.isSuccess
                if (opened) {
                    choosingChannel = false
                    onDownloadStarted()
                } else {
                    Toast.makeText(context, R.string.network_error, Toast.LENGTH_LONG).show()
                }
            }
        )
        return
    }

    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val displayMessage = updateMessage.ifBlank {
        if (force) {
            stringResource(R.string.app_update_required_message)
        } else if (isBeta) {
            stringResource(R.string.app_update_beta_available_message, appVersion)
        } else {
            stringResource(R.string.app_update_available_message, appVersion)
        }
    }
    val displayChangelog = changelog.ifBlank { stringResource(R.string.app_update_empty_changelog) }

    LiquidGlassAlertDialog(
        onDismissRequest = {},
        titleText = updateTitle.ifBlank {
            stringResource(
                when {
                    force -> R.string.app_update_required_title
                    isBeta -> R.string.app_update_beta_title
                    else -> R.string.app_update_default_title
                }
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = displayMessage,
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextSecondary
                )
                if (isBeta) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.app_update_beta_warning),
                        fontSize = AppType.Caption,
                        color = AppColors.Accent
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.app_update_changelog_label),
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = displayChangelog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .background(
                            color = AppColors.BgGray.copy(alpha = if (isLiquidGlass) 0.48f else 0.92f),
                            shape = AppRoundedCornerShape(18.dp)
                        )
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    fontSize = AppType.BodySmall,
                    color = AppColors.TextSecondary,
                    lineHeight = AppType.Body
                )
            }
        },
        actions = buildList {
            add(AppDialogAction(
                text = stringResource(if (force) R.string.app_update_download_new_version else R.string.app_update_download),
                onClick = { choosingChannel = true }
            ))
            if (!force) {
                onIgnoreVersion?.let { ignore ->
                    add(AppDialogAction(stringResource(R.string.app_update_ignore_version), ignore, AppDialogActionRole.Secondary))
                }
                add(AppDialogAction(stringResource(R.string.later), onLater, AppDialogActionRole.Cancel))
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        ),
        contentScrimColor = AppColors.CardBg.copy(alpha = if (isLiquidGlass) 0.74f else 0.92f)
    )
}
