package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.ui.NewFeature

import com.huangder.lumibooks.ui.components.GlassActionRow
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.TransformOrigin
import com.huangder.lumibooks.ui.animation.LumiMotion
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import com.huangder.lumibooks.ui.settings.DetailPage
import com.huangder.lumibooks.ui.settings.RuleCommandSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.replacement.*
import com.huangder.lumibooks.ui.components.*
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.*
import java.util.UUID
import androidx.compose.ui.graphics.Color

private typealias ChangeRules = ((BookReplacementRules) -> BookReplacementRules) -> Unit

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PurificationList(
    state: BookReplacementRules, change: ChangeRules,
    edit: (ReplacementRule) -> Unit, export: (Set<String>) -> Unit
) {
    val discovery = com.huangder.lumibooks.ui.discovery()
    LaunchedEffect(Unit) { discovery.read(NewFeature.CLEANUP) }
    var folded by remember { mutableStateOf(emptySet<String>()) }
    val byGroup = remember(state.rules) { state.rules.groupBy { it.group } }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.replacement_enable_book),
                Modifier.weight(1f), color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
            LiquidGlassSwitch(state.enabled, { on -> change { it.copy(enabled = on) } })
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (state.followsDefaults) R.string.pur_follow else R.string.pur_local),
                    Modifier.weight(1f), fontSize = AppType.Caption, color = AppColors.TextSecondary)
                if (!state.followsDefaults) LiquidGlassButton(
                    onClick = { change { it.copy(restoreDefaults = true) } },
                    tintedColor = AppColors.BgGray, contentColor = AppColors.TextPrimary
                ) { Text(stringResource(R.string.pur_reset), fontSize = AppType.BodySmall) }
            }
        }
        for (name in state.orderedGroups()) key(name) {
            val items = byGroup[name].orEmpty()
            val count = items.count { it.enabled }
            val open = name !in folded
            Row(Modifier.fillMaxWidth().clickable { folded = if (open) folded + name else folded - name }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (open) AppIcons.CaretDown else AppIcons.CaretRight, null, Modifier.size(16.dp), tint = AppColors.TextSecondary)
                Text(name.ifEmpty { stringResource(R.string.pur_none) }, Modifier.weight(1f).padding(start = 6.dp),
                    color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$count/${items.size}", color = AppColors.TextSecondary, fontSize = AppType.Caption)
                if (items.isNotEmpty()) TagSelectionIndicator(count == items.size,
                    Modifier.clickable {
                        val on = count != items.size
                        change { s -> s.copy(enabled = s.enabled || on,
                            rules = s.rules.map { if (it.group == name) it.copy(enabled = on) else it }) }
                    }.padding(10.dp), indeterminate = count in 1 until items.size)
            }
            AnimatedVisibility(open) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { rule -> key(rule.id) {
                        val mode = stringResource(if (rule.regex) R.string.replacement_regex else R.string.replacement_plain)
                        val description = if (rule.nestedQuotes) stringResource(R.string.pur_quotes) else listOf(rule.name, mode, mappingDescription(rule))
                            .filter(String::isNotBlank).joinToString(", ")
                        Row(Modifier.fillMaxWidth().background(AppColors.BgGray, RoundedCornerShape(16.dp)).semantics { contentDescription = description }.clickable { edit(rule) }.padding(horizontal = 14.dp).heightIn(min = 50.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(rule.name.ifBlank { rule.find }, Modifier.weight(1f).padding(end = 8.dp),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, color = AppColors.TextPrimary)
                            LiquidGlassSwitch(rule.enabled, { on ->
                                change { it.upsert(rule.copy(enabled = on)).copy(enabled = it.enabled || on) }
                            })
                        }
                    } }
                }
            }
        }
    }
}

private enum class RulePrompt { GROUP, MOVE, DELETE }

