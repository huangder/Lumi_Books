package com.huangder.lumibooks.ui.settings

import com.huangder.lumibooks.ui.NewFeature

import com.huangder.lumibooks.ui.components.GlassActionRow
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.HighlightRule
import com.huangder.lumibooks.domain.model.moveRule
import com.huangder.lumibooks.highlight.HighlightRuleCodec
import com.huangder.lumibooks.highlight.HighlightRuleImportAnalysis
import com.huangder.lumibooks.replacement.ReplacementRule
import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import com.huangder.lumibooks.ui.components.AppDropdownMenu
import com.huangder.lumibooks.ui.components.GroupedCard
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop
import com.huangder.lumibooks.ui.components.lumiRowClickable
import com.huangder.lumibooks.ui.components.rememberLazyListReorderState
import com.huangder.lumibooks.ui.components.reorderableItemMotion
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.reader.HighlightRuleEditorSheet
import com.huangder.lumibooks.ui.reader.TxtTocRuleHelpActivity
import com.huangder.lumibooks.ui.reader.ReplacementRuleHelpActivity
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.util.parser.TxtTocRule
import com.huangder.lumibooks.util.parser.TxtTocRuleKey
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** DetailActivity categories of the three rule management pages. */
internal object RuleManagement {
    const val REPLACEMENT = "rules_replacement"
    const val TOC = "rules_toc"
    const val HIGHLIGHT = "rules_highlight"

    fun intent(context: Context, category: String): Intent = DetailActivity.createIntent(context, category)
}

internal data class ManagedRule(val id: String, val title: String, val subtitle: String)

internal data class ManagedRuleGroup(val title: String?, val rules: List<ManagedRule>)

/** Pending file export: the content is produced first, then written to the picked document. */
private class PendingExport(val bytes: ByteArray)

@Composable
internal fun rememberRuleExporter(mime: String): (fileName: String, bytes: ByteArray) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<PendingExport?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val data = pending
        pending = null
        if (uri == null || data == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "w")?.use { it.write(data.bytes) }
                        ?: error("No output stream")
                }.isSuccess
            }
            Toast.makeText(context, if (ok) R.string.rules_export_done else R.string.rules_export_failed,
                Toast.LENGTH_SHORT).show()
        }
    }
    return { name, bytes ->
        pending = PendingExport(bytes)
        launcher.launch(name)
    }
}

@Composable
private fun rememberRuleImporter(onBytes: suspend (ByteArray) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { readLimited(context, uri) } }
                .onSuccess { onBytes(it) }
                .onFailure { error ->
                    Toast.makeText(context, context.getString(R.string.rules_import_failed,
                        error.message ?: context.getString(R.string.error)), Toast.LENGTH_LONG).show()
                }
        }
    }
    return { launcher.launch(arrayOf("application/json", "application/zip", "text/*", "application/octet-stream")) }
}

private fun readLimited(context: Context, uri: Uri): ByteArray {
    val input = context.contentResolver.openInputStream(uri) ?: error("Unable to open file")
    input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            total += count
            require(total <= HighlightRuleCodec.MAX_IMPORT_BYTES) { "> 5 MB" }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}

private fun datedFileName(prefix: String, extension: String): String =
    "$prefix-${SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())}.$extension"

/**
 * Tap a rule to edit it. Selection mode keeps the existing batch export and deletion actions.
 */
