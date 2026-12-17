package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.domain.model.ReaderLayoutTarget
import androidx.compose.animation.core.Animatable
import com.huangder.lumibooks.ui.theme.usesFlatLumiChrome
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.snap
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.domain.model.readerControlColumns
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderControlPlacement
import com.huangder.lumibooks.domain.model.ReaderControlSize
import com.huangder.lumibooks.domain.model.ReaderControlSlot
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.placeReaderControls
import com.huangder.lumibooks.ui.components.LiquidGlassMenuItem
import com.huangder.lumibooks.ui.components.LiquidGlassMenuSpec
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.components.LocalLiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.liquidGlassMenuAnchor
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppSurfaceRole
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import kotlin.math.abs

/**
 * Everything a customized reader menu needs from the reader: availability and state of each
 * control, what a control does, and slider values. One object keeps the reader composables'
 * parameter lists short.
 */
@Stable
internal class ReaderControlBinding(
    val kind: ReaderKind,
    val isAvailable: (ReaderControl) -> Boolean,
    val isActive: (ReaderControl) -> Boolean,
    val perform: (ReaderControl) -> Unit,
    /** Current value of a slider control in its own unit; see [sliderSpec]. */
    val sliderValue: (ReaderControl) -> Float,
    /** Called while a slider is dragged ([finished] = false) and once on release. */
    val onSliderChange: (control: ReaderControl, value: Float, finished: Boolean) -> Unit,
    val progressPercent: Float,
    val pageLabel: String,
    val chapterTitle: String,
    /** Opens the customization pages; null hides the More menu entry. */
    val onCustomize: (() -> Unit)?,
    val layoutTarget: ReaderLayoutTarget = ReaderLayoutTarget.READER_LAYOUT
) {
    /** Same binding with the reading position shown by the catalog and info modules. */
    fun withInfo(progressPercent: Float, pageLabel: String, chapterTitle: String) = ReaderControlBinding(
        kind, isAvailable, isActive, perform, sliderValue, onSliderChange,
        progressPercent, pageLabel, chapterTitle, onCustomize, layoutTarget
    )
}

/** Colors of the reader menu the modules follow. */
internal data class ReaderControlStyle(
    val background: Color,
    val content: Color,
    val glassScrim: Color,
    val forceSolid: Boolean
)

/** Height of the built-in catalog and info capsules inside a full-width module. */
internal val READER_BOTTOM_CAPSULE = 48.dp

internal val READER_TOP_GAP = 8.dp

internal val READER_CONTROL_GAP = 10.dp

internal val READER_TOP_BAR_PADDING = 28.dp

internal val READER_BOTTOM_BAR_PADDING = 24.dp

internal fun readerControlGap(bar: ReaderBar): Dp = if (bar == ReaderBar.TOP) READER_TOP_GAP else READER_CONTROL_GAP

internal fun readerBarPadding(bar: ReaderBar): Dp =
    if (bar == ReaderBar.TOP) READER_TOP_BAR_PADDING else READER_BOTTOM_BAR_PADDING

/** Largest cell of a bar; wider screens keep the bar at this size instead of stretching it. */
private fun readerMaxCell(bar: ReaderBar): Dp = if (bar == ReaderBar.TOP) 40.dp else 56.dp

internal fun readerBarMaxWidth(bar: ReaderBar): Dp {
    val columns = readerControlColumns(bar)
    return readerMaxCell(bar) * columns + readerControlGap(bar) * (columns - 1)
}

/** Side of a bar's square cells on a screen [screenWidth] wide. */
internal fun readerBarCell(bar: ReaderBar, screenWidth: Dp): Dp {
    val columns = readerControlColumns(bar)
    val width = minOf(screenWidth - readerBarPadding(bar) * 2, readerBarMaxWidth(bar))
    return (width - readerControlGap(bar) * (columns - 1)) / columns
}

@Composable
internal fun rememberReaderBarCell(bar: ReaderBar): Dp = readerBarCell(bar, LocalConfiguration.current.screenWidthDp.dp)

private const val ENTER_MILLIS = 250

private const val ENTER_STAGGER_MILLIS = 45

/** Only the first modules are staggered so the entrance does not grow with the module count. */
private const val ENTER_STAGGERED_ITEMS = 4

