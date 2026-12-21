package com.huangder.lumibooks.ui.settings

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.data.backup.*
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.components.*
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.*
import kotlinx.coroutines.CancellationException

private enum class BackupPage { OPTIONS, FOLDERS, BOOKS }

private val BookBackupMode.label get() = when (this) {
    BookBackupMode.NONE -> R.string.backup_none
    BookBackupMode.ALL -> R.string.backup_all_books
    BookBackupMode.INTERNAL -> R.string.backup_internal
    BookBackupMode.CUSTOM -> R.string.backup_custom
}

@Composable
internal fun ScheduledScopeRow(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(BackupScope.read(context, true)) }
    var open by remember { mutableStateOf(false) }
    val labels = listOfNotNull(
        stringResource(R.string.backup_scope_reading).takeIf { saved.reading },
        stringResource(R.string.backup_scope_settings).takeIf { saved.settings },
        stringResource(saved.mode.label).takeIf { saved.books }
    )
    SettingsNavigationRow(stringResource(R.string.backup_contents_title), labels.joinToString(" · "),
        searchLabel = R.string.backup_contents_title, newFeature = NewFeature.BACKUP_SELECTION) { open = true }
    if (open) BackupOptionsSheet(viewModel, true, { open = false }) {
        saved = BackupScope.read(context, true)
        open = false
    }
}