@Composable
internal fun RuleManagementPage(
    title: String,
    onBack: () -> Unit,
    description: String? = null,
    groups: List<ManagedRuleGroup>,
    onImport: () -> Unit,
    onExportAll: () -> Unit,
    onExportSelected: (Set<String>) -> Unit,
    onDelete: suspend (Set<String>) -> Unit,
    onEdit: (String) -> Unit,
    onMove: suspend (String, Int) -> Unit,
    onHelp: (() -> Unit)? = null,
    footer: String? = null,
    extraCommands: List<RuleCommandSpec> = emptyList(),
    extraSelectionCommands: (Set<String>) -> List<RuleCommandSpec> = { emptyList() },
    overlay: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val drag = rememberLazyListReorderState<String>(listState) { "rule:$it" }
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val haptic = LocalHapticFeedback.current
    val allRules = groups.flatMap { it.rules }
    val byId = allRules.associateBy(ManagedRule::id)
    val allIds = byId.keys
    val groupOrders = groups.map { group -> group.rules.map(ManagedRule::id) }
    val latestOrders by rememberUpdatedState(groupOrders)
    val latestMove by rememberUpdatedState(onMove)
    var pendingOrder by remember { mutableStateOf<List<String>?>(null) }
    var selecting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf(emptySet<String>()) }
    fun finishSelecting() {
        selecting = false
        selected = emptySet()
    }
    BackHandler(enabled = selecting && pendingDelete.isEmpty(), onBack = ::finishSelecting)
    LaunchedEffect(allIds) { selected = selected.intersect(allIds) }
    LaunchedEffect(groupOrders) { drag.cancel() }

    fun saveOrder(id: String, order: List<String>, newOrder: List<String>) {
        if (order == newOrder || pendingOrder != null) return
        val delta = newOrder.indexOf(id) - order.indexOf(id)
        pendingOrder = newOrder
        scope.launch {
            try {
                if (saveRuleChange(context) { latestMove(id, delta) }) {
                    // Keep the dropped order visible until the database flow publishes the change.
                    withTimeoutOrNull(1_000) { snapshotFlow { latestOrders }.first { order !in it } }
                }
            } finally {
                pendingOrder = null
            }
        }
    }

    val saveDrop by rememberUpdatedState(::saveOrder)
    val canDrag = pendingOrder == null
    val moveUpLabel = stringResource(R.string.move_up)
    val moveDownLabel = stringResource(R.string.move_down)
    val commands = buildList {
        add(RuleCommandSpec(stringResource(R.string.rules_import), AppIcons.DownloadSimple, onClick = onImport))
        add(RuleCommandSpec(stringResource(R.string.rules_export_all), AppIcons.UploadSimple,
            enabled = allIds.isNotEmpty(), onClick = onExportAll))
        add(RuleCommandSpec(stringResource(if (selecting) R.string.done else R.string.rules_select),
            AppIcons.CheckCircle, enabled = selecting || allIds.isNotEmpty()) {
            if (selecting) finishSelecting() else selecting = true
        })
        addAll(extraCommands)
        if (onHelp != null) add(RuleCommandSpec(stringResource(R.string.rules_toc_help), AppIcons.Info, onClick = onHelp))
    }

    val allSelected = allIds.isNotEmpty() && selected == allIds
    val selectAllLabel = stringResource(if (allSelected) R.string.rules_select_none else R.string.rules_select_all)
    val exportSelectedLabel = stringResource(R.string.rules_export_selected)
    val deleteSelectedLabel = stringResource(R.string.rules_delete_selected)
    DetailPage(
        title = title,
        onBack = onBack,
        lazyState = listState,
        overlay = {
            overlay()
            if (pendingDelete.isNotEmpty()) {
                val ids = pendingDelete
                val ruleTitle = ids.singleOrNull()?.let { byId[it]?.title }
                LiquidGlassAlertDialog(
                    onDismissRequest = { pendingDelete = emptySet() },
                    titleText = stringResource(R.string.rules_delete_confirm_title),
                    text = {
                        val message = if (ruleTitle == null) stringResource(R.string.rules_delete_confirm_message, ids.size)
                            else stringResource(R.string.rules_delete_one_message, ruleTitle)
                        Text(message, color = AppColors.TextSecondary)
                    },
                    actions = listOf(
                        AppDialogAction(stringResource(R.string.delete), {
                            pendingDelete = emptySet()
                            scope.launch {
                                if (saveRuleChange(context) { onDelete(ids) }) selected = selected - ids
                            }
                        }, AppDialogActionRole.Destructive),
                        AppDialogAction(stringResource(R.string.cancel), { pendingDelete = emptySet() }, AppDialogActionRole.Cancel)
                    )
                )
            }
        },
        lazyBody = {
            item("rule-commands") {
                Column {
                    if (description != null) RuleOutsideText(description, top = AppSpace.sm, bottom = AppSpace.md)
                    RuleCommandGrid(commands)
                }
            }
            item("rule-selection") {
                AnimatedVisibility(selecting) {
                    Column(Modifier.fillMaxWidth()) {
                        RuleOutsideText(
                            stringResource(R.string.rules_selected_count, selected.size),
                            top = AppSpace.md, bottom = AppSpace.sm,
                            color = AppColors.TextPrimary, fontWeight = FontWeight.Medium
                        )
                        RuleCommandGrid(
                            buildList {
                                add(RuleCommandSpec(selectAllLabel, AppIcons.CheckCircle, enabled = allIds.isNotEmpty()) {
                                    selected = if (allSelected) emptySet() else allIds
                                })
                                add(RuleCommandSpec(exportSelectedLabel, AppIcons.UploadSimple, enabled = selected.isNotEmpty()) {
                                    onExportSelected(selected)
                                })
                                if (selected.isNotEmpty()) addAll(extraSelectionCommands(selected))
                                add(RuleCommandSpec(deleteSelectedLabel, AppIcons.TrashSimple,
                                    enabled = selected.isNotEmpty(), destructive = true) {
                                    pendingDelete = selected
                                })
                            }
                        )
                    }
                }
            }

            if (allIds.isEmpty()) item("rule-empty") {
                Column {
                    Spacer(Modifier.height(AppSpace.md))
                    DetailCard {
                        Text(
                            stringResource(R.string.rules_empty),
                            color = AppColors.TextSecondary,
                            fontSize = AppType.BodySmall,
                            modifier = Modifier.fillMaxWidth()
                                .padding(horizontal = AppSpace.md, vertical = 18.dp)
                        )
                    }
                }
            }
            groups.forEachIndexed { groupIndex, group ->
                val order = groupOrders[groupIndex]
                if (order.isEmpty()) return@forEachIndexed
                item("rule-group:$groupIndex") {
                    if (group.title != null) {
                        RuleOutsideText(group.title, top = AppSpace.md, bottom = AppSpace.sm, fontWeight = FontWeight.Medium)
                    } else {
                        Spacer(Modifier.height(AppSpace.md))
                    }
                }
                val preview = drag.draftOrder ?: pendingOrder
                val visibleOrder = preview?.takeIf { it.size == order.size && it.toSet() == order.toSet() } ?: order
                items(visibleOrder, key = { "rule:$it" }) { id ->
                    val rule = byId.getValue(id)
                    val reorderable = order.size > 1
                    val gesture = if (reorderable && canDrag) Modifier.pointerInput(drag, order, haptic, motion) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                if (drag.start(id, order)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragCancel = { if (drag.draggedItem == id) drag.cancel() },
                            onDragEnd = {
                                if (drag.draggedItem == id) {
                                    drag.finish(motion)?.let { saveDrop(id, order, it) }
                                }
                            }
                        ) { change, amount ->
                            if (drag.draggedItem == id) {
                                change.consume()
                                drag.dragBy(amount.y)
                            }
                        }
                    } else Modifier
                    val moveActions = if (canDrag && drag.draggedItem == null) {
                        val index = order.indexOf(id)
                        buildList {
                            fun addMove(label: String, delta: Int) {
                                add(CustomAccessibilityAction(label) {
                                    saveOrder(id, order, order.moveRule(id, delta) { it })
                                    true
                                })
                            }
                            if (index > 0) addMove(moveUpLabel, -1)
                            if (index < order.lastIndex) addMove(moveDownLabel, 1)
                        }
                    } else emptyList()
                    GroupedCard(modifier = reorderableItemMotion(id, drag, motion).padding(vertical = 4.dp)) {
                        ManagedRuleRow(
                            rule = rule,
                            selecting = selecting,
                            selected = rule.id in selected,
                            dragGesture = gesture,
                            showDragHandle = reorderable,
                            moveActions = moveActions,
                            onClick = {
                                if (selecting) {
                                    selected = if (rule.id in selected) selected - rule.id else selected + rule.id
                                } else onEdit(rule.id)
                            },
                            onDelete = { pendingDelete = setOf(rule.id) }
                        )
                    }
                }
            }
            if (footer != null) item("rule-notice") { RuleOutsideText(footer, top = AppSpace.sm, bottom = 0.dp) }
            item("rule-bottom-space") { Spacer(Modifier.height(AppSpace.xl)) }
        }
    ) {}
}