/** Rows that fit in half of [screenHeight], the limit of one bar. */
internal fun readerControlMaxRows(screenHeight: Dp, cellHeight: Dp, gap: Dp, reserved: Dp): Int {
    val available = screenHeight / 2 - reserved
    return ((available + gap) / (cellHeight + gap)).toInt().coerceAtLeast(1)
}

@Composable
internal fun rememberReaderControlMaxRows(cellHeight: Dp, reserved: Dp): Int {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    return remember(screenHeight, cellHeight, reserved) {
        readerControlMaxRows(screenHeight, cellHeight, READER_CONTROL_GAP, reserved)
    }
}

/** Slots of [layout] that apply to the open book, in order. */
internal fun ReaderBarLayout.visibleSlots(binding: ReaderControlBinding): List<ReaderControlSlot> =
    slots.filter { it.control == ReaderControl.MORE || binding.isAvailable(it.control) }

/** Height of a bottom bar with [rows] rows of [cell], including its padding; sizes the solid-theme scrim. */
internal fun readerCustomBottomBarHeight(rows: Int, cell: Dp): Dp =
    (cell + READER_CONTROL_GAP) * rows + 72.dp

/**
 * Lays [slots] out on a grid of [columns] square cells that share the available width. A
 * bottom-up grid places row 0 at the bottom. [enterElapsed] returns milliseconds since the
 * entrance started and is read only while drawing, so the staggered entrance never recomposes.
 */
@Composable
internal fun ReaderControlGrid(
    slots: List<ReaderControlSlot>,
    columns: Int,
    bottomUp: Boolean,
    maxRows: Int,
    modifier: Modifier = Modifier,
    gap: Dp = READER_CONTROL_GAP,
    enterElapsed: (() -> Float)? = null,
    content: @Composable (ReaderControlSlot) -> Unit
) {
    val plan = remember(slots, columns, maxRows) { placeReaderControls(slots, columns, maxRows) }
    Layout(
        modifier = modifier,
        content = {
            plan.placements.forEachIndexed { index, placement ->
                key(placement.slot.id) {
                    val itemModifier = if (enterElapsed == null) {
                        Modifier
                    } else {
                        val delay = (index.coerceAtMost(ENTER_STAGGERED_ITEMS) * ENTER_STAGGER_MILLIS).toFloat()
                        Modifier.graphicsLayer {
                            val t = ((enterElapsed() - delay) / ENTER_MILLIS).coerceIn(0f, 1f)
                            val eased = 1f - (1f - t) * (1f - t)
                            alpha = t
                            translationY = (1f - eased) * 40f * density
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                    }
                    Box(itemModifier.layoutId(placement)) { content(placement.slot) }
                }
            }
        }
    ) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val maxWidth = constraints.maxWidth.takeIf { it != Constraints.Infinity } ?: 0
        // Whole-pixel square cells; the grid is exactly as wide as its columns.
        val cellPx = ((maxWidth - gapPx * (columns - 1)) / columns).coerceAtLeast(0)
        val step = cellPx + gapPx
        val width = columns * cellPx + (columns - 1) * gapPx
        val rows = plan.rowCount
        val height = if (rows == 0) 0 else rows * cellPx + (rows - 1) * gapPx
        val placeables = measurables.map { measurable ->
            val placement = measurable.layoutId as ReaderControlPlacement
            val w = placement.span * cellPx + (placement.span - 1) * gapPx
            val h = placement.slot.size.rows * cellPx + (placement.slot.size.rows - 1) * gapPx
            placement to measurable.measure(Constraints.fixed(w, h))
        }
        layout(width, height) {
            placeables.forEach { (placement, placeable) ->
                val top = placement.row * step
                val y = if (bottomUp) height - top - placeable.height else top
                placeable.placeRelative(placement.column * step, y)
            }
        }
    }
}

/** Shape of a module: a capsule, except the large square which keeps rounded corners. */
internal fun readerControlShape(size: ReaderControlSize): Shape = when (size) {
    ReaderControlSize.LARGE -> RoundedCornerShape(32.dp)
    else -> RoundedCornerShape(percent = 50)
}

/**
 * One placed control. Sliders adjust by dragging; the catalog and reading info show what fits
 * their size; everything else is a button. [onClick] replaces the control's own action, e.g. in
 * the editor.
 */
@Composable
internal fun ReaderControlModule(
    slot: ReaderControlSlot,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val control = slot.control
    when {
        control.isSlider && onClick == null ->
            ReaderSliderModule(control, slot.size, binding, style, enabled, modifier)
        control == ReaderControl.INFO -> ReaderInfoModule(slot.size, binding, style, modifier, onClick)
        else -> ReaderButtonModule(slot, binding, style, enabled, modifier, onClick)
    }
}

