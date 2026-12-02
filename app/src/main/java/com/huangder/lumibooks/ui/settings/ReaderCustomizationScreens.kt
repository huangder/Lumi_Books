package com.huangder.lumibooks.ui.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.READER_TAP_ZONE_CENTER
import com.huangder.lumibooks.domain.model.READER_TAP_ZONE_EDGE_RATIO
import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderControlPlacement
import com.huangder.lumibooks.domain.model.ReaderControlSettings
import com.huangder.lumibooks.domain.model.ReaderControlSize
import com.huangder.lumibooks.domain.model.ReaderControlSlot
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.ReaderTapZones
import com.huangder.lumibooks.domain.model.defaultReaderControlSize
import com.huangder.lumibooks.domain.model.freeCells
import com.huangder.lumibooks.domain.model.readerControlColumns
import com.huangder.lumibooks.ui.animation.pagePushToolbarItem
import com.huangder.lumibooks.ui.components.ConfigurableBottomSheetBackHandler
import com.huangder.lumibooks.ui.components.LiquidGlassColumnSheetContainer
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.LiquidGlassSegmentedControl
import com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop
import com.huangder.lumibooks.ui.components.SelectionMenuCapsuleButton
import com.huangder.lumibooks.ui.components.adaptiveSheetFrame
import com.huangder.lumibooks.ui.components.animateBottomSheetIn
import com.huangder.lumibooks.ui.components.animateBottomSheetOut
import com.huangder.lumibooks.ui.components.materialBottomSheetMotion
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.icons.directionalIcon
import com.huangder.lumibooks.ui.reader.CatalogCapsule
import com.huangder.lumibooks.ui.components.ImmersiveMode
import com.huangder.lumibooks.ui.reader.READER_BOTTOM_BAR_PADDING
import com.huangder.lumibooks.ui.reader.READER_BOTTOM_CAPSULE
import com.huangder.lumibooks.ui.reader.READER_TOP_BAR_PADDING
import com.huangder.lumibooks.ui.reader.ReaderTopBarModule
import com.huangder.lumibooks.ui.reader.readerBarMaxWidth
import com.huangder.lumibooks.ui.reader.readerControlGap
import com.huangder.lumibooks.ui.reader.rememberReaderBarCell
import com.huangder.lumibooks.ui.reader.READER_MENU_TOP_PADDING
import com.huangder.lumibooks.ui.reader.ReaderControlBinding
import com.huangder.lumibooks.ui.reader.ReaderControlGrid
import com.huangder.lumibooks.ui.reader.ReaderControlGroup
import com.huangder.lumibooks.ui.reader.ReaderControlModule
import com.huangder.lumibooks.ui.reader.ReaderControlStyle
import com.huangder.lumibooks.ui.reader.ReaderCustomization
import com.huangder.lumibooks.ui.reader.ReaderMenuStatus
import com.huangder.lumibooks.ui.reader.icon
import com.huangder.lumibooks.ui.reader.labelRes
import com.huangder.lumibooks.ui.reader.readerControlPickerGroups
import com.huangder.lumibooks.ui.reader.readerControlRecommendations
import com.huangder.lumibooks.ui.reader.rememberReaderControlMaxRows
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppPresentation
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Overview: one entry per customizable part of the reader menu. */
@Composable
internal fun ReaderCustomizationOverview(onOpen: (category: String) -> Unit, onBack: () -> Unit) {
    DetailPage(stringResource(R.string.reader_customization_title), onBack) {
        DetailCard {
            SettingsNavigationRow(
                label = stringResource(R.string.reader_custom_top_title),
                icon = AppIcons.AlignTop
            ) { onOpen(ReaderCustomization.CATEGORY_TOP) }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.reader_custom_bottom_title),
                icon = AppIcons.AlignBottom
            ) { onOpen(ReaderCustomization.CATEGORY_BOTTOM) }
            SettingsDivider()
            SettingsNavigationRow(
                label = stringResource(R.string.reader_custom_taps_title),
                supportingText = stringResource(R.string.reader_custom_taps_hint),
                icon = AppIcons.SquaresFour
            ) { onOpen(ReaderCustomization.CATEGORY_TAPS) }
        }
    }
}

private val paperColor: Color
    @Composable get() = if (LocalIsDarkTheme.current) Color(0xFF1C1C1E) else Color(0xFFFBFAF7)

private val inkColor: Color
    @Composable get() = if (LocalIsDarkTheme.current) Color.White else Color(0xFF1C1C1E)

/** A blank page of the sample book; glass controls sample it through [backdrop]. */
@Composable
private fun SampleBookPage(backdrop: LayerBackdrop?) {
    Box(
        Modifier
            .fillMaxSize()
            .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
            .background(paperColor)
    )
}

