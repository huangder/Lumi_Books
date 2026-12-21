package com.huangder.lumibooks.dictionary

import com.huangder.lumibooks.ui.NewFeature

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.ui.components.AppBottomSheet
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.LiquidGlassTextButton
import com.huangder.lumibooks.ui.components.LumiTextField
import com.huangder.lumibooks.ui.components.appSheetMaxHeight
import com.huangder.lumibooks.ui.components.appSheetPadding
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun PersonalDictionarySettings(viewModel: DictionaryViewModel, modifier: Modifier) {
    var show by rememberSaveable { mutableStateOf(false) }
    DictionaryManagementButton(stringResource(R.string.personal_dictionary_title), { show = true }, modifier,
        newFeature = NewFeature.PERSONAL_DICTIONARY)
    if (show) PersonalDictionaryManager(viewModel, onDismiss = { show = false })
}

@Composable
private fun PersonalDictionaryManager(viewModel: DictionaryViewModel, onDismiss: () -> Unit) {
    val entries by viewModel.personalEntries.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var search by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<PersonalDictionaryEntryEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<PersonalDictionaryEntryEntity?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteFailed by remember { mutableStateOf(false) }

    AppBottomSheet(onDismissRequest = {
        if (editing != null) editing = null else onDismiss()
    }) {
        val entry = editing
        if (entry == null) {
            val rows = remember(entries, search) {
                val key = normalizeDictionaryKey(search)
                entries.filter { it.normalized.contains(key) }
            }
            Column(
                Modifier.personalDictionarySheet().padding(appSheetPadding()),
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                AppSheetHeader(stringResource(R.string.personal_dictionary_title), onClose = onDismiss)
                LumiTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.personal_dictionary_search)) },
                    singleLine = true
                )
                if (deleteFailed) {
                    Text(stringResource(R.string.personal_dictionary_delete_failed), color = AppColors.Destructive)
                }
                if (rows.isEmpty()) {
                    Text(
                        stringResource(if (entries.isEmpty()) R.string.personal_dictionary_empty else R.string.personal_dictionary_no_match),
                        modifier = Modifier.padding(vertical = AppSpace.md),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.BodySmall
                    )
                } else {
                    LazyColumn(Modifier.weight(1f, fill = false)) {
                        items(rows, key = { it.normalized }) { row ->
                            PersonalDictionaryRow(row, onEdit = { editing = row }, onDelete = { pendingDelete = row })
                        }
                    }
                }
            }
        } else {
            PersonalDictionaryEditorContent(
                headword = entry.headword,
                initialDefinition = entry.definition,
                onDismiss = onDismiss,
                onSave = viewModel::savePersonalEntry,
                onBack = { editing = null },
                onSaved = { editing = null }
            )
        }
    }

    pendingDelete?.let { entry ->
        val dismiss = { if (!deleting) pendingDelete = null }
        LiquidGlassAlertDialog(
            onDismissRequest = dismiss,
            titleText = stringResource(R.string.personal_dictionary_delete),
            text = { Text(stringResource(R.string.personal_dictionary_delete_message, entry.headword)) },
            dismissButton = { LiquidGlassTextButton(stringResource(R.string.cancel), dismiss, enabled = !deleting) },
            confirmButton = {
                LiquidGlassTextButton(stringResource(R.string.delete), {
                    deleting = true
                    deleteFailed = false
                    scope.launch {
                        try {
                            viewModel.deletePersonalEntry(entry.normalized)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            deleteFailed = true
                        } finally {
                            deleting = false
                            pendingDelete = null
                        }
                    }
                }, enabled = !deleting, contentColor = AppColors.Destructive)
            }
        )
    }
}

@Composable
private fun PersonalDictionaryRow(entry: PersonalDictionaryEntryEntity, onEdit: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = AppSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
            Text(entry.headword, color = AppColors.TextPrimary, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
            Text(entry.definition, color = AppColors.TextSecondary, fontSize = AppType.BodySmall,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        LiquidGlassIconButton(
            imageVector = AppIcons.PencilSimple,
            contentDescription = stringResource(R.string.personal_dictionary_edit),
            onClick = onEdit,
            size = 44.dp
        )
        LiquidGlassIconButton(
            imageVector = AppIcons.Trash,
            contentDescription = stringResource(R.string.personal_dictionary_delete),
            onClick = onDelete,
            size = 44.dp
        )
    }
    HorizontalDivider(color = AppColors.Divider)
}

@Composable
internal fun PersonalDictionaryEditor(
    headword: String,
    initialDefinition: String?,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Unit
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        PersonalDictionaryEditorContent(headword, initialDefinition, onDismiss, onSave)
    }
}

@Composable
private fun PersonalDictionaryEditorContent(
    headword: String,
    initialDefinition: String?,
    onDismiss: () -> Unit,
    onSave: suspend (String, String) -> Unit,
    onBack: (() -> Unit)? = null,
    onSaved: () -> Unit = onDismiss
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var definition by rememberSaveable(headword) { mutableStateOf(initialDefinition.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    val trimmed = definition.trim()
    val tooLong = trimmed.length > PersonalDictionaryEntryEntity.MAX_DEFINITION_LENGTH

    Column(
        Modifier.personalDictionarySheet().verticalScroll(rememberScrollState()).padding(appSheetPadding()),
        verticalArrangement = Arrangement.spacedBy(AppSpace.md)
    ) {
        AppSheetHeader(
            title = stringResource(if (initialDefinition == null) R.string.personal_dictionary_add else R.string.personal_dictionary_edit),
            onClose = onDismiss,
            onBack = onBack
        )
        Text(headword, color = AppColors.TextPrimary, fontSize = AppType.Section, fontWeight = FontWeight.SemiBold)
        LumiTextField(
            value = definition,
            onValueChange = { definition = it; saveFailed = false },
            modifier = Modifier.fillMaxWidth().testTag("personal-dictionary-definition"),
            label = { Text(stringResource(R.string.personal_dictionary_definition)) },
            enabled = !saving,
            minLines = 3,
            maxLines = 6,
            isError = tooLong,
            supportingText = if (tooLong) ({ Text(stringResource(R.string.personal_dictionary_definition_length, PersonalDictionaryEntryEntity.MAX_DEFINITION_LENGTH)) }) else null
        )
        if (saveFailed) Text(stringResource(R.string.personal_dictionary_save_failed), color = AppColors.Destructive)
        LiquidGlassTextButton(
            text = stringResource(R.string.save),
            onClick = {
                focus.clearFocus()
                saving = true
                saveFailed = false
                scope.launch {
                    try {
                        onSave(headword, trimmed)
                        onSaved()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        saveFailed = true
                    } finally {
                        saving = false
                    }
                }
            },
            modifier = Modifier.align(Alignment.End),
            enabled = !saving && !tooLong && trimmed.isNotBlank() && trimmed != initialDefinition,
            tintedColor = AppColors.Accent
        )
    }
}

@Composable
private fun Modifier.personalDictionarySheet(): Modifier = widthIn(max = 480.dp)
    .fillMaxWidth().imePadding().heightIn(max = appSheetMaxHeight())
