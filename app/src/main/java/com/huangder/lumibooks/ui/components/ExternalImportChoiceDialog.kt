package com.huangder.lumibooks.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.util.ExternalImportDestination

@Composable
internal fun ExternalImportChoiceDialog(
    fileCount: Int,
    folders: List<ExternalImportDestination.Folder>,
    onChoose: (ExternalImportDestination, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var rememberChoice by rememberSaveable { mutableStateOf(false) }
    val showFolderList = folders.size > 1

    LiquidGlassDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth(),
        animateInHost = true,
        // Keep the backdrop visible through the surface so the dialog reads as real glass.
        contentScrimColor = AppColors.CardBg.copy(alpha = 0.70f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(AppSpace.lg),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AppSheetHeader(title = stringResource(R.string.external_import_title), onClose = onDismiss)
            Text(
                text = if (fileCount > 1) {
                    stringResource(R.string.external_import_message_multiple, fileCount)
                } else {
                    stringResource(R.string.external_import_message)
                },
                color = AppColors.TextSecondary,
                fontSize = AppType.Footnote,
                lineHeight = 19.sp
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(rememberChoice, role = Role.Checkbox) { rememberChoice = it },
                horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LumiCheckbox(checked = rememberChoice, onCheckedChange = null)
                Column {
                    Text(
                        text = stringResource(R.string.external_import_remember),
                        color = AppColors.TextPrimary,
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(
                            R.string.external_import_remember_hint,
                            stringResource(R.string.settings_title),
                            stringResource(R.string.title_reading_settings)
                        ),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.Caption
                    )
                }
            }
            if (showFolderList) {
                Text(
                    text = stringResource(R.string.external_import_choose_folder),
                    color = AppColors.TextPrimary,
                    fontSize = AppType.Footnote,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                CopyIntoAppOption(primary = true) {
                    onChoose(ExternalImportDestination.CopyIntoApp, rememberChoice)
                }
            }
            folders.forEach { folder ->
                ExternalImportOption(
                    title = stringResource(R.string.external_import_move_to_folder, folder.name),
                    detail = if (showFolderList) null else stringResource(R.string.external_import_move_detail),
                    primary = false
                ) {
                    onChoose(folder, rememberChoice)
                }
            }
            if (showFolderList) {
                CopyIntoAppOption(primary = false) {
                    onChoose(ExternalImportDestination.CopyIntoApp, rememberChoice)
                }
            }
            LiquidGlassTextButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun CopyIntoAppOption(primary: Boolean, onClick: () -> Unit) {
    ExternalImportOption(
        title = stringResource(R.string.external_import_copy),
        detail = stringResource(R.string.external_import_copy_detail),
        primary = primary,
        onClick = onClick
    )
}

@Composable
private fun ExternalImportOption(
    title: String,
    detail: String?,
    primary: Boolean,
    onClick: () -> Unit
) {
    LiquidGlassButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        shape = AppRoundedCornerShape(16.dp),
        tintedColor = if (primary) AppColors.Accent else AppColors.BgGray,
        prominentShadow = primary,
        contentColor = if (primary) AppColors.OnAccent else AppColors.TextPrimary
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = if (primary) AppColors.OnAccent else AppColors.TextPrimary,
                fontSize = AppType.Subhead,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            detail?.let {
                Text(
                    text = it,
                    color = if (primary) {
                        AppColors.OnAccent.copy(alpha = 0.78f)
                    } else {
                        AppColors.TextSecondary
                    },
                    fontSize = AppType.Caption,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
