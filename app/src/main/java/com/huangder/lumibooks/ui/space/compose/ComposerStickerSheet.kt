package com.huangder.lumibooks.ui.space.compose

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.animation.AppEasing
import com.huangder.lumibooks.ui.animation.LumiMotion
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.stickers.DieCutSticker
import com.huangder.lumibooks.ui.space.stickers.ImportedSticker
import com.huangder.lumibooks.ui.space.stickers.SpaceSticker
import com.huangder.lumibooks.ui.space.stickers.SpaceStickerCatalog
import com.huangder.lumibooks.ui.space.stickers.StickerPayload
import com.huangder.lumibooks.ui.space.stickers.stickerAssetModel
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Rows of stickers the tray shows before it scrolls (one full 16-sticker category on phones). */
private const val TRAY_ROWS = 4
private val TrayPadding = AppSpace.sm
private val TabCell = 44.dp
private val TabGap = 6.dp
private val TabIcon = 28.dp
private val TabPillShape = RoundedCornerShape(14.dp)

/**
 * The sticker sheet: a tray of stickers laid on a piece of the wall, and the category tabs at the
 * bottom inside the sheet (icons only). Tap a sticker to drop it in the middle of the wall;
 * long-press (or flick it upward once the tray is scrolled to the end) to drag it out. While
 * dragging, the sheet slides out of the way and the parent draws the floating sticker.
 */