/** What the open picker will change: a new slot, or the slot [replaceId]. */
private data class PickerRequest(val replaceId: String?)

/** [this] fits the row limit of this screen. */
private fun ReaderBarLayout.fitsRows(maxRows: Int): Boolean = plan(maxRows).overflow.isEmpty()

/** Stand-in reader state for the sample book; modules are not interactive here. */
private fun previewBinding(kind: ReaderKind, chapterTitle: String) = ReaderControlBinding(
    kind = kind,
    isAvailable = { it == ReaderControl.MORE || it.supports(kind) },
    isActive = { false },
    perform = {},
    sliderValue = { control ->
        when (control) {
            ReaderControl.BRIGHTNESS_SLIDER -> 0.6f
            ReaderControl.FONT_SIZE_SLIDER -> 18f
            ReaderControl.LINE_HEIGHT_SLIDER -> 1.5f
            ReaderControl.AUTO_READING_SPEED_SLIDER -> 4f
            else -> 0f
        }
    },
    onSliderChange = { _, _, _ -> },
    progressPercent = 7.14f,
    pageLabel = "1 / 26",
    chapterTitle = chapterTitle,
    onCustomize = null
)

/**
 * Editor of one reader bar, shown on a blank sample page exactly where the bar appears while
 * reading (same immersive window, same margins).
 *
 * It follows the iOS Control Center edit mode: the bar breathes as a whole, every empty cell is
 * outlined, the minus badge removes a module, the corner handle resizes it and a long press moves
 * it. Tapping a module replaces it. The page's own controls sit at the opposite end of the screen
 * and share the bar's side margins. Changes are saved as they happen.
 */