internal class RuleCommandSpec(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit
)

/**
 * Text outside a card. It shares the page guide with the large title, the command capsules and
 * the card edges, so the page has a single left alignment line.
 */
@Composable
private fun RuleOutsideText(
    text: String,
    top: androidx.compose.ui.unit.Dp,
    bottom: androidx.compose.ui.unit.Dp,
    color: androidx.compose.ui.graphics.Color = AppColors.TextSecondary,
    fontWeight: FontWeight? = null
) {
    Text(
        text,
        color = color,
        fontSize = AppType.Footnote,
        fontWeight = fontWeight,
        modifier = Modifier.fillMaxWidth()
            .padding(start = AppSpace.page, end = AppSpace.page, top = top, bottom = bottom)
    )
}

/**
 * Equal-width capsules, two per row, whose outer edges line up with the cards below. A lone
 * last command spans the full row so both edges still align.
 */
@Composable
internal fun RuleCommandGrid(commands: List<RuleCommandSpec>) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = AppSpace.page),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        commands.chunked(2).forEach { row ->
            GlassActionRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { command -> RuleCommand(command, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RuleCommand(command: RuleCommandSpec, modifier: Modifier) {
    val color = if (command.destructive) AppColors.Destructive else AppColors.TextPrimary
    LiquidGlassButton(
        onClick = command.onClick,
        enabled = command.enabled,
        tintedColor = AppColors.CardBg,
        contentColor = color,
        modifier = modifier
    ) {
        Icon(command.icon, null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(6.dp))
        Text(command.label, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = color,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ManagedRuleRow(
    rule: ManagedRule,
    selecting: Boolean,
    selected: Boolean,
    dragGesture: Modifier,
    showDragHandle: Boolean,
    moveActions: List<CustomAccessibilityAction>,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var menuVisible by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).then(dragGesture),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 56.dp)
                .lumiRowClickable(role = if (selecting) Role.Checkbox else Role.Button, onClick = onClick)
                .semantics {
                    if (selecting) toggleableState = ToggleableState(selected)
                    customActions = moveActions
                }
                .padding(horizontal = AppSpace.md, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selecting) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                    if (selected) {
                        Icon(AppIcons.CheckCircle, null, Modifier.size(22.dp), tint = AppColors.Accent)
                    } else {
                        Box(Modifier.size(20.dp).border(1.5.dp, AppColors.TextSecondary.copy(alpha = 0.5f), CircleShape))
                    }
                }
                Spacer(Modifier.width(AppSpace.md))
            }
            Column {
                Text(rule.title, color = AppColors.TextPrimary, fontSize = AppType.Body,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (rule.subtitle.isNotBlank()) {
                    Text(rule.subtitle, color = AppColors.TextSecondary, fontSize = AppType.Caption,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (showDragHandle) {
            Icon(
                AppIcons.List,
                contentDescription = stringResource(R.string.pur_drag),
                modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
                tint = AppColors.TextSecondary
            )
        }
        if (!selecting) {
            Box(Modifier.padding(end = AppSpace.xs)) {
                IconButton(onClick = { menuVisible = true }) {
                    Icon(AppIcons.DotsThreeVertical, stringResource(R.string.rules_item_actions, rule.title),
                        tint = AppColors.TextSecondary)
                }
                AppDropdownMenu(expanded = menuVisible, onDismissRequest = { menuVisible = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, onClick = {
                        menuVisible = false
                        onClick()
                    })
                    DropdownMenuItem(text = { Text(stringResource(R.string.delete), color = AppColors.Destructive) }, onClick = {
                        menuVisible = false
                        onDelete()
                    })
                }
            }
        }
    }
}

internal suspend fun saveRuleChange(context: Context, change: suspend () -> Unit): Boolean = try {
    change()
    true
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    Toast.makeText(context, R.string.rules_change_failed, Toast.LENGTH_SHORT).show()
    false
}

// ─── 净化规则 ────────────────────────────────────────────────

@Composable
internal fun ReplacementRulesManagementDetail(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val rules by viewModel.replacementLibrary.collectAsState(initial = emptyList())
    var editingRule by remember { mutableStateOf<ReplacementRule?>(null) }
    val export = rememberRuleExporter("application/json")
    val import = rememberRuleImporter { bytes ->
        viewModel.importReplacementRules(bytes.toString(Charsets.UTF_8)) { result ->
            val message = result.fold(
                { context.getString(R.string.rules_replacement_import_result, it.added, it.skipped) },
                { context.getString(R.string.rules_import_failed, context.getString(R.string.txt_toc_import_unknown_format)) }
            )
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val fileName = datedFileName("LUMI-replacement-rules", "json")
    val state by viewModel.replacementDefaults.collectAsState(com.huangder.lumibooks.replacement.BookReplacementRules())
    val scope = rememberCoroutineScope()
    com.huangder.lumibooks.ui.reader.PurificationPage(state, onBack, { action ->
        scope.launch { viewModel.changeDefaults(action) }
    }, { editingRule = it }, { ids -> viewModel.exportReplacementRules(ids) { export(fileName, it.toByteArray()) } }) { select ->
        RuleCommandGrid(listOf(
            RuleCommandSpec(stringResource(R.string.rules_import), AppIcons.DownloadSimple, onClick = import),
            RuleCommandSpec(stringResource(R.string.rules_export_all), AppIcons.UploadSimple, enabled = rules.isNotEmpty()) {
                viewModel.exportReplacementRules(null) { export(fileName, it.toByteArray()) }
            },
            select,
            RuleCommandSpec(stringResource(R.string.rules_toc_help), AppIcons.Info) {
                context.startActivity(Intent(context, ReplacementRuleHelpActivity::class.java))
            }
        ))
    }
    editingRule?.let {
        ReplacementRuleManagementEditor(it, { draft ->
            if (rules.any { rule -> rule.id == draft.id }) viewModel.updateReplacementRule(draft)
            else viewModel.changeDefaults { current -> current.upsert(draft.copy(enabled = draft.defaultOn)) }
        }, onDismiss = { editingRule = null })
    }
}

private fun ReplacementRule.toManaged(): ManagedRule {
    val mapping = "$find → ${replacement.ifEmpty { "∅" }}"
    return ManagedRule(id, name.ifBlank { find }, if (regex) "Regex · $mapping" else mapping)
}

// ─── 目录规则 ────────────────────────────────────────────────

@Composable
internal fun TxtTocRulesManagementPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val model = com.huangder.lumibooks.ui.discovery()
    androidx.compose.runtime.LaunchedEffect(Unit) { model.read(NewFeature.TOC) }
    val context = LocalContext.current
    val custom by viewModel.txtTocCustomRules.collectAsState(initial = emptyList())
    val compat by viewModel.txtTocThirdPartyRules.collectAsState(initial = emptyList())
    val noticeAcknowledged by viewModel.txtTocCompatNoticeAcknowledged.collectAsState(initial = false)
    var compatNoticeVisible by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<TxtTocRule?>(null) }
    val export = rememberRuleExporter("application/json")
    val scriptBadge = stringResource(R.string.txt_toc_compat_badge_script)
    val import = rememberRuleImporter { bytes ->
        viewModel.importTxtTocRules(bytes.toString(Charsets.UTF_8)) { result ->
            val message = result.fold(
                { imported ->
                    context.getString(R.string.txt_toc_import_result, imported.lumiRules.size,
                        imported.thirdPartyRules.size, imported.skipped, imported.scriptIgnored)
                },
                { error -> error.message ?: context.getString(R.string.txt_toc_import_unknown_format) }
            )
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            if (!noticeAcknowledged && result.getOrNull()?.thirdPartyRules?.isNotEmpty() == true) {
                compatNoticeVisible = true
            }
        }
    }
    val fileName = "lumi-txt-toc-rules.json"
    val rulesById = (custom + compat).associateBy { it.managementId }
    fun keysFor(ids: Set<String>): Set<TxtTocRuleKey> = ids.mapNotNull { id ->
        rulesById[id]?.let { TxtTocRuleKey(it.dialect, it.id) }
    }.toSet()
    fun TxtTocRule.toManaged() = ManagedRule(
        managementId, name, chapterRegex + if (hasIgnoredScript) " · $scriptBadge" else ""
    )
    RuleManagementPage(
        title = stringResource(R.string.rules_toc),
        onBack = onBack,
        groups = listOf(
            ManagedRuleGroup(stringResource(R.string.rules_toc_custom_group), custom.map { it.toManaged() }),
            ManagedRuleGroup(stringResource(R.string.rules_toc_compat_group), compat.map { it.toManaged() })
        ),
        onImport = import,
        onExportAll = { viewModel.exportTxtTocRules(null) { export(fileName, it.toByteArray()) } },
        onExportSelected = { ids -> viewModel.exportTxtTocRules(keysFor(ids)) { export(fileName, it.toByteArray()) } },
        onDelete = { ids -> viewModel.deleteTxtTocRules(keysFor(ids)) },
        onEdit = { id -> editingRule = rulesById[id] },
        onMove = { id, delta -> rulesById[id]?.let { viewModel.moveTxtTocRule(it, delta) } },
        onHelp = { context.startActivity(Intent(context, TxtTocRuleHelpActivity::class.java)) },
        footer = stringResource(R.string.txt_toc_compat_description),
        extraCommands = listOf(
            RuleCommandSpec(stringResource(R.string.txt_toc_compat_import_preset), AppIcons.Archive) {
                viewModel.importTxtTocCompatibilityPreset { result ->
                    val message = result.fold(
                        { count ->
                            if (count > 0 && !noticeAcknowledged) compatNoticeVisible = true
                            context.getString(R.string.txt_toc_compat_preset_result, count)
                        },
                        { error -> error.message ?: context.getString(R.string.txt_toc_import_unknown_format) }
                    )
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        )
    ) {
        editingRule?.let {
            TxtTocRuleManagementEditor(it, viewModel::updateTxtTocRule, onDismiss = { editingRule = null })
        }
        if (compatNoticeVisible && !noticeAcknowledged) {
            LiquidGlassAlertDialog(
                onDismissRequest = { compatNoticeVisible = false },
                titleText = stringResource(R.string.txt_toc_compat_notice_title),
                text = { Text(stringResource(R.string.txt_toc_compat_notice_body), color = AppColors.TextSecondary) },
                actions = listOf(
                    AppDialogAction(stringResource(R.string.txt_toc_compat_notice_confirm), {
                        compatNoticeVisible = false
                        viewModel.acknowledgeTxtTocCompatNotice()
                    }, AppDialogActionRole.Primary),
                    AppDialogAction(stringResource(R.string.cancel), { compatNoticeVisible = false }, AppDialogActionRole.Cancel)
                )
            )
        }
    }
}

private val TxtTocRule.managementId: String get() = "${dialect.name}:$id"

// ─── 高亮规则 ────────────────────────────────────────────────

@Composable
internal fun HighlightRulesManagementPage(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val fonts by viewModel.ruleEditorFonts.collectAsState(initial = emptyList())
    var editingRule by remember { mutableStateOf<HighlightRule?>(null) }
    val rules by viewModel.highlightRules.collectAsState(initial = emptyList())
    var preview by remember { mutableStateOf<Pair<ByteArray, HighlightRuleImportAnalysis>?>(null) }
    val exportJson = rememberRuleExporter("application/json")
    val exportZip = rememberRuleExporter("application/zip")
    val import = rememberRuleImporter { bytes ->
        runCatching { viewModel.analyzeHighlightImport(bytes) }
            .onSuccess { preview = bytes to it }
            .onFailure { error ->
                Toast.makeText(context, context.getString(R.string.highlight_rules_import_failed,
                    error.message ?: context.getString(R.string.error)), Toast.LENGTH_LONG).show()
            }
    }
    fun export(ids: Set<String>?, zip: Boolean) {
        scope.launch {
            val bytes = viewModel.exportHighlightRules(ids, zip)
            val name = datedFileName("LUMI-highlight-rules", if (zip) "zip" else "json")
            if (zip) exportZip(name, bytes) else exportJson(name, bytes)
        }
    }
    fun runImport(bytes: ByteArray, replace: Boolean) {
        scope.launch {
            runCatching { viewModel.importHighlightRules(bytes, replace) }
                .onSuccess { result ->
                    Toast.makeText(context, context.getString(R.string.highlight_rules_import_result,
                        result.imported, result.skipped, result.renamedConflicts), Toast.LENGTH_LONG).show()
                }
                .onFailure { error ->
                    Toast.makeText(context, context.getString(R.string.highlight_rules_import_failed,
                        error.message ?: context.getString(R.string.error)), Toast.LENGTH_LONG).show()
                }
        }
    }
    val exportSelectedZipLabel = stringResource(R.string.rules_export_selected_zip)
    RuleManagementPage(
        title = stringResource(R.string.rules_highlight),
        onBack = onBack,
        description = stringResource(R.string.rules_highlight_desc),
        groups = listOf(ManagedRuleGroup(null, rules.map(HighlightRule::toManaged))),
        onImport = import,
        onExportAll = { export(null, false) },
        onExportSelected = { export(it, false) },
        onDelete = viewModel::deleteHighlightRules,
        onEdit = { id -> editingRule = rules.firstOrNull { it.id == id } },
        onMove = viewModel::moveHighlightRule,
        footer = stringResource(R.string.highlight_rules_compat_notice),
        extraCommands = listOf(
            RuleCommandSpec(stringResource(R.string.rules_highlight_export_zip), AppIcons.Archive,
                enabled = rules.isNotEmpty()) { export(null, true) }
        ),
        extraSelectionCommands = { ids ->
            listOf(RuleCommandSpec(exportSelectedZipLabel, AppIcons.Archive) { export(ids, true) })
        }
    ) {
        editingRule?.let { rule ->
            HighlightRuleEditorSheet(
                rule = rule,
                backdrop = LocalLiquidGlassBackdrop.current,
                customFonts = fonts,
                onDismiss = { editingRule = null },
                onSave = { updated -> scope.launch { saveRuleChange(context) { viewModel.updateHighlightRule(updated) } } }
            )
        }
        preview?.let { (bytes, analysis) ->
            LiquidGlassAlertDialog(
                onDismissRequest = { preview = null },
                titleText = stringResource(R.string.highlight_rules_import_preview),
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.highlight_rules_import_valid, analysis.supported), color = AppColors.TextPrimary)
                        Text(stringResource(R.string.highlight_rules_import_duplicate, analysis.duplicates), color = AppColors.TextSecondary)
                        Text(stringResource(R.string.highlight_rules_import_conflict, analysis.conflicts), color = AppColors.TextSecondary)
                        Text(stringResource(R.string.highlight_rules_import_unsupported, analysis.unsupported), color = AppColors.TextSecondary)
                    }
                },
                actions = listOf(
                    AppDialogAction(stringResource(R.string.highlight_rules_import_keep), {
                        preview = null
                        runImport(bytes, false)
                    }),
                    AppDialogAction(stringResource(R.string.highlight_rules_import_replace), {
                        preview = null
                        runImport(bytes, true)
                    }, AppDialogActionRole.Secondary),
                    AppDialogAction(stringResource(R.string.cancel), { preview = null }, AppDialogActionRole.Cancel)
                )
            )
        }
    }
}

private fun HighlightRule.toManaged() = ManagedRule(id, name.ifBlank { pattern }, pattern)