@Composable
internal fun ComposerStickerSheet(
    visible: Boolean,
    title: String,
    stickers: List<SpaceSticker>,
    unlocked: Boolean,
    recentIds: List<String>,
    imported: List<ImportedSticker>,
    showMine: Boolean,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    motion: Boolean,
    onPick: (StickerPayload) -> Unit,
    onLockedPick: (SpaceSticker) -> Unit,
    onDragOutStart: (StickerPayload, Offset, ImageBitmap?) -> Unit,
    onDragOut: (Offset) -> Unit,
    onDragOutEnd: (Offset) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = rememberTrayPalette(colors)
    val haptics = LocalHapticFeedback.current

    // Drag-out: the sheet slides almost out of sight while a sticker is in flight.
    val away = remember { Animatable(0f) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragPhase by remember { mutableIntStateOf(DRAG_IDLE) }
    LaunchedEffect(dragPhase, visible) {
        when {
            dragPhase == DRAG_ACTIVE -> {
                if (motion) away.animateTo(1f, spring(dampingRatio = 1f, stiffness = 520f)) else away.snapTo(1f)
            }
            dragPhase == DRAG_ENDED && visible -> {
                // The parent normally closes the sheet on release; if it keeps it open, come back.
                delay(150)
                draggingKey = null
                dragPhase = DRAG_IDLE
                if (motion) away.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 380f)) else away.snapTo(0f)
            }
        }
    }

    val collections = rememberStickerCollections()
    var target by remember { mutableStateOf(FAVORITES) }
    var organizing by remember { mutableStateOf(false) }
    val pickState = rememberUpdatedState(onPick)
    val lockedState = rememberUpdatedState(onLockedPick)
    val startState = rememberUpdatedState(onDragOutStart)
    val moveState = rememberUpdatedState(onDragOut)
    val endState = rememberUpdatedState(onDragOutEnd)
    val actions = remember {
        TrayActions(
            tap = { cell ->
                when {
                    organizing -> collections.toggle(target, cell.key)
                    cell.locked && cell.payload is StickerPayload.Catalog -> lockedState.value(cell.payload.sticker)
                    else -> pickState.value(cell.payload)
                }
            },
            dragStart = { cell, at, preview ->
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                draggingKey = cell.key
                dragPhase = DRAG_ACTIVE
                startState.value(cell.payload, at, preview)
            },
            drag = { at -> moveState.value(at) },
            dragEnd = { at ->
                dragPhase = DRAG_ENDED
                endState.value(at)
            }
        )
    }

    // Tabs: 最近, 我的 (official only), then one per category that has stickers.
    val tabs = remember(stickers, showMine) {
        buildList {
            add(TrayTab.Recent)
            add(TrayTab.Saved)
            if (showMine) add(TrayTab.Mine)
            val firstByCategory = LinkedHashMap<String, SpaceSticker>()
            stickers.forEach { firstByCategory.putIfAbsent(it.category, it) }
            val ordered = SpaceStickerCatalog.CATEGORIES.filter { it in firstByCategory } +
                firstByCategory.keys.filter { it !in SpaceStickerCatalog.CATEGORIES }
            ordered.forEach { add(TrayTab.Category(it, firstByCategory.getValue(it))) }
        }
    }
    val catalogById = remember(stickers) { stickers.associateBy { it.id } }
    val importedById = remember(imported) { imported.associateBy { it.id } }
    val recentCells = remember(recentIds, catalogById, importedById, unlocked) {
        recentIds.distinct().mapNotNull { id ->
            catalogById[id]?.let { catalogCell(it, unlocked) } ?: importedById[id]?.let { importedCell(it) }
        }
    }
    // Chosen once per opening: recent stickers if there are any, else the first category.
    var selectedKey by remember { mutableStateOf<String?>(null) }
    val defaultTab = remember(tabs) {
        if (recentCells.isNotEmpty()) TrayTab.Recent else tabs.firstOrNull { it is TrayTab.Category } ?: TrayTab.Recent
    }
    val currentTab = tabs.firstOrNull { it.key == selectedKey } ?: defaultTab

    SpaceSheetScaffold(
        visible = visible,
        title = title,
        colors = colors,
        glass = glass,
        onDismiss = onDismiss,
        headerActions = {
            com.huangder.lumibooks.ui.components.LiquidGlassTextButton(
                stringResource(if (organizing) R.string.space_done else R.string.space_organize),
                onClick = {
                    organizing = !organizing
                    if (!organizing) selectedKey = TrayTab.Saved.key
                    else if (currentTab == TrayTab.Saved && collections.packs[target].isNullOrEmpty()) {
                        selectedKey = tabs.firstOrNull { it is TrayTab.Category }?.key
                    }
                },
                modifier = Modifier.height(44.dp)
            )
        },
        away = { away.value }
    ) {
        if (organizing || currentTab == TrayTab.Saved) {
            PackBar(collections, target) { target = it }
        }
        val membership = collections.packs[target].orEmpty()
        // The tray is sized to its rows, so the sheet wraps it with no empty band underneath;
        // when the sheet is capped the tray gives way and scrolls.
        BoxWithConstraints(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = AppSpace.md)
        ) {
            val columns = maxOf(4, (maxWidth / 96.dp).toInt())
            val cell = (maxWidth - TrayPadding * 2) / columns
            val trayHeight = cell * TRAY_ROWS + TrayPadding * 2
            ComposerPreviewFrame(colors = colors, dashed = false, modifier = Modifier.fillMaxWidth().height(trayHeight)) {
                AnimatedContent(
                    targetState = currentTab,
                    contentKey = { it.key },
                    transitionSpec = {
                        val from = tabs.indexOfFirst { it.key == initialState.key }
                        val to = tabs.indexOfFirst { it.key == targetState.key }
                        val dir = if (to >= from) 1 else -1
                        when {
                            colors.eInk -> EnterTransition.None togetherWith ExitTransition.None
                            !motion -> fadeIn(tween(100)) togetherWith fadeOut(tween(100))
                            else -> (slideInHorizontally(tween(220, easing = AppEasing.Smooth)) { dir * it / 5 } +
                                fadeIn(tween(180))) togetherWith
                                (slideOutHorizontally(tween(180, easing = AppEasing.Accelerate)) { -dir * it / 5 } +
                                    fadeOut(tween(120)))
                        }
                    },
                    label = "composerStickerTab",
                    modifier = Modifier.fillMaxSize()
                ) { tab ->
                    val cells = remember(tab.key, stickers, imported, unlocked, recentCells, if (tab == TrayTab.Saved) membership else null) {
                        when (tab) {
                            TrayTab.Recent -> recentCells
                            TrayTab.Saved -> membership.toList().asReversed().mapNotNull { key ->
                                val id = key.substringAfter(':')
                                when {
                                    key.startsWith("c:") -> catalogById[id]?.let { catalogCell(it, unlocked) }
                                    key.startsWith("i:") && showMine -> importedById[id]?.let { importedCell(it) }
                                    else -> null
                                }
                            }
                            TrayTab.Mine -> imported.map { importedCell(it) }
                            is TrayTab.Category -> stickers.filter { it.category == tab.category }.map { catalogCell(it, unlocked) }
                        }
                    }
                    if (cells.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(AppSpace.lg), contentAlignment = Alignment.Center) {
                            Text(
                                stringResource(
                                    when (tab) {
                                        TrayTab.Saved -> R.string.space_pack_empty
                                        TrayTab.Mine -> R.string.space_composer_mine_empty
                                        else -> R.string.space_sticker_recent_empty
                                    }
                                ),
                                color = colors.inkSoft, fontSize = AppType.BodySmall,
                                lineHeight = 20.sp, textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        StickerGrid(cells, columns, palette, motion, draggingKey, actions, if (organizing) membership else null)
                    }
                }
            }
        }
        Text(
            if (organizing) stringResource(R.string.space_pack_hint, target.ifEmpty { stringResource(R.string.filter_favorites) })
            else stringResource(R.string.space_sticker_hint),
            color = AppColors.TextSecondary, fontSize = AppType.Caption2, lineHeight = 16.sp,
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpace.md)
                .padding(top = 6.dp)
        )
        CategoryTabs(
            tabs = tabs,
            selectedKey = currentTab.key,
            imported = imported,
            unlocked = unlocked,
            colors = colors,
            palette = palette,
            motion = motion,
            onSelect = { selectedKey = it.key }
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(AppSpace.sm))
    }
}