@Composable
private fun ReaderButtonModule(
    slot: ReaderControlSlot,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    enabled: Boolean,
    modifier: Modifier,
    onClick: (() -> Unit)?
) {
    val control = slot.control
    val size = slot.size
    val active = control.isToggle && binding.isActive(control)
    val expressive = LocalUseMaterial3Theme.current
    val flat = usesFlatLumiChrome()
    val scheme = MaterialTheme.colorScheme
    val motion = expressive && LocalMotionEnabled.current
    val corner by animateDpAsState(
        targetValue = if (active) 12.dp else if (size == ReaderControlSize.LARGE) 24.dp else 18.dp,
        animationSpec = if (motion) spring(dampingRatio = 0.68f, stiffness = 680f) else snap(),
        label = "readerToolCorner"
    )
    val background by animateColorAsState(
        targetValue = when {
            expressive && active -> scheme.secondaryContainer
            expressive -> scheme.surfaceContainerHigh
            flat && active -> lerp(style.background, AppColors.Accent, 0.14f)
            else -> style.background
        },
        animationSpec = if (motion) tween(160) else snap(),
        label = "readerToolTone"
    )
    val contentColor = when {
        expressive && active -> scheme.onSecondaryContainer
        expressive -> scheme.onSurface
        else -> style.content
    }
    val tint = if (active && !expressive) AppColors.Accent else contentColor
    val label = stringResource(control.labelRes())
    val action = onClick ?: { binding.perform(control) }
    LiquidGlassSurface(
        role = AppSurfaceRole.Control,
        controlEdge = true,
        shape = if (expressive) RoundedCornerShape(corner) else readerControlShape(size),
        fallbackColor = background,
        contentScrimColor = style.glassScrim,
        forceFallback = style.forceSolid,
        modifier = modifier.fillMaxSize().then(
            if (control.isToggle && (expressive || flat)) Modifier.semantics { selected = active } else Modifier
        ),
        // Detach the click while the menu fades out so the page under it keeps its touches.
        onClick = if (enabled) action else null,
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val narrow = maxWidth < 108.dp
            val slim = maxWidth < 46.dp
            val low = maxHeight < 104.dp
            when {
                size == ReaderControlSize.SMALL || (size == ReaderControlSize.TALL && slim) ->
                    ControlIcon(control.icon(active), contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
                size == ReaderControlSize.TALL || (size == ReaderControlSize.LARGE && low) -> Column(
                    modifier = Modifier.padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ControlIcon(control.icon(active), contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    Text(label, fontSize = AppType.Caption2, color = contentColor, maxLines = if (low) 1 else 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
                }
                size == ReaderControlSize.LARGE -> Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (active && expressive) scheme.primary
                                else if (active) AppColors.Accent else contentColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        ControlIcon(control.icon(active), contentDescription = null,
                            tint = if (active && expressive) scheme.onPrimary
                                else if (active) Color.White else contentColor, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text(label, fontSize = AppType.Footnote, fontWeight = FontWeight.SemiBold, color = contentColor,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (control == ReaderControl.CATALOG) {
                            Text(formatReadingProgressPercent(binding.progressPercent), fontSize = AppType.Caption2,
                                color = contentColor.copy(alpha = if (expressive) 0.78f else 0.62f), maxLines = 1)
                        }
                    }
                }
                else -> Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = if (narrow) 6.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    ControlIcon(control.icon(active), contentDescription = null, tint = tint,
                        modifier = Modifier.size(if (narrow) 16.dp else 18.dp))
                    Spacer(Modifier.width(if (narrow) 4.dp else 6.dp))
                    Text(label, fontSize = if (narrow) AppType.Caption2 else AppType.Footnote, color = contentColor,
                        maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false))
                    if (control == ReaderControl.CATALOG && !narrow) {
                        Spacer(Modifier.width(8.dp))
                        Text(formatReadingProgressPercent(binding.progressPercent), fontSize = AppType.Caption2,
                            fontWeight = FontWeight.Bold, color = contentColor.copy(alpha = if (expressive) 0.78f else 0.62f), maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Reading progress, page and battery, trimmed to what fits the module. */
@Composable
private fun ReaderInfoModule(
    size: ReaderControlSize,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    modifier: Modifier,
    onClick: (() -> Unit)?
) {
    val textColor = style.content.copy(alpha = 0.72f)
    val percent = formatReadingProgressPercent(binding.progressPercent)
    LiquidGlassSurface(
        role = AppSurfaceRole.Control,
        controlEdge = true,
        shape = readerControlShape(size),
        fallbackColor = style.background,
        contentScrimColor = style.glassScrim,
        forceFallback = style.forceSolid,
        interactive = onClick != null,
        onClick = onClick,
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        when (size) {
            ReaderControlSize.SMALL ->
                Text(percent, fontSize = AppType.Caption2, color = textColor, maxLines = 1)
            ReaderControlSize.WIDE -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(percent, fontSize = AppType.Caption2, color = textColor, maxLines = 1)
                Spacer(Modifier.width(8.dp))
                Text(binding.pageLabel, fontSize = AppType.Caption2, color = textColor, maxLines = 1)
            }
            ReaderControlSize.LONG, ReaderControlSize.FULL -> Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(binding.chapterTitle, fontSize = AppType.Caption2, color = textColor, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text(percent, fontSize = AppType.Caption2, color = textColor, maxLines = 1)
                Spacer(Modifier.width(10.dp))
                Text(binding.pageLabel, fontSize = AppType.Caption2, color = textColor, maxLines = 1)
                Spacer(Modifier.width(10.dp))
                ReaderBatteryStatus(textColor)
            }
            ReaderControlSize.TALL, ReaderControlSize.LARGE -> Column(
                modifier = Modifier.padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(percent, fontSize = AppType.Footnote, fontWeight = FontWeight.SemiBold,
                    color = style.content, maxLines = 1)
                Text(binding.pageLabel, fontSize = AppType.Caption2, color = textColor, maxLines = 1)
                ReaderBatteryStatus(textColor)
                if (size == ReaderControlSize.LARGE) {
                    Text(binding.chapterTitle, fontSize = AppType.Caption2, color = textColor, maxLines = 2,
                        overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Value slider modelled on the iOS Control Center brightness module: the fill grows from the
 * bottom (or the start for wide modules) and a drag moves the value relative to where it started,
 * so touching the module never makes it jump. The fill is drawn from state read only in the draw
 * phase; the value text recomposes only when the snapped value changes.
 */
@Composable
private fun ReaderSliderModule(
    control: ReaderControl,
    moduleSize: ReaderControlSize,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    enabled: Boolean,
    modifier: Modifier
) {
    val spec = control.sliderSpec(binding.layoutTarget) ?: return
    val vertical = moduleSize == ReaderControlSize.TALL
    val external = binding.sliderValue(control)
    var fraction by remember { mutableFloatStateOf(spec.toFraction(external)) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(external, spec) { if (!dragging) fraction = spec.toFraction(external) }
    val value by remember(spec) { derivedStateOf { spec.fromFraction(fraction) } }
    val latestChange by rememberUpdatedState(binding.onSliderChange)
    val haptics = LocalHapticFeedback.current
    val shape = readerControlShape(moduleSize)
    val fillColor = if (style.content.luminanceIsLight()) Color.White else AppColors.Accent
    val coveredIcon by remember(vertical) { derivedStateOf { fraction > if (vertical) 0.22f else 0.12f } }
    val label = stringResource(control.labelRes())
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LiquidGlassSurface(
        role = AppSurfaceRole.Control,
        controlEdge = true,
        shape = shape,
        fallbackColor = style.background,
        contentScrimColor = style.glassScrim,
        forceFallback = style.forceSolid,
        interactive = false,
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .drawBehind {
                    val f = fraction
                    if (vertical) {
                        drawRect(fillColor, topLeft = Offset(0f, this.size.height * (1f - f)),
                            size = Size(this.size.width, this.size.height * f))
                    } else {
                        val w = this.size.width * f
                        val left = if (rtl) this.size.width - w else 0f
                        drawRect(fillColor, topLeft = Offset(left, 0f), size = Size(w, this.size.height))
                    }
                }
                .then(
                    if (!enabled) Modifier else Modifier.pointerInput(spec, vertical) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var moved = 0f
                            var active = false
                            var lastValue = spec.fromFraction(fraction)
                            val length = (if (vertical) this.size.height else this.size.width).toFloat().coerceAtLeast(1f)
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val delta = change.positionChange()
                                    val along = if (vertical) -delta.y else if (rtl) -delta.x else delta.x
                                    if (!active) {
                                        moved += along
                                        if (abs(moved) >= viewConfiguration.touchSlop) {
                                            active = true
                                            dragging = true
                                        }
                                    }
                                    if (active) {
                                        change.consume()
                                        val before = fraction
                                        fraction = (fraction + along / length).coerceIn(0f, 1f)
                                        val snapped = spec.fromFraction(fraction)
                                        if (snapped != lastValue) {
                                            lastValue = snapped
                                            latestChange(control, snapped, false)
                                        }
                                        if ((fraction == 0f || fraction == 1f) && before != fraction) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                    if (!change.pressed) break
                                }
                            } finally {
                                if (active) latestChange(control, spec.fromFraction(fraction), true)
                                dragging = false
                            }
                        }
                    }
                )
        ) {
            val iconTint = if (coveredIcon) {
                if (fillColor == Color.White) Color.Black.copy(alpha = 0.72f) else Color.White
            } else style.content
            if (vertical) {
                Text(
                    text = control.formatSliderValue(value),
                    fontSize = AppType.Caption2,
                    fontWeight = FontWeight.SemiBold,
                    color = style.content.copy(alpha = if (fraction > 0.86f) 0f else 0.72f),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                )
                ControlIcon(control.icon(), contentDescription = label, tint = iconTint,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(20.dp))
            } else {
                ControlIcon(control.icon(), contentDescription = label, tint = iconTint,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 14.dp).size(18.dp))
                Text(
                    text = control.formatSliderValue(value),
                    fontSize = AppType.Caption2,
                    fontWeight = FontWeight.SemiBold,
                    color = style.content.copy(alpha = 0.72f),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 14.dp)
                )
            }
        }
    }
}

private fun Color.luminanceIsLight(): Boolean = (0.299f * red + 0.587f * green + 0.114f * blue) > 0.6f

/**
 * A top bar module. The title is the book's title capsule once it is at least two columns wide;
 * everything else is an ordinary module. [onClick] replaces the control's own action.
 */
@Composable
internal fun ReaderTopBarModule(
    slot: ReaderControlSlot,
    title: String,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val titleCapsule = slot.control == ReaderControl.TITLE &&
        slot.size != ReaderControlSize.SMALL && slot.size != ReaderControlSize.TALL
    if (!titleCapsule) {
        ReaderControlModule(slot, binding, style, enabled, modifier, onClick)
        return
    }
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        ReaderTitleCapsule(
            title = title,
            contentColor = style.content.copy(alpha = if (isLiquidGlass && !style.forceSolid) 0.88f else 1f),
            fallbackColor = style.background,
            glassContentScrimColor = style.glassScrim,
            isLiquidGlass = isLiquidGlass,
            forceFallback = style.forceSolid,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Top bar of a customized menu: one grid across the screen that also holds the back button and the
 * title. More always comes last and lists every available feature placed in neither bar.
 */
@Composable
internal fun ReaderCustomTopBar(
    title: String,
    onBack: () -> Unit,
    layout: ReaderBarLayout,
    bottomLayout: ReaderBarLayout,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    bgColor: Color
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current
    val menuHost = LocalLiquidGlassMenuHost.current
    val moreMenuId = remember { Any() }
    var moreAnchorBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val maxRows = rememberReaderControlMaxRows(rememberReaderBarCell(ReaderBar.TOP), reserved = 120.dp)
    val slots = layout.visibleSlots(binding)
    val moreControls = readerMoreMenuControls(binding.kind, layout, bottomLayout, binding.isAvailable)
    val moreLabels = moreControls.map { stringResource(it.labelRes()) }
    val customizeLabel = stringResource(R.string.reader_customization_title)
    val latestBinding by rememberUpdatedState(binding)

    fun openMore() {
        if (menuHost == null || moreAnchorBounds == androidx.compose.ui.geometry.Rect.Zero) return
        val items = buildList {
            moreControls.forEachIndexed { index, control ->
                add(
                    LiquidGlassMenuItem(
                        label = moreLabels[index],
                        icon = control.icon(latestBinding.isActive(control)),
                        selectedState = if (control.isToggle) ({ latestBinding.isActive(control) }) else null,
                        onClick = { latestBinding.perform(control) }
                    )
                )
            }
            binding.onCustomize?.let { customize ->
                add(LiquidGlassMenuItem(customizeLabel, AppIcons.SquaresFour,
                    dividerBefore = moreControls.isNotEmpty(), onClick = customize))
            }
        }
        menuHost.toggle(
            LiquidGlassMenuSpec(
                anchorBounds = moreAnchorBounds,
                sourceId = moreMenuId,
                width = 196.dp,
                items = items,
                anchorCornerRadius = 18.dp,
                surfaceColor = bgColor,
                contentColor = style.content,
                forceSolid = style.forceSolid
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isLiquidGlass) Modifier else Modifier.background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to bgColor,
                            0.55f to bgColor,
                            0.8f to bgColor.copy(alpha = 0.7f),
                            1.0f to bgColor.copy(alpha = 0f)
                        )
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        ReaderControlGrid(
            slots = slots,
            columns = layout.columns,
            bottomUp = false,
            gap = READER_TOP_GAP,
            maxRows = maxRows,
            modifier = Modifier
                .statusBarsPadding()
                .padding(
                    start = READER_TOP_BAR_PADDING,
                    end = READER_TOP_BAR_PADDING,
                    top = READER_MENU_TOP_PADDING,
                    bottom = 24.dp
                )
                .widthIn(max = readerBarMaxWidth(ReaderBar.TOP))
                .fillMaxWidth()
        ) { slot ->
            when (slot.control) {
                ReaderControl.BACK -> ReaderTopBarModule(slot, title, binding, style, enabled = true, onClick = onBack)
                ReaderControl.MORE -> ReaderTopBarModule(
                    slot = slot,
                    title = title,
                    binding = binding,
                    style = style,
                    enabled = true,
                    onClick = ::openMore,
                    modifier = Modifier
                        .liquidGlassMenuAnchor(moreMenuId)
                        .onGloballyPositioned { moreAnchorBounds = it.boundsInWindow() }
                )
                else -> ReaderTopBarModule(slot, title, binding, style, enabled = true)
            }
        }
    }
}

/**
 * Bottom bar of a customized menu, laid out from the bottom up. The full-width catalog and reading
 * info reuse the built-in capsules through [catalogFull] and [infoFull].
 */
@Composable
internal fun ReaderCustomBottomBar(
    layout: ReaderBarLayout,
    binding: ReaderControlBinding,
    style: ReaderControlStyle,
    visible: Boolean,
    catalogFull: @Composable () -> Unit,
    infoFull: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onBoundsChanged: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null
) {
    val eInkMode = LocalEInkMode.current
    val motionEnabled = LocalMotionEnabled.current
    val slots = layout.visibleSlots(binding)
    val maxRows = rememberReaderControlMaxRows(rememberReaderBarCell(ReaderBar.BOTTOM), reserved = 48.dp)
    val totalMillis = (ENTER_MILLIS + ENTER_STAGGER_MILLIS * ENTER_STAGGERED_ITEMS).toFloat()
    val elapsed = remember { Animatable(0f) }
    LaunchedEffect(visible, eInkMode, motionEnabled) {
        when {
            // Closing keeps the modules shown; the reader fades and slides the whole bar out.
            !visible -> Unit
            eInkMode || !motionEnabled -> elapsed.snapTo(totalMillis)
            else -> {
                elapsed.snapTo(0f)
                elapsed.animateTo(totalMillis, tween(totalMillis.toInt(), easing = LinearEasing))
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = READER_BOTTOM_BAR_PADDING, vertical = 12.dp)
            .padding(bottom = 24.dp)
            .onGloballyPositioned { coordinates -> onBoundsChanged?.invoke(coordinates.boundsInWindow(clipBounds = false)) },
        contentAlignment = Alignment.BottomCenter
    ) {
        ReaderControlGrid(
            slots = slots,
            columns = layout.columns,
            bottomUp = true,
            maxRows = maxRows,
            enterElapsed = { elapsed.value },
            modifier = Modifier.widthIn(max = readerBarMaxWidth(ReaderBar.BOTTOM)).fillMaxWidth()
        ) { slot ->
            when {
                slot.size == ReaderControlSize.FULL && slot.control == ReaderControl.CATALOG ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { catalogFull() }
                slot.size == ReaderControlSize.FULL && slot.control == ReaderControl.INFO ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { infoFull() }
                else -> ReaderControlModule(slot, binding, style, enabled = visible)
            }
        }
    }
}