@Composable
internal fun BackupOptionsSheet(
    viewModel: SettingsViewModel, scheduled: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit
) {
    val context = LocalContext.current
    var scope by remember { mutableStateOf(BackupScope.read(context, scheduled)) }
    var catalog by remember { mutableStateOf<BackupCatalog?>(null) }
    var failed by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var folder by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(viewModel) {
        try { catalog = viewModel.backupCatalog() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    val data = catalog
    val selected = remember(data, scope.mode, scope.selection) { data?.books.orEmpty().filter(scope::selects) }
    fun size(bytes: Long?) = bytes?.let { Formatter.formatShortFileSize(context, it) } ?: if (failed) "—" else "…"
    val bookBytes = remember(selected) { selected.sumOf { it.bytes } }
    val total = data?.let { bookBytes + (if (scope.reading) it.readingBytes else 0L) +
        (if (scope.settings) it.settingsBytes else 0L) }
    val valid = !scope.isEmpty && (scope.mode != BookBackupMode.CUSTOM ||
        scope.selection.folderIds.isNotEmpty() || scope.selection.included.isNotEmpty()) &&
        (scope.reading || scope.settings || scheduled || data == null || selected.isNotEmpty())
    fun back() {
        when {
            folder != null -> folder = null
            picker -> { picker = false; query = "" }
            else -> onDismiss()
        }
    }
    val page = when {
        !picker || data == null -> BackupPage.OPTIONS
        folder == null -> BackupPage.FOLDERS
        else -> BackupPage.BOOKS
    }
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val sizeSpec = VisualMotion.physical<androidx.compose.ui.unit.IntSize>(VisualMotion.Feel.Soft, motion)
    val chosenSize = stringResource(R.string.backup_selected_size, selected.size, size(data?.let { bookBytes }))
    val done: () -> Unit = { picker = false; folder = null; query = "" }

    LiquidGlassDialog(
        onDismissRequest = { back() },
        alignment = Alignment.BottomCenter,
        shape = AppRoundedCornerShape(AppPresentation.SheetCorner),
        animateInHost = true,
        contentScrimColor = AppColors.WindowBg.copy(alpha = .82f)
    ) {
        BackHandler(enabled = picker) { back() }
        Column(Modifier.fillMaxWidth().heightIn(max = appSheetMaxHeight())
            .navigationBarsPadding().padding(horizontal = AppSpace.md).padding(bottom = AppSpace.sm)) {
            // The 52 dp header contributes 4 dp above its 44 dp controls.
            AppSheetHeader(
                modifier = Modifier.padding(horizontal = AppSpace.xs).padding(top = AppSpace.lg - AppSpace.xs),
                title = when (page) {
                    BackupPage.OPTIONS -> stringResource(if (scheduled) R.string.scheduled_backup else R.string.backup_contents_title)
                    BackupPage.FOLDERS -> stringResource(R.string.backup_custom)
                    BackupPage.BOOKS -> data?.folders?.get(folder) ?: stringResource(R.string.backup_ungrouped)
                },
                onClose = onDismiss,
                onBack = if (picker) { { back() } } else null,
                onConfirm = if (picker) done else null
            )
            // Only the middle pane is resized. The footer remains pinned to the bottom
            // while the surface follows the measured height, including interrupted changes.
            AnimatedContent(
                targetState = page to folder,
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false).clipToBounds(),
                transitionSpec = {
                    val direction = if (targetState.first > initialState.first) 1 else -1
                    val enter = if (motion) fadeIn(VisualMotion.tween(200)) +
                        slideInHorizontally(VisualMotion.tween(250)) { direction * it / 8 }
                    else EnterTransition.None
                    val exit = if (motion) fadeOut(VisualMotion.tween(130)) +
                        slideOutHorizontally(VisualMotion.tween(190)) { -direction * it / 8 }
                    else ExitTransition.None
                    (enter togetherWith exit).using(SizeTransform(clip = true) { _, _ -> sizeSpec })
                },
                label = "backupPage"
            ) { (current, currentFolder) ->
                val pane = Modifier.fillMaxWidth().animateContentSize(sizeSpec)
                if (current == BackupPage.OPTIONS) {
                    LazyColumn(pane, contentPadding = PaddingValues(vertical = AppSpace.sm)) {
                        item {
                            GroupedCard(horizontalPadding = 0.dp) {
                                LumiSwitchRow(stringResource(R.string.backup_scope_reading),
                                    scope.reading, { scope = scope.copy(reading = it) },
                                    subtitle = size(data?.readingBytes) + " · " + stringResource(R.string.backup_scope_reading_detail))
                                GroupedRowDivider()
                                LumiSwitchRow(stringResource(R.string.backup_scope_settings),
                                    scope.settings, { scope = scope.copy(settings = it) },
                                    subtitle = size(data?.settingsBytes) + " · " + stringResource(R.string.backup_scope_settings_detail))
                            }
                        }
                        item {
                            Text(stringResource(R.string.backup_scope_books),
                                Modifier.padding(start = AppSpace.md, top = AppSpace.md, bottom = AppSpace.sm),
                                color = AppColors.TextSecondary, fontSize = AppType.Footnote, fontWeight = FontWeight.Medium)
                            GroupedCard(horizontalPadding = 0.dp) {
                                BookBackupMode.entries.forEachIndexed { index, mode ->
                                    if (index > 0) GroupedRowDivider()
                                    val selectedMode = scope.mode == mode
                                    val custom = mode == BookBackupMode.CUSTOM
                                    val choose = {
                                        scope = scope.copy(books = mode != BookBackupMode.NONE, mode = mode)
                                        if (custom && data != null) picker = true
                                    }
                                    LumiCheckRow(stringResource(mode.label), selectedMode, choose,
                                        enabled = !custom || data != null,
                                        subtitle = if (selectedMode && mode == BookBackupMode.INTERNAL)
                                            stringResource(R.string.backup_internal_hint) else null)
                                }
                            }
                        }
                    }
                } else if (data != null) {
                    BookPicker(data, scope.selection, currentFolder, query, { folder = it }, { query = it },
                        pane) { scope = scope.copy(selection = it) }
                }
            }
            Column(Modifier.fillMaxWidth().animateContentSize(sizeSpec, alignment = Alignment.BottomCenter)) {
                GroupedRowDivider()
                if (scope.books) LumiMorphText(chosenSize, Modifier.padding(horizontal = AppSpace.md).padding(top = AppSpace.sm),
                    color = AppColors.TextSecondary, fontSize = AppType.Caption)
                val warning = !valid && !picker
                LumiMorphText(when {
                    warning -> stringResource(if (scope.isEmpty) R.string.backup_scope_required else R.string.backup_select_prompt)
                    failed -> stringResource(R.string.backup_estimate_failed)
                    else -> stringResource(R.string.backup_total_estimate, size(total))
                }, Modifier.padding(horizontal = AppSpace.md, vertical = AppSpace.sm),
                    color = if (warning) AppColors.Destructive else AppColors.TextPrimary,
                    fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, maxLines = 2, softWrap = true)
                if (!picker) LiquidGlassTextButton(
                    stringResource(if (scheduled) R.string.save else R.string.backup_export_now),
                    onClick = { scope.save(context, scheduled); onConfirm() },
                    modifier = Modifier.fillMaxWidth().height(48.dp), enabled = valid, tintedColor = AppColors.Accent
                )
            }
        }
    }
}

@Composable
private fun BookPicker(
    data: BackupCatalog, choice: BookSelection, folder: String?, query: String,
    open: (String?) -> Unit, search: (String) -> Unit, modifier: Modifier, update: (BookSelection) -> Unit
) {
    val names = data.folders + (UNGROUPED_BOOKS to stringResource(R.string.backup_ungrouped))
    val groups = remember(data) { data.books.flatMap { book -> book.groups.map { it to book } }
        .groupBy({ it.first }, { it.second }) }
    val visible = remember(data, folder, query) {
        (if (folder == null) data.books else groups[folder].orEmpty()).filter {
            it.title.contains(query.trim(), true) || it.author.contains(query.trim(), true)
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(folder, query) { list.scrollToItem(0) }
    Column(modifier) {
        LumiTextField(query, search, Modifier.fillMaxWidth().padding(top = AppSpace.sm), singleLine = true,
            placeholder = { Text(stringResource(R.string.backup_search_books), color = AppColors.TextSecondary) })
        Row(Modifier.fillMaxWidth().padding(vertical = AppSpace.sm), horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
            listOf(R.string.select_all, R.string.backup_invert, R.string.backup_clear).forEach { action ->
                LiquidGlassTextButton(stringResource(action), modifier = Modifier.weight(1f).height(44.dp), onClick = {
                    val ids = visible.mapTo(mutableSetOf()) { it.id }
                    val add = when (action) {
                        R.string.select_all -> ids
                        R.string.backup_invert -> visible.filterNot(choice::contains).mapTo(mutableSetOf()) { it.id }
                        else -> emptySet()
                    }
                    update(if (query.isBlank() && folder == null && action == R.string.backup_clear) BookSelection()
                        else if (query.isBlank() && folder != null && action != R.string.backup_invert)
                            choice.folder(folder, visible, action == R.string.select_all)
                        else choice.copy(included = (choice.included - ids) + add,
                            excluded = (choice.excluded - ids) + (ids - add)))
                })
            }
        }
        LazyColumn(state = list, modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
            if (folder == null && query.isBlank()) {
                item { Text(stringResource(R.string.backup_dynamic_hint), fontSize = AppType.Caption,
                    color = AppColors.TextSecondary, modifier = Modifier.padding(bottom = 8.dp)) }
                items(names.keys.sortedBy { names[it] }, key = { "group:$it" }) { id ->
                    val members = groups[id].orEmpty()
                    val count = members.count(choice::contains)
                    val checked = id in choice.folderIds
                    val state = when {
                        checked && count == members.size -> ToggleableState.On
                        count > 0 || checked -> ToggleableState.Indeterminate
                        else -> ToggleableState.Off
                    }
                    Row(Modifier.fillMaxWidth().lumiGroupedSurface(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).triStateToggleable(state, role = Role.Checkbox,
                            onClick = { update(choice.folder(id, members, !checked)) }), contentAlignment = Alignment.Center) {
                            TagSelectionIndicator(state == ToggleableState.On,
                                indeterminate = state == ToggleableState.Indeterminate)
                        }
                        LumiNavigationRow(names.getValue(id), { open(id) }, modifier = Modifier.weight(1f),
                            value = "$count/${members.size}", icon = AppIcons.Folder)
                    }
                }
            } else {
                if (visible.isEmpty()) item { Text(stringResource(R.string.backup_empty), color = AppColors.TextSecondary) }
                items(visible, key = { it.id }) { book ->
                    val checked = choice.contains(book)
                    Row(Modifier.fillMaxWidth().lumiGroupedSurface()
                        .toggleable(checked, role = Role.Checkbox) { update(choice.toggle(book)) }
                        .padding(AppSpace.md), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                        LumiCheckbox(checked, null)
                        Column(Modifier.weight(1f)) {
                            Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontSize = AppType.Body, color = AppColors.TextPrimary)
                            Text(book.author, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontSize = AppType.Caption, color = AppColors.TextSecondary)
                        }
                        Text(Formatter.formatShortFileSize(LocalContext.current, book.bytes),
                            color = AppColors.TextSecondary, fontSize = AppType.Caption)
                    }
                }
            }
        }
    }
}