private const val DRAG_IDLE = 0
private const val DRAG_ACTIVE = 1
private const val DRAG_ENDED = 2

// ---------------------------------------------------------------------------------------------
// Model

private sealed interface TrayTab {
    val key: String

    object Recent : TrayTab {
        override val key = "recent"
    }

    object Saved : TrayTab {
        override val key = "saved"
    }

    object Mine : TrayTab {
        override val key = "mine"
    }

    data class Category(val category: String, val cover: SpaceSticker) : TrayTab {
        override val key = "cat:$category"
    }
}

private class TrayCell(
    val key: String,
    val payload: StickerPayload,
    val model: Any,
    val category: String?,
    val locked: Boolean
)

private fun catalogCell(sticker: SpaceSticker, unlocked: Boolean) = TrayCell(
    key = "c:${sticker.id}",
    payload = StickerPayload.Catalog(sticker),
    model = stickerAssetModel(sticker.assetPath),
    category = sticker.category,
    locked = sticker.premium && !unlocked
)

private fun importedCell(sticker: ImportedSticker) = TrayCell(
    key = "i:${sticker.id}",
    payload = StickerPayload.Imported(sticker),
    model = sticker.file,
    category = null,
    locked = false
)

private class TrayActions(
    val tap: (TrayCell) -> Unit,
    val dragStart: (TrayCell, Offset, ImageBitmap?) -> Unit,
    val drag: (Offset) -> Unit,
    val dragEnd: (Offset) -> Unit
)

private class CoordsHolder {
    var preview: ImageBitmap? = null
    var coords: LayoutCoordinates? = null

    fun toRoot(local: Offset): Offset {
        val c = coords ?: return local
        return if (c.isAttached) c.localToRoot(local) else local
    }
}

private fun categoryLabel(category: String): Int? = when (category) {
    "clips" -> R.string.space_sticker_category_clips
    "plants" -> R.string.space_sticker_category_plants
    "flowers" -> R.string.space_sticker_category_flowers
    "animals" -> R.string.space_sticker_category_animals
    "stationery" -> R.string.space_sticker_category_stationery
    "reading" -> R.string.space_sticker_category_reading
    "food" -> R.string.space_sticker_category_food
    "weather" -> R.string.space_sticker_category_weather
    "doodles" -> R.string.space_sticker_category_doodles
    "labels" -> R.string.space_sticker_category_labels
    else -> null
}

