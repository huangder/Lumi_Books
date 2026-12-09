package com.huangder.lumibooks.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.replacement.ReplacementError
import com.huangder.lumibooks.replacement.ReplacementProgram
import com.huangder.lumibooks.replacement.ReplacementRule
import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LumiTextField
import com.huangder.lumibooks.ui.reader.ReplacementRuleFields
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.util.parser.TxtTocDialect
import com.huangder.lumibooks.util.parser.TxtTocRule
import com.huangder.lumibooks.util.parser.TxtTocRuleCompiler
import kotlinx.coroutines.launch

@Composable
internal fun ReplacementRuleManagementEditor(
    rule: ReplacementRule,
    onSave: suspend (ReplacementRule) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(rule) { mutableStateOf(rule) }
    val error = remember(draft) { ReplacementProgram.validate(draft) }
    RuleManagementEditorDialog(
        canSave = error == null,
        onSave = { onSave(draft) },
        onDismiss = onDismiss
    ) { saving ->
        Text(stringResource(R.string.replacement_shared_edit_hint), color = AppColors.TextSecondary)
        ReplacementRuleFields(draft, error, enabled = !saving, onChange = { draft = it })
        if (error == ReplacementError.EMPTY_FIND) {
            Text(stringResource(R.string.replacement_find_required), color = AppColors.Destructive)
        }
    }
}

@Composable
internal fun TxtTocRuleManagementEditor(
    rule: TxtTocRule,
    onSave: suspend (TxtTocRule) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(rule) { mutableStateOf(rule) }
    val normalized = draft.copy(name = draft.name.trim())
    val requiredFieldsPresent = normalized.name.isNotBlank() && normalized.chapterRegex.isNotBlank()
    val invalid = remember(normalized, requiredFieldsPresent) {
        requiredFieldsPresent && TxtTocRuleCompiler.compile(normalized).isFailure
    }
    RuleManagementEditorDialog(
        canSave = requiredFieldsPresent && !invalid,
        onSave = { onSave(normalized) },
        onDismiss = onDismiss
    ) { saving ->
        TxtTocEditorField(R.string.txt_toc_rule_name, draft.name, !saving) { draft = draft.copy(name = it) }
        TxtTocEditorField(R.string.txt_toc_rule_chapter_regex, draft.chapterRegex, !saving, code = true) {
            draft = draft.copy(chapterRegex = it)
        }
        if (rule.dialect == TxtTocDialect.LUMI) {
            TxtTocEditorField(R.string.txt_toc_rule_volume_regex, draft.volumeRegex.orEmpty(), !saving, code = true) {
                draft = draft.copy(volumeRegex = it.takeIf(String::isNotBlank))
            }
            TxtTocEditorField(R.string.txt_toc_rule_chapter_template, draft.chapterTitleTemplate.orEmpty(), !saving, code = true) {
                draft = draft.copy(chapterTitleTemplate = it.ifEmpty { null })
            }
            TxtTocEditorField(R.string.txt_toc_rule_volume_template, draft.volumeTitleTemplate.orEmpty(), !saving, code = true) {
                draft = draft.copy(volumeTitleTemplate = it.ifEmpty { null })
            }
        }
        TxtTocEditorField(R.string.highlight_rule_sample, draft.example, !saving, multiline = true) {
            draft = draft.copy(example = it)
        }
        if (invalid) Text(stringResource(R.string.txt_toc_rule_invalid), color = AppColors.Destructive)
    }
}

@Composable
private fun TxtTocEditorField(
    label: Int,
    value: String,
    enabled: Boolean,
    code: Boolean = false,
    multiline: Boolean = code,
    onChange: (String) -> Unit
) {
    LumiTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        textStyle = if (code) TextStyle(fontSize = AppType.BodySmall, fontFamily = FontFamily.Monospace) else null,
        keyboardOptions = if (code) KeyboardOptions(
            autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None
        ) else KeyboardOptions.Default,
        singleLine = !multiline,
        maxLines = if (multiline) 4 else 1,
        enabled = enabled
    )
}

@Composable
private fun RuleManagementEditorDialog(
    canSave: Boolean,
    onSave: suspend () -> Unit,
    onDismiss: () -> Unit,
    fields: @Composable (saving: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    LiquidGlassAlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        titleText = stringResource(R.string.edit),
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                fields(saving)
            }
        },
        actions = listOf(
            AppDialogAction(stringResource(R.string.save), {
                saving = true
                scope.launch {
                    if (saveRuleChange(context, onSave)) onDismiss()
                    saving = false
                }
            }, enabled = canSave && !saving),
            AppDialogAction(stringResource(R.string.cancel), onDismiss, AppDialogActionRole.Cancel, enabled = !saving)
        )
    )
}