@Composable
internal fun ReaderBarCustomizationScreen(
    bar: ReaderBar,
    initialKind: ReaderKind,
    settings: ReaderControlSettings,
    onChange: (ReaderControlSettings) -> Unit,
    onBack: () -> Unit
) {
    ImmersiveMode()
    var current by remember { mutableStateOf(settings) }
    var kind by remember { mutableStateOf(initialKind) }
    var picker by remember { mutableStateOf<PickerRequest?>(null) }
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val backdrop = rememberLayerBackdrop()
    val dark = LocalIsDarkTheme.current
    val paper = paperColor
    val style = ReaderControlStyle(
        background = if (isLiquidGlass) {
            if (dark) Color.Black.copy(alpha = 0.28f) else Color(0xFFF2F2F7).copy(alpha = 0.8f)
        } else {
            if (dark) Color(0xFF3A3A3C) else Color(0xFFF2F2F7)
        },
        content = inkColor,
        glassScrim = Color.Transparent,
        forceSolid = false
    )
    val chapter = stringResource(R.string.reader_custom_preview_chapter)
    val title = stringResource(R.string.reader_custom_preview_title)
    val binding = remember(kind, chapter) { previewBinding(kind, chapter) }
    val top = bar == ReaderBar.TOP
    val maxRows = rememberReaderControlMaxRows(rememberReaderBarCell(bar), reserved = if (top) 120.dp else 48.dp)
    val layout = current.layout(bar, kind)
    val canAdd = layout.add(ReaderControl.CATALOG, ReaderControlSize.SMALL).fitsRows(maxRows)
    val sidePadding = if (top) READER_TOP_BAR_PADDING else READER_BOTTOM_BAR_PADDING

    fun update(newLayout: ReaderBarLayout) {
        if (newLayout == current.layout(newLayout.bar, newLayout.kind)) return
        current = current.withLayout(newLayout)
        onChange(current)
    }

    CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdrop.takeIf { isLiquidGlass }) {
        Box(Modifier.fillMaxSize()) {
            SampleBookPage(backdrop.takeIf { isLiquidGlass })

            EditableReaderGrid(
                layout = layout,
                maxRows = maxRows,
                title = title,
                binding = binding,
                style = style,
                onLayoutChange = ::update,
                onSlotClick = { slot ->
                    if (slot.control != ReaderControl.MORE) picker = PickerRequest(slot.id)
                },
                onAddClick = { picker = PickerRequest(null) },
                // Same margins as ReaderCustomTopBar / ReaderCustomBottomBar.
                modifier = if (top) {
                    Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(start = sidePadding, end = sidePadding, top = READER_MENU_TOP_PADDING)
                        .widthIn(max = readerBarMaxWidth(bar))
                        .fillMaxWidth()
                } else {
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = sidePadding)
                        .padding(bottom = 36.dp)
                        .widthIn(max = readerBarMaxWidth(bar))
                        .fillMaxWidth()
                }
            )

            Column(
                modifier = Modifier
                    .align(if (top) Alignment.BottomCenter else Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = sidePadding)
                    .padding(top = READER_MENU_TOP_PADDING, bottom = 36.dp)
                    .widthIn(max = readerBarMaxWidth(bar))
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassIconButton(
                        imageVector = directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight),
                        contentDescription = stringResource(R.string.back),
                        onClick = onBack,
                        size = 40.dp,
                        iconSize = 18.dp,
                        modifier = Modifier.pagePushToolbarItem()
                    )
                    Spacer(Modifier.width(AppSpace.sm))
                    KindSwitch(kind, onSelect = { kind = it }, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                    SelectionMenuCapsuleButton(
                        text = stringResource(R.string.reader_custom_add),
                        icon = AppIcons.Plus,
                        onClick = { if (canAdd) picker = PickerRequest(null) },
                        modifier = Modifier.weight(1f).graphicsLayer { alpha = if (canAdd) 1f else 0.4f }
                    )
                    SelectionMenuCapsuleButton(
                        text = stringResource(R.string.reader_custom_reset),
                        icon = AppIcons.ArrowCounterClockwise,
                        onClick = { update(ReaderBarLayout.default(bar, kind)) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = stringResource(if (canAdd) R.string.reader_custom_edit_hint else R.string.reader_custom_rows_full),
                    fontSize = AppType.Caption,
                    color = style.content.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            picker?.let { request ->
                ReaderControlPickerSheet(
                    groups = readerControlPickerGroups(kind, bar),
                    recommended = readerControlRecommendations(kind, bar),
                    recommendedBar = bar,
                    binding = binding,
                    onDismiss = { picker = null },
                    onPick = { control, size ->
                        picker = null
                        val changed = if (request.replaceId != null) {
                            layout.replace(request.replaceId, control, size)
                        } else {
                            layout.add(control, size ?: defaultReaderControlSize(control, bar))
                        }
                        when {
                            changed.fitsRows(maxRows) -> update(changed)
                            // Too large for the rows left: fall back to the smallest size it can take.
                            request.replaceId == null -> {
                                val smallest = control.allowedSizes.minBy { it.span(layout.columns) * it.rows }
                                layout.add(control, smallest).takeIf { it.fitsRows(maxRows) }?.let(::update)
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun KindSwitch(kind: ReaderKind, onSelect: (ReaderKind) -> Unit, modifier: Modifier = Modifier) {
    val labels = listOf(stringResource(R.string.reader_custom_kind_text), stringResource(R.string.reader_custom_kind_raster))
    LiquidGlassSegmentedControl(
        itemCount = 2,
        selectedIndex = kind.ordinal,
        onSelected = { onSelect(ReaderKind.entries[it]) },
        modifier = modifier
    ) { index, selected ->
        Text(
            text = labels[index],
            fontSize = AppType.Footnote,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = AppColors.TextPrimary,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center)
        )
    }
}

/**
 * Translucent stand-in drawn while a module is moved or resized. It follows the finger; the real
 * modules stay untouched until the finger lifts, so no glass is re-rendered during the gesture.
 */
private data class EditGhost(
    val id: String,
    /** Follows the finger. */
    val rect: Rect,
    /** Where the change would land: the slot moved onto, or the size snapped to. */
    val target: Rect? = null,
    val valid: Boolean = true
)

/**
 * One bar of the menu, editable in place.
 *
 * The whole bar breathes through a single layer. Reflows and size changes spring through values
 * read only during layout and placement, so a module morphs from its old shape to the new one;
 * moving and resizing only draw an [EditGhost] and change the layout on release.
 */
@Composable
private fun EditableReaderGrid(
    layout: ReaderBarLayout,
    maxRows: Int,
    title: String,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    onLayoutChange: (ReaderBarLayout) -> Unit,
    onSlotClick: (ReaderControlSlot) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bottomUp = layout.bar == ReaderBar.BOTTOM
    val columns = layout.columns
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val motionEnabled = LocalMotionEnabled.current && !LocalEInkMode.current
    val latestLayout by rememberUpdatedState(layout)
    val latestChange by rememberUpdatedState(onLayoutChange)
    var ghost by remember { mutableStateOf<EditGhost?>(null) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var moveTargetId by remember { mutableStateOf<String?>(null) }
    val removing = remember { mutableStateListOf<String>() }
    val knownIds = remember { layout.slots.mapTo(HashSet()) { it.id } }
    /** Size a module starts its morph from: the ghost's size when a resize is released. */
    val morphFrom = remember { HashMap<String, Size>() }
    /** Settled bounds of each module inside the grid, written at placement; gestures read them. */
    val placedBounds = remember { HashMap<String, Rect>() }
    val breath: State<Float>? = if (motionEnabled && ghost == null) {
        rememberInfiniteTransition(label = "readerBarBreath").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
            label = "readerBarBreathPhase"
        )
    } else null
    val accent = AppColors.Accent
    val ink = style.content

    BoxWithConstraints(modifier) {
        val gapInt = with(density) { readerControlGap(layout.bar).roundToPx() }
        val cellInt = ((constraints.maxWidth - gapInt * (columns - 1)) / columns).coerceAtLeast(0)
        val gapPx = gapInt.toFloat()
        val cellPx = cellInt.toFloat()
        val columnPx = cellPx
        val widthPx = (columns * cellInt + (columns - 1) * gapInt).toFloat()
        val columnStep = cellPx + gapPx
        val rowStep = columnStep
        val plan = remember(layout, maxRows) { layout.plan(maxRows) }
        val freeCells = remember(plan, maxRows) { plan.freeCells(maxRows) }
        val rows = maxOf(plan.rowCount, (freeCells.maxOfOrNull { it.second } ?: -1) + 1)
        val heightPx = if (rows == 0) 0f else (rows * cellInt + (rows - 1) * gapInt).toFloat()

        fun sizeOf(span: Int, rowSpan: Int) = Size(span * cellPx + (span - 1) * gapPx, rowSpan * cellPx + (rowSpan - 1) * gapPx)
        /** Anchor of a cell: x from the start edge, y from the edge the bar grows from. */
        fun anchorOf(column: Int, row: Int) = Offset(column * columnStep, row * rowStep)
        fun topLeft(anchor: Offset, size: Size) = Offset(
            if (rtl) widthPx - anchor.x - size.width else anchor.x,
            if (bottomUp) heightPx - anchor.y - size.height else anchor.y
        )
        /** Where a module really is: its placed bounds, falling back to the computed cell. */
        fun rectOf(placement: ReaderControlPlacement): Rect {
            placedBounds[placement.slot.id]?.let { return it }
            val size = sizeOf(placement.span, placement.slot.size.rows)
            return Rect(topLeft(anchorOf(placement.column, placement.row), size), size)
        }
        /** Rect of [size] that keeps the corner of [rect] nearest the bar's origin. */
        fun anchoredRect(rect: Rect, size: Size) = Rect(
            Offset(if (rtl) rect.right - size.width else rect.left, if (bottomUp) rect.bottom - size.height else rect.top),
            size
        )
        val latestPlan by rememberUpdatedState(plan)
        val latestRect by rememberUpdatedState(::rectOf)
        val latestSizeOf by rememberUpdatedState(::sizeOf)
        val latestAnchored by rememberUpdatedState(::anchoredRect)

        Box(
            Modifier
                .size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
                .graphicsLayer {
                    val phase = breath?.value ?: return@graphicsLayer
                    val s = 1f + 0.012f * sin(2.0 * PI * phase).toFloat()
                    scaleX = s
                    scaleY = s
                }
                .drawWithContent {
                    drawContent()
                    val current = ghost ?: return@drawWithContent
                    val color = if (current.valid) accent else Color(0xFFFF453A)
                    current.target?.let { target ->
                        drawRoundRect(
                            color, target.topLeft, target.size,
                            CornerRadius(minOf(target.size.minDimension / 2f, 32.dp.toPx())),
                            style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                        )
                    }
                    val radius = CornerRadius(minOf(current.rect.size.minDimension / 2f, 32.dp.toPx()))
                    drawRoundRect(color.copy(alpha = 0.24f), current.rect.topLeft, current.rect.size, radius)
                    drawRoundRect(color.copy(alpha = 0.9f), current.rect.topLeft, current.rect.size, radius, style = Stroke(2.dp.toPx()))
                }
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { position ->
                            val hit = latestPlan.placements.firstOrNull { latestRect(it).contains(position) }
                            if (hit != null && latestLayout.canMove(hit.slot.id)) {
                                val rect = latestRect(hit)
                                grab = position - rect.topLeft
                                moveTargetId = null
                                ghost = EditGhost(hit.slot.id, rect)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, _ ->
                            val moving = ghost ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            val pointer = change.position
                            val target = latestPlan.placements.firstOrNull {
                                it.slot.id != moving.id && it.slot.control != ReaderControl.MORE &&
                                    latestRect(it).contains(pointer)
                            }
                            if (target?.slot?.id != moveTargetId) {
                                moveTargetId = target?.slot?.id
                                if (target != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            ghost = moving.copy(
                                rect = Rect(pointer - grab, moving.rect.size),
                                target = target?.let { latestRect(it) }
                            )
                        },
                        onDragEnd = {
                            val moving = ghost
                            val targetId = moveTargetId
                            ghost = null
                            moveTargetId = null
                            if (moving != null && targetId != null) {
                                val index = latestLayout.slots.indexOfFirst { it.id == targetId }
                                val moved = latestLayout.moveTo(moving.id, index)
                                if (moved.fitsRows(maxRows)) latestChange(moved)
                            }
                        },
                        onDragCancel = { ghost = null; moveTargetId = null }
                    )
                }
        ) {
            // Every empty cell is outlined, so it is clear where a control can go.
            freeCells.forEach { (column, row) ->
                key("free", column, row) {
                    val cellSize = sizeOf(1, 1)
                    val origin = topLeft(anchorOf(column, row), cellSize)
                    Box(
                        Modifier
                            .offset { IntOffset(origin.x.roundToInt(), origin.y.roundToInt()) }
                            .size(with(density) { cellSize.width.toDp() }, with(density) { cellSize.height.toDp() })
                            .clip(RoundedCornerShape(percent = 50))
                            .drawBehind {
                                val stroke = 1.2.dp.toPx()
                                val radius = CornerRadius(size.minDimension / 2f)
                                drawRoundRect(ink.copy(alpha = 0.05f), cornerRadius = radius)
                                drawRoundRect(
                                    color = ink.copy(alpha = 0.35f),
                                    topLeft = Offset(stroke, stroke),
                                    size = Size(size.width - stroke * 2, size.height - stroke * 2),
                                    cornerRadius = radius,
                                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
                                )
                            }
                            .clickable(onClick = onAddClick),
                        contentAlignment = Alignment.Center
                    ) {
                        ControlIcon(AppIcons.Plus, contentDescription = stringResource(R.string.reader_custom_add),
                            tint = ink.copy(alpha = 0.45f), modifier = Modifier.size(12.dp))
                    }
                }
            }

            plan.placements.forEach { placement ->
                key(placement.slot.id) {
                    val id = placement.slot.id
                    val size = sizeOf(placement.span, placement.slot.size.rows)
                    val anchor = anchorOf(placement.column, placement.row)
                    val isRemoving = id in removing
                    val position = remember { Animatable(anchor, Offset.VectorConverter) }
                    LaunchedEffect(anchor, motionEnabled) {
                        if (motionEnabled) {
                            position.animateTo(anchor, spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow))
                        } else {
                            position.snapTo(anchor)
                        }
                    }
                    // The module is laid out at an animated size, so it morphs between shapes.
                    val animatedSize = remember { Animatable(size, Size.VectorConverter) }
                    LaunchedEffect(size, motionEnabled) {
                        if (motionEnabled) {
                            morphFrom.remove(id)?.let { animatedSize.snapTo(it) }
                            animatedSize.animateTo(size, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
                        } else {
                            animatedSize.snapTo(size)
                        }
                    }
                    // New modules pop in; removed ones shrink away before they leave the layout.
                    val appear = remember { Animatable(if (id in knownIds || !motionEnabled) 1f else 0.4f) }
                    LaunchedEffect(isRemoving) {
                        if (isRemoving) {
                            if (motionEnabled) appear.animateTo(0f, tween(180))
                            latestChange(latestLayout.remove(id))
                            removing.remove(id)
                        } else {
                            knownIds += id
                            appear.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium))
                        }
                    }
                    Box(
                        Modifier
                            .offset {
                                val origin = topLeft(position.value, animatedSize.value)
                                IntOffset(origin.x.roundToInt(), origin.y.roundToInt())
                            }
                            .layout { measurable, _ ->
                                val current = animatedSize.value
                                val placeable = measurable.measure(
                                    Constraints.fixed(current.width.roundToInt().coerceAtLeast(0), current.height.roundToInt().coerceAtLeast(0))
                                )
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            }
                            .onPlaced { coordinates ->
                                if (!position.isRunning && !animatedSize.isRunning) {
                                    val origin = coordinates.positionInParent()
                                    val placed = coordinates.size
                                    placedBounds[id] = Rect(origin, Size(placed.width.toFloat(), placed.height.toFloat()))
                                } else {
                                    placedBounds.remove(id)
                                }
                            }
                            .graphicsLayer {
                                val s = appear.value
                                scaleX = s
                                scaleY = s
                                // The module being moved or resized dims; its ghost shows the change.
                                alpha = s.coerceIn(0f, 1f) * if (ghost?.id == id) 0.35f else 1f
                            }
                    ) {
                        EditableModule(
                            slot = placement.slot,
                            layout = layout,
                            title = title,
                            bottomUp = bottomUp,
                            binding = binding,
                            style = style,
                            rtl = rtl,
                            onRemove = { if (id !in removing) removing += id },
                            onClick = { onSlotClick(placement.slot) },
                            onResizeDrag = { dx, dy, start ->
                                val target = ReaderControlSize.nearest(
                                    start.span(columns) + dx / columnStep,
                                    start.rows + dy / rowStep,
                                    columns,
                                    placement.slot.control.allowedSizes
                                )
                                latestPlan.placements.firstOrNull { it.slot.id == id }?.let { latestRect(it) }?.let { base ->
                                    val valid = target == start || latestLayout.resize(id, target).fitsRows(maxRows)
                                    val free = Size(
                                        (base.width + dx).coerceIn(columnPx * 0.7f, widthPx),
                                        (base.height + dy).coerceIn(cellPx * 0.7f, rowStep * 2.4f)
                                    )
                                    val snapped = latestAnchored(base, latestSizeOf(target.span(columns), target.rows))
                                    if (ghost?.target != null && ghost?.target != snapped) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    ghost = EditGhost(id, latestAnchored(base, free), snapped, valid)
                                }
                                target
                            },
                            onResizeEnd = { target ->
                                val released = ghost
                                ghost = null
                                if (target != null) {
                                    val resized = latestLayout.resize(id, target)
                                    if (resized != latestLayout && resized.fitsRows(maxRows)) {
                                        // Morph from where the finger left the stand-in.
                                        released?.let { morphFrom[id] = it.rect.size }
                                        latestChange(resized)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditableModule(
    slot: ReaderControlSlot,
    layout: ReaderBarLayout,
    title: String,
    bottomUp: Boolean,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    rtl: Boolean,
    onRemove: () -> Unit,
    onClick: () -> Unit,
    /** Drag of the resize handle from the size it started at; returns the size it snaps to. */
    onResizeDrag: (dx: Float, dy: Float, start: ReaderControlSize) -> ReaderControlSize,
    onResizeEnd: (ReaderControlSize?) -> Unit
) {
    val latestResizeDrag by rememberUpdatedState(onResizeDrag)
    val latestResizeEnd by rememberUpdatedState(onResizeEnd)
    val latestSize by rememberUpdatedState(slot.size)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when {
                !bottomUp -> ReaderTopBarModule(slot, title, binding, style, enabled = false)
                slot.size == ReaderControlSize.FULL && slot.control == ReaderControl.CATALOG -> CatalogCapsule(
                    title = binding.chapterTitle,
                    chapterTitles = emptyList(),
                    chapterCount = 26,
                    excludeLeadingCover = false,
                    progress = binding.progressPercent,
                    bgColor = style.background,
                    contentColor = style.content,
                    progressColor = AppColors.Accent,
                    glassContentScrimColor = style.glassScrim,
                    forceSolid = style.forceSolid,
                    enabled = false,
                    canGoToPreviousChapter = false,
                    canGoToNextChapter = true,
                    onClick = {},
                    onPreviousChapterClick = {},
                    onNextChapterClick = {}
                )
                slot.size == ReaderControlSize.FULL && slot.control == ReaderControl.INFO -> ReaderMenuStatus(
                    chapterTitle = binding.chapterTitle,
                    bookProgressPercent = binding.progressPercent,
                    globalPageLabel = binding.pageLabel,
                    currentPage = 0,
                    chapterPageCount = 26,
                    backgroundColor = style.background,
                    contentColor = style.content,
                    glassContentScrimColor = style.glassScrim,
                    forceSolid = style.forceSolid,
                    height = READER_BOTTOM_CAPSULE
                )
                else -> ReaderControlModule(slot, binding, style, enabled = false)
            }
        }
        // Tap target over the whole module; the module itself is inert in the editor.
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
        )
        if (layout.canRemove(slot.id)) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset((-3).dp, (-3).dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF8E8E93))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(width = 8.dp, height = 1.5.dp).background(Color.White, CircleShape))
            }
        }
        // Resize handle on the corner that moves: away from the edge the bar grows from.
        if (slot.control.allowedSizes.size > 1) {
            Box(
                Modifier
                    .align(if (bottomUp) Alignment.TopEnd else Alignment.BottomEnd)
                    .size(20.dp)
                    .pointerInput(slot.id, bottomUp, rtl) {
                        var start = slot.size
                        var total = Offset.Zero
                        var target: ReaderControlSize? = null
                        detectDragGestures(
                            onDragStart = {
                                start = latestSize
                                total = Offset.Zero
                                target = latestResizeDrag(0f, 0f, start)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                total += amount
                                target = latestResizeDrag(
                                    if (rtl) -total.x else total.x,
                                    if (bottomUp) -total.y else total.y,
                                    start
                                )
                            },
                            onDragEnd = { latestResizeEnd(target.takeIf { it != start }) },
                            onDragCancel = { latestResizeEnd(null) }
                        )
                    }
                    .drawBehind {
                        val stroke = 2.dp.toPx()
                        val inset = stroke * 1.5f
                        val arcSize = Size(size.width * 1.1f, size.height * 1.1f)
                        val left = if (rtl) inset else size.width - inset - arcSize.width
                        val top = if (bottomUp) inset else size.height - inset - arcSize.height
                        val startAngle = when {
                            bottomUp && rtl -> 180f
                            bottomUp -> 270f
                            rtl -> 90f
                            else -> 0f
                        }
                        drawArc(
                            color = style.content.copy(alpha = 0.7f),
                            startAngle = startAngle,
                            sweepAngle = 90f,
                            useCenter = false,
                            topLeft = Offset(left, top),
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
            )
        }
    }
}

/**
 * Picker container that rises from the bottom edge. It opens with a few suggested modules drawn
 * at their real size, then lists every control as a round icon with its label.
 */
@Composable
private fun ReaderControlPickerSheet(
    groups: List<Pair<ReaderControlGroup, List<ReaderControl>>>,
    recommended: List<Pair<ReaderControl, ReaderControlSize>>,
    recommendedBar: ReaderBar?,
    binding: ReaderControlBinding?,
    onDismiss: () -> Unit,
    onPick: (ReaderControl, ReaderControlSize?) -> Unit
) {
    var dismissed by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<Pair<ReaderControl, ReaderControlSize?>?>(null) }
    val closing = dismissed || picked != null
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnPick by rememberUpdatedState(onPick)
    val motionEnabled = LocalMotionEnabled.current && !LocalEInkMode.current
    val sheetOffset = remember { Animatable(1f) }
    val dismiss = { if (!closing) dismissed = true }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler(onBack = dismiss)

    LaunchedEffect(Unit) {
        if (motionEnabled) sheetOffset.animateBottomSheetIn() else sheetOffset.snapTo(0f)
    }
    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        if (motionEnabled) sheetOffset.animateBottomSheetOut() else sheetOffset.snapTo(1f)
        picked?.let { (control, size) -> currentOnPick(control, size) } ?: currentOnDismiss()
    }

    val scrimColor = AppColors.Scrim
    val maxSheetHeight = LocalConfiguration.current.screenHeightDp.dp * 0.78f
    val tileStyle = ReaderControlStyle(AppColors.BgGray, AppColors.TextPrimary, Color.Transparent, forceSolid = true)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(scrimColor, alpha = 0.28f * (1f - sheetOffset.value.coerceIn(0f, 1f))) }
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = dismiss)
        )
        LiquidGlassColumnSheetContainer(
            modifier = adaptiveSheetFrame(maxHeight = maxSheetHeight)
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 16.dp),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            backdrop = LocalLiquidGlassBackdrop.current
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassIconButton(
                    imageVector = AppIcons.CaretDown,
                    contentDescription = stringResource(R.string.reader_custom_close),
                    onClick = dismiss,
                    size = 44.dp,
                    iconSize = 20.dp
                )
                Text(
                    text = stringResource(R.string.reader_custom_pick),
                    fontSize = AppType.Section,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary,
                    modifier = Modifier.padding(start = AppSpace.md)
                )
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = AppSpace.lg)
            ) {
                if (recommended.isNotEmpty() && binding != null && recommendedBar != null) {
                    PickerSectionTitle(stringResource(R.string.reader_custom_group_recommended))
                    val slots = remember(recommended) {
                        recommended.mapIndexed { index, (control, size) -> ReaderControlSlot("r$index", control, size) }
                    }
                    ReaderControlGrid(
                        slots = slots,
                        columns = readerControlColumns(ReaderBar.BOTTOM),
                        bottomUp = false,
                        gap = readerControlGap(ReaderBar.BOTTOM),
                        maxRows = Int.MAX_VALUE,
                        modifier = Modifier.widthIn(max = readerBarMaxWidth(ReaderBar.BOTTOM)).fillMaxWidth()
                    ) { slot ->
                        Box(Modifier.fillMaxSize()) {
                            ReaderControlModule(slot, binding, tileStyle, enabled = false)
                            Box(
                                Modifier.fillMaxSize().clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { if (!closing) picked = slot.control to slot.size }
                            )
                        }
                    }
                }
                groups.forEach { (group, controls) ->
                    PickerSectionTitle(stringResource(group.titleRes))
                    controls.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(bottom = AppSpace.sm)) {
                            row.forEach { control ->
                                PickerItem(control, Modifier.weight(1f)) { if (!closing) picked = control to null }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerSectionTitle(text: String) {
    Text(
        text = text,
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.SemiBold,
        color = AppColors.TextSecondary,
        modifier = Modifier.padding(start = AppSpace.xs, top = AppSpace.md, bottom = AppSpace.sm)
    )
}

@Composable
private fun PickerItem(control: ReaderControl, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val motionEnabled = LocalMotionEnabled.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && motionEnabled) 0.9f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pickerItemPress"
    )
    Column(
        modifier
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .size(56.dp)
                .clip(CircleShape)
                .background(AppColors.BgGray),
            contentAlignment = Alignment.Center
        ) {
            if (control == ReaderControl.NONE) {
                Text("/", fontSize = AppType.Body, color = AppColors.TextPrimary)
            } else {
                ControlIcon(control.icon(), contentDescription = null, tint = AppColors.TextPrimary, modifier = Modifier.size(22.dp))
            }
        }
        Text(
            text = stringResource(control.labelRes()),
            fontSize = AppType.Caption2,
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)
        )
    }
}

/**
 * Editor of the 3x3 tap zones, laid over the sample book at the real proportions: the columns keep
 * the reader's 30 / 40 / 30 split and the center always opens the menu.
 */
@Composable
internal fun ReaderTapZonesCustomizationScreen(
    settings: ReaderControlSettings,
    onChange: (ReaderControlSettings) -> Unit,
    onBack: () -> Unit
) {
    ImmersiveMode()
    var current by remember { mutableStateOf(settings) }
    var picker by remember { mutableStateOf<Int?>(null) }
    val zones = current.tapZones ?: ReaderTapZones()
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val backdrop = rememberLayerBackdrop()
    val ink = inkColor
    val paper = paperColor

    fun update(newZones: ReaderTapZones?) {
        current = current.copy(tapZones = newZones)
        onChange(current)
    }

    CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdrop.takeIf { isLiquidGlass }) {
        Box(Modifier.fillMaxSize()) {
            SampleBookPage(backdrop.takeIf { isLiquidGlass })
            Column(Modifier.fillMaxSize()) {
                repeat(3) { row ->
                    Row(Modifier.weight(1f)) {
                        repeat(3) { column ->
                            val index = row * 3 + column
                            val weight = if (column == 1) 1f - 2 * READER_TAP_ZONE_EDGE_RATIO else READER_TAP_ZONE_EDGE_RATIO
                            TapZoneCell(
                                control = zones[index],
                                fixed = index == READER_TAP_ZONE_CENTER,
                                ink = ink,
                                paper = paper,
                                modifier = Modifier.weight(weight).fillMaxHeight(),
                                onClick = { if (zones.canEdit(index)) picker = index }
                            )
                        }
                    }
                }
            }
            LiquidGlassIconButton(
                imageVector = directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight),
                contentDescription = stringResource(R.string.back),
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = READER_TOP_BAR_PADDING, top = READER_MENU_TOP_PADDING)
                    .pagePushToolbarItem(),
                settingsBackButton = true
            )
            SelectionMenuCapsuleButton(
                text = stringResource(R.string.reader_custom_reset),
                icon = AppIcons.ArrowCounterClockwise,
                onClick = { update(null) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = AppSpace.md)
            )
            picker?.let { index ->
                ReaderControlPickerSheet(
                    groups = readerControlPickerGroups(ReaderKind.TEXT, null),
                    recommended = emptyList(),
                    recommendedBar = null,
                    binding = null,
                    onDismiss = { picker = null },
                    onPick = { control, _ ->
                        picker = null
                        update(zones.with(index, control))
                    }
                )
            }
        }
    }
}

@Composable
private fun TapZoneCell(
    control: ReaderControl,
    fixed: Boolean,
    ink: Color,
    paper: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier
            .drawBehind {
                // Hairlines mark where one zone ends and the next begins.
                drawRect(ink.copy(alpha = 0.22f), style = Stroke(1.dp.toPx()))
                if (fixed) drawRect(ink.copy(alpha = 0.05f))
            }
            .then(if (fixed) Modifier else Modifier.clickable(onClick = onClick)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(paper.copy(alpha = 0.9f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (control == ReaderControl.NONE) "/" else stringResource(control.labelRes()),
                fontSize = AppType.Footnote,
                fontWeight = FontWeight.SemiBold,
                color = ink.copy(alpha = if (fixed) 0.6f else 1f),
                textAlign = TextAlign.Center,
                maxLines = 3
            )
            if (fixed) {
                Text(
                    text = stringResource(R.string.reader_custom_center_fixed),
                    fontSize = 9.sp,
                    color = ink.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}