@Composable
private fun categoryName(category: String): String =
    categoryLabel(category)?.let { stringResource(it) } ?: category

// ---------------------------------------------------------------------------------------------
// Palette

@Immutable
private data class TrayPalette(
    val stickerEdge: Color,
    val stickerShadow: Color,
    val dim: Float,
    val badgeBg: Color,
    val badgeInk: Color
)

@Composable
private fun rememberTrayPalette(colors: SpaceColors): TrayPalette = remember(colors) {
    when {
        colors.eInk -> TrayPalette(
            stickerEdge = Color.White, stickerShadow = Color.Black.copy(alpha = 0.5f), dim = 0f,
            badgeBg = Color.Black, badgeInk = Color.White
        )
        colors.dark -> TrayPalette(
            stickerEdge = colors.stickerEdge, stickerShadow = Color.Black.copy(alpha = 0.3f), dim = 0.08f,
            badgeBg = colors.ink.copy(alpha = 0.9f), badgeInk = colors.wall
        )
        else -> TrayPalette(
            stickerEdge = colors.stickerEdge, stickerShadow = Color.Black.copy(alpha = 0.16f), dim = 0f,
            badgeBg = colors.ink.copy(alpha = 0.72f), badgeInk = Color.White
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Grid

@Composable
private fun StickerGrid(
    cells: List<TrayCell>,
    columns: Int,
    palette: TrayPalette,
    motion: Boolean,
    draggingKey: String?,
    actions: TrayActions,
    membership: Set<String>?
) {
    val gridState = rememberLazyGridState()
    // An upward flick only becomes a drag-out once the tray cannot scroll any further that way.
    val canQuickDrag = remember(gridState) { { !gridState.canScrollForward } }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        contentPadding = PaddingValues(TrayPadding),
        modifier = Modifier.fillMaxSize()
    ) {
        items(cells, key = { it.key }) { cell ->
            StickerCell(
                cell = cell,
                hidden = cell.key == draggingKey,
                checked = membership?.contains(cell.key),
                palette = palette,
                motion = motion,
                actions = actions,
                canQuickDrag = canQuickDrag
            )
        }
    }
}

@Composable
private fun StickerCell(
    cell: TrayCell,
    hidden: Boolean,
    checked: Boolean?,
    palette: TrayPalette,
    motion: Boolean,
    actions: TrayActions,
    canQuickDrag: () -> Boolean
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && motion) 0.94f else 1f,
        animationSpec = tween(LumiMotion.PressMillis),
        label = "composerStickerPress"
    )
    val holder = remember { CoordsHolder() }
    val name = cell.category?.let { categoryName(it) } ?: stringResource(R.string.space_sticker_mine)
    val premium = stringResource(R.string.space_sticker_premium)
    val description = if (cell.locked) "$name · $premium" else name
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            // Same coordinate space as the gesture below, so positions map to the root exactly.
            .onPlaced { holder.coords = it }
            .then(if (checked != null) Modifier.clickable { actions.tap(cell) } else Modifier.pointerInput(cell.key, cell.locked) {
                stickerGestures(
                    cell = cell,
                    holder = holder,
                    canQuickDrag = canQuickDrag,
                    onPressed = { pressed = it },
                    actions = actions
                )
            })
            .semantics {
                role = Role.Button
                contentDescription = description
                if (checked != null) selected = checked else onClick { actions.tap(cell); true }
            },
        contentAlignment = Alignment.Center
    ) {
        if (!hidden) {
            DieCutSticker(
                model = cell.model,
                modifier = Modifier
                    .fillMaxSize(0.74f)
                    .graphicsLayer { if (cell.locked) alpha = 0.7f },
                edgeColor = palette.stickerEdge,
                edgeWidth = 2.5.dp,
                dim = palette.dim,
                desaturate = cell.locked,
                shadowColor = palette.stickerShadow,
                shadowOffset = 1.dp,
                decodeSize = 256, thumbnail = true,
                onRendered = { holder.preview = it }
            )
            if (checked != null) {
                Icon(if (checked) AppIcons.CheckCircle else AppIcons.Heart.regular,
                    contentDescription = null, tint = if (checked) AppColors.Accent else AppColors.TextSecondary,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).size(20.dp)
                        .background(AppColors.CardBg, CircleShape))
            }
            if (cell.locked) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(AppSpace.xs)
                        .size(18.dp)
                        .clip(CircleShape)
                        .drawBehind { drawRect(palette.badgeBg) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Lock, contentDescription = null, tint = palette.badgeInk, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}

/**
 * Tap → pick; long-press (or an upward flick when [canQuickDrag]) → drag-out that keeps tracking
 * the same pointer even while the sheet slides away. Locked stickers never drag: a long-press
 * behaves like a tap and asks to unlock.
 */
private suspend fun PointerInputScope.stickerGestures(
    cell: TrayCell,
    holder: CoordsHolder,
    canQuickDrag: () -> Boolean,
    onPressed: (Boolean) -> Unit,
    actions: TrayActions
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        onPressed(true)
        val slop = viewConfiguration.touchSlop
        var lastLocal = down.position
        // TAP, CANCEL or DRAG; null means the long-press timeout elapsed.
        val outcome: Int? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var result = -1
            while (result < 0) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    result = GESTURE_CANCEL
                } else if (!change.pressed) {
                    result = if (change.isConsumed) GESTURE_CANCEL else GESTURE_TAP
                    if (result == GESTURE_TAP) change.consume()
                } else if (change.isConsumed) {
                    result = GESTURE_CANCEL
                } else {
                    lastLocal = change.position
                    val d = change.position - down.position
                    if (d.getDistance() > slop) {
                        result = if (!cell.locked && -d.y > abs(d.x) * 1.5f && canQuickDrag()) {
                            change.consume()
                            GESTURE_DRAG
                        } else {
                            // Leave it to the grid scrolling.
                            GESTURE_CANCEL
                        }
                    }
                }
            }
            result
        }
        onPressed(false)
        when (outcome) {
            GESTURE_TAP -> actions.tap(cell)
            GESTURE_CANCEL -> Unit
            else -> {
                if (cell.locked) {
                    // Long-press on a locked sticker: same as a tap, then swallow the rest.
                    actions.tap(cell)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        change.consume()
                        if (!change.pressed) break
                    }
                } else {
                    var last = holder.toRoot(lastLocal)
                    actions.dragStart(cell, last, holder.preview)
                    var ended = false
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            last = holder.toRoot(change.position)
                            change.consume()
                            if (!change.pressed) break
                            actions.drag(last)
                        }
                        ended = true
                        actions.dragEnd(last)
                    } finally {
                        // Gesture torn down mid-drag (e.g. the cell left composition): still release.
                        if (!ended) actions.dragEnd(last)
                    }
                }
            }
        }
    }
}