@Composable
internal fun PurificationPage(state: BookReplacementRules, back: () -> Unit, change: ChangeRules,
    edit: (ReplacementRule) -> Unit, export: (Set<String>) -> Unit, commands: @Composable (RuleCommandSpec) -> Unit) {
    val discovery = com.huangder.lumibooks.ui.discovery()
    LaunchedEffect(Unit) { discovery.read(NewFeature.CLEANUP) }
    val list = rememberLazyListState()
    val groupDrag = rememberLazyListReorderState<String>(list) { "group:$it" }
    val childDrag = rememberLazyListReorderState<String>(list) { it }
    val haptic = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    var folded by remember { mutableStateOf(emptySet<String>()) }
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var prompt by remember { mutableStateOf<RulePrompt?>(null) }
    var original by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    val groups = state.orderedGroups()
    val preview = childDrag.draftOrder?.let { state.dropRule(childDrag.draggedItem!!, it) } ?: state
    val members = preview.rules.groupBy { it.group }
    val byId = state.rules.associateBy { it.id }
    val selection = picked.orEmpty()
    val latest by rememberUpdatedState(change)
    val latestState by rememberUpdatedState(state)
    fun handle(key: String, child: Boolean = false): Modifier {
        val drag = if (!child) groupDrag else childDrag
        return Modifier.pointerInput(key, drag) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    val order = if (!child) latestState.orderedGroups()
                        else latestState.visibleRuleKeys(folded)
                    // Heading, command grid and selection row precede the collapsed group cards.
                    if (drag.start(key, order, collapsedStart = if (!child) 3 else null)) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDragCancel = { drag.cancel() },
                onDragEnd = {
                    val order = drag.finish(motion)
                    if (child && order != null) folded = folded - order.destination(key).orEmpty()
                    if (order != null) latest { current ->
                        if (!child) current.arrangeGroups(order)
                        else current.dropRule(key, order)
                    }
                }
            ) { event, amount -> event.consume(); drag.dragBy(amount.y) }
        }
    }
    androidx.activity.compose.BackHandler(picked != null && prompt == null) { picked = null }
    var menu by remember { mutableStateOf(false) }
    val enter = if (motion) LumiMotion.MenuEnterMillis else 0
    val exit = if (motion) LumiMotion.MenuExitMillis else 0
    androidx.activity.compose.BackHandler(menu || prompt != null) { menu = false; prompt = null }
    DetailPage(stringResource(R.string.rules_replacement), back, lazyState = list, overlay = {
        if (menu) Box(Modifier.fillMaxSize().clickable(indication = null,
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { menu = false })
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(AppSpace.page), contentAlignment = Alignment.BottomEnd) {
            androidx.compose.animation.AnimatedVisibility(menu, modifier = Modifier.padding(bottom = 68.dp),
                enter = fadeIn(tween(enter)) + scaleIn(tween(enter), .72f, TransformOrigin(1f, 1f)),
                exit = fadeOut(tween(exit)) + scaleOut(tween(exit), .8f, TransformOrigin(1f, 1f))) {
                LiquidGlassSurface(role = AppSurfaceRole.Control, shape = AppRoundedCornerShape(20.dp),
                    fallbackColor = AppColors.CardBg, contentScrimColor = AppColors.CardBg.copy(alpha = .92f),
                    modifier = Modifier.widthIn(max = 260.dp)) {
                    Column(Modifier.width(IntrinsicSize.Max).padding(6.dp).verticalScroll(rememberScrollState())) {
                        for (label in listOf(R.string.replacement_new, R.string.pur_add)) {
                            Text(stringResource(label), color = AppColors.TextPrimary,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    menu = false
                                    if (label == R.string.pur_add) {
                                        original = ""
                                        name = ""
                                        prompt = RulePrompt.GROUP
                                    } else edit(ReplacementRule(UUID.randomUUID().toString(), enabled = false))
                                }.padding(horizontal = 22.dp, vertical = 14.dp))
                        }
                    }
                }
            }
            LiquidGlassIconButton(AppIcons.Plus, stringResource(R.string.replacement_add),
                { menu = !menu }, size = 56.dp, iconSize = 26.dp, normalContainerColor = AppColors.BgGray)
        }
        AnimatedContent(prompt, transitionSpec = {
            fadeIn(tween(enter)) togetherWith fadeOut(tween(exit)) using null
        }, label = "rulePrompt") { shown ->
            if (shown == null) return@AnimatedContent
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .25f))
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) { prompt = null })
            Box(Modifier.fillMaxSize().imePadding().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
                LiquidGlassSurface(role = AppSurfaceRole.Control, shape = AppRoundedCornerShape(24.dp),
                    fallbackColor = AppColors.CardBg, contentScrimColor = AppColors.CardBg.copy(alpha = .92f),
                    modifier = Modifier.animateEnterExit(enter = scaleIn(tween(enter), .92f),
                        exit = scaleOut(tween(exit), .96f)).widthIn(max = 360.dp).fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
                        if (shown == RulePrompt.GROUP) Row(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(if (original.isBlank()) R.string.pur_add else R.string.rename),
                                Modifier.weight(1f), color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                            if (original.isNotEmpty()) LiquidGlassIconButton(
                                AppIcons.TrashSimple, stringResource(R.string.delete), {
                                    val old = original
                                    change { s -> s.copy(groups = s.groups - old,
                                        rules = s.rules.map { if (it.group == old) it.copy(group = "") else it }) }
                                    prompt = null
                                }, size = 36.dp, iconSize = 17.dp, contentColor = AppColors.Destructive,
                                normalContainerColor = AppColors.BgGray
                            )
                        }
                        Column(Modifier.fillMaxWidth()) {
                            when (shown) {
                                RulePrompt.GROUP -> LumiTextField(name, { name = it }, Modifier.fillMaxWidth())
                                RulePrompt.MOVE -> (groups + "").distinct().forEach { dest ->
                                    Text(dest.ifBlank { stringResource(R.string.pur_none) }, Modifier.fillMaxWidth().clickable {
                                        change { s -> s.copy(rules = s.rules.map { if (it.id in selection) it.copy(group = dest) else it }) }
                                        picked = null
                                        prompt = null
                                    }.padding(12.dp))
                                }
                                RulePrompt.DELETE -> Text(stringResource(R.string.pur_confirm))
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        AppDialogActions(buildList {
                            if (shown == RulePrompt.GROUP) {
                                add(AppDialogAction(stringResource(R.string.save), {
                                    val next = name.trim()
                                    val old = original
                                    change { s -> s.copy(groups = s.groups - old + next,
                                        groupOrder = s.orderedGroups().map { if (old.isNotEmpty() && it == old) next else it },
                                        rules = s.rules.map { if (old.isNotEmpty() && it.group == old) it.copy(group = next) else it }) }
                                    prompt = null
                                }, enabled = name.isNotBlank() && name.trim() !in groups))
                            }
                            if (shown == RulePrompt.DELETE) add(AppDialogAction(stringResource(R.string.delete), {
                                change { s -> s.copy(rules = s.rules.filterNot { it.id in selection }) }
                                picked = null
                                prompt = null
                            }, AppDialogActionRole.Destructive, tintedColor = AppColors.Destructive,
                                contentColor = AppColors.OnAccent))
                            add(AppDialogAction(stringResource(R.string.cancel), { prompt = null },
                                AppDialogActionRole.Cancel, tintedColor = AppColors.BgGray, contentColor = AppColors.TextPrimary))
                        })
                    }
                }
            }
        }
    }, lazyBody = {
        item("commands") {
            val label = if (picked == null) stringResource(R.string.rules_select)
                else stringResource(R.string.done) + " (${selection.size})"
            commands(RuleCommandSpec(label,
                AppIcons.CheckCircle, enabled = picked != null || byId.isNotEmpty()) {
                picked = if (picked == null) emptySet() else null
            })
        }
        item("selection") {
            Column(Modifier.padding(bottom = AppSpace.md)) {
                AnimatedVisibility(picked != null, enter = expandVertically(tween(enter)) + fadeIn(tween(enter)),
                    exit = shrinkVertically(tween(exit)) + fadeOut(tween(exit))) {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = AppSpace.page).padding(top = 10.dp)) {
                        val gap = 6.dp
                        val size = 44.dp
                        val labelWidth = ((maxWidth - size * 3 - gap * 4) / 2).coerceAtLeast(68.dp)
                        val labelButton = Modifier.widthIn(min = labelWidth).heightIn(min = size)
                        GlassActionRow(Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                            verticalAlignment = Alignment.CenterVertically) {
                            val all = selection == byId.keys
                            val enabled = selection.isNotEmpty()
                            LiquidGlassButton(onClick = { picked = if (all) emptySet() else byId.keys },
                                modifier = labelButton, compact = true, tintedColor = AppColors.CardBg, contentColor = AppColors.TextPrimary) {
                                Text(stringResource(if (all) R.string.rules_select_none else R.string.rules_select_all),
                                    fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium)
                            }
                            LiquidGlassButton(onClick = { picked = byId.keys - selection },
                                modifier = labelButton, compact = true, tintedColor = AppColors.CardBg, contentColor = AppColors.TextPrimary) {
                                Text(stringResource(R.string.pur_invert), fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium)
                            }
                            LiquidGlassIconButton(AppIcons.Folder, stringResource(R.string.pur_group),
                                { prompt = RulePrompt.MOVE }, size = size, iconSize = 21.dp,
                                normalContainerColor = AppColors.CardBg, enabled = enabled)
                            LiquidGlassIconButton(AppIcons.UploadSimple, stringResource(R.string.rules_export_selected),
                                { export(selection) }, size = size, iconSize = 21.dp,
                                normalContainerColor = AppColors.CardBg, enabled = enabled)
                            LiquidGlassIconButton(AppIcons.TrashSimple, stringResource(R.string.rules_delete_selected),
                                { prompt = RulePrompt.DELETE }, size = size, iconSize = 21.dp,
                                normalContainerColor = AppColors.CardBg, contentColor = AppColors.Destructive, enabled = enabled)
                        }
                    }
                }
            }
        }
        for (group in groupDrag.draftOrder ?: groups) {
            val rules = members[group].orEmpty()
            val open = group !in folded && groupDrag.draggedItem == null
            item("group:$group") {
                Row(reorderableItemMotion(group, groupDrag, motion).padding(horizontal = AppSpace.page, vertical = 4.dp)
                    .fillMaxWidth().background(AppColors.BgGray, RoundedCornerShape(18.dp))
                    .then(handle(group)).clickable { folded = if (group in folded) folded - group else folded + group }
                    .heightIn(min = 52.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (open) AppIcons.CaretDown else AppIcons.CaretRight, null, Modifier.size(16.dp), tint = AppColors.TextSecondary)
                    Text(group.ifBlank { stringResource(R.string.pur_none) }, Modifier.weight(1f).padding(start = 6.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, color = AppColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(rules.size.toString(), color = AppColors.TextSecondary, fontSize = AppType.Caption)
                    if (group.isNotBlank()) Icon(AppIcons.DotsThreeVertical, stringResource(R.string.rename),
                        Modifier.clickable { original = group; name = group; prompt = RulePrompt.GROUP }
                            .padding(10.dp).size(18.dp), tint = AppColors.TextSecondary)
                }
            }
            val visible = if (open) rules else rules.filter { "child:${it.id}" == childDrag.draggedItem }
            items(visible.map { it.id }, key = { "child:$it" }) { id ->
                    val rule = byId.getValue(id)
                    val rowMotion = if (motion && !childDrag.isFloating("child:$id")) Modifier.animateItem()
                        else reorderableItemMotion("child:$id", childDrag, motion)
                    Row(rowMotion.padding(horizontal = AppSpace.page, vertical = 4.dp)
                        .fillMaxWidth().background(AppColors.CardBg, RoundedCornerShape(14.dp))
                        .clickable {
                            if (picked == null) edit(rule)
                            else picked = if (id in selection) selection - id else selection + id
                        }.heightIn(min = 52.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(rule.name.ifBlank { rule.find }, Modifier.weight(1f).padding(end = 6.dp),
                            color = AppColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (picked != null) TagSelectionIndicator(id in selection)
                        Icon(AppIcons.List, stringResource(R.string.pur_drag),
                            Modifier.then(handle("child:$id", child = true)).padding(14.dp).size(20.dp), tint = AppColors.TextSecondary)
                    }
            }
        }
        item("bottomSpace") { Spacer(Modifier.height(80.dp)) }
    }) {}
}