private const val GESTURE_TAP = 0
private const val GESTURE_CANCEL = 1
private const val GESTURE_DRAG = 2

// ---------------------------------------------------------------------------------------------
// Category tabs (inside the sheet, at its bottom)

@Composable
private fun CategoryTabs(
    tabs: List<TrayTab>,
    selectedKey: String,
    imported: List<ImportedSticker>,
    unlocked: Boolean,
    colors: SpaceColors,
    palette: TrayPalette,
    motion: Boolean,
    onSelect: (TrayTab) -> Unit
) {
    val scroll = rememberScrollState()
    val index = tabs.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val pillX by animateDpAsState(
        (TabCell + TabGap) * index,
        if (motion) spring(dampingRatio = 0.8f, stiffness = 520f) else snap(),
        label = "composerTabPill"
    )
    // Keep the chosen tab in view.
    val density = LocalDensity.current
    val firstScroll = remember { booleanArrayOf(true) }
    LaunchedEffect(index) {
        // Wait for the strip to be laid out; before that the viewport is empty and the range unbounded.
        val viewport = snapshotFlow { scroll.viewportSize }.first { it > 0 }
        val cellPx = with(density) { (TabCell + TabGap).toPx() }
        val padPx = with(density) { AppSpace.md.toPx() }
        val target = (padPx + cellPx * index - (viewport - cellPx) / 2f).toInt().coerceIn(0, scroll.maxValue)
        if (motion && !firstScroll[0]) scroll.animateScrollTo(target) else scroll.scrollTo(target)
        firstScroll[0] = false
    }
    val pillColor = if (colors.eInk) Color.White else AppColors.BgGray
    Box(
        Modifier
            .fillMaxWidth()
            .height(TabCell + AppSpace.xs * 2)
            .horizontalScroll(scroll)
            .padding(horizontal = AppSpace.md, vertical = AppSpace.xs)
    ) {
        Box(
            Modifier
                .offset(x = pillX)
                .size(TabCell)
                .clip(TabPillShape)
                .background(pillColor)
                .then(if (colors.eInk) Modifier.border(1.5.dp, Color.Black, TabPillShape) else Modifier)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(TabGap)) {
            tabs.forEach { tab ->
                TabCellView(
                    tab = tab,
                    selected = tab.key == selectedKey,
                    imported = imported,
                    unlocked = unlocked,
                    colors = colors,
                    palette = palette,
                    onClick = { onSelect(tab) }
                )
            }
        }
    }
}

@Composable
private fun TabCellView(
    tab: TrayTab,
    selected: Boolean,
    imported: List<ImportedSticker>,
    unlocked: Boolean,
    colors: SpaceColors,
    palette: TrayPalette,
    onClick: () -> Unit
) {
    val label = when (tab) {
        TrayTab.Saved -> stringResource(R.string.filter_favorites)
        TrayTab.Recent -> stringResource(R.string.space_sticker_recent)
        TrayTab.Mine -> stringResource(R.string.space_sticker_mine)
        is TrayTab.Category -> categoryName(tab.category)
    }
    val ink = when {
        colors.eInk -> Color.Black
        selected -> AppColors.Accent
        else -> AppColors.TextSecondary
    }
    Box(
        Modifier
            .size(TabCell)
            .clip(TabPillShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClickLabel = label,
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                contentDescription = label
            },
        contentAlignment = Alignment.Center
    ) {
        val iconAlpha = if (selected || colors.eInk) 1f else 0.78f
        Box(Modifier.size(TabIcon).graphicsLayer { alpha = iconAlpha }, contentAlignment = Alignment.Center) {
            when (tab) {
                TrayTab.Saved -> Icon(AppIcons.Heart.resolve(selected), null, tint = ink, modifier = Modifier.size(20.dp))
                TrayTab.Recent -> ClockGlyph(ink, Modifier.size(20.dp))
                TrayTab.Mine -> {
                    val first = imported.firstOrNull()
                    if (first != null) {
                        DieCutSticker(
                            model = first.file, modifier = Modifier.fillMaxSize(),
                            edgeColor = palette.stickerEdge, edgeWidth = 1.2.dp, dim = palette.dim,
                            shadowColor = palette.stickerShadow, shadowOffset = 0.5.dp, decodeSize = 96, thumbnail = true
                        )
                    } else {
                        Icon(AppIcons.ImageSquare, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                    }
                }
                is TrayTab.Category -> DieCutSticker(
                    model = stickerAssetModel(tab.cover.assetPath), modifier = Modifier.fillMaxSize(),
                    edgeColor = palette.stickerEdge, edgeWidth = 1.2.dp, dim = palette.dim,
                    desaturate = tab.cover.premium && !unlocked,
                    shadowColor = palette.stickerShadow, shadowOffset = 0.5.dp, decodeSize = 96, thumbnail = true
                )
            }
        }
    }
}

/** A small clock face for the 最近 tab. */
@Composable
private fun ClockGlyph(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val sw = 1.6.dp.toPx()
        val r = size.minDimension / 2f - sw / 2f
        val c = center
        drawCircle(color, r, c, style = Stroke(sw))
        drawLine(color, c, Offset(c.x, c.y - r * 0.55f), sw, StrokeCap.Round)
        drawLine(color, c, Offset(c.x + r * 0.42f, c.y + r * 0.18f), sw, StrokeCap.Round)
    }
}
