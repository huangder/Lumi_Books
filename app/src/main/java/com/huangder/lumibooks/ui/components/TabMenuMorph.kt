package com.huangder.lumibooks.ui.components

import androidx.compose.animation.core.Animatable
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.hypot

/*
 * The statistics tab's shortcut menu. Instead of popping a separate window, the tab capsule's
 * own surface grows upward into a short list, its tabs fading out as the rows fade in, and the
 * tab indicator travels up to become the row highlight. Closing runs the same motion backwards
 * from wherever it is, so an interrupted open or close never jumps.
 */

/** Height of one shortcut row. */
internal val TabMenuRowHeight: Dp = 48.dp

/** Space above the first and below the last row. */
internal val TabMenuPadding: Dp = 8.dp

/** Horizontal inset of the row highlight from the panel's edge. */
internal val TabMenuHighlightInset: Dp = 8.dp

/** Height the capsule grows to for [rowCount] rows. */
internal fun tabMenuPanelHeight(rowCount: Int): Dp = TabMenuRowHeight * rowCount + TabMenuPadding * 2

/** Spring stiffness for a settle that takes roughly [responseSeconds], independent of damping. */
private fun stiffnessFor(responseSeconds: Float): Float {
    val omega = 2.0 * PI / responseSeconds
    return (omega * omega).toFloat()
}

/**
 * Initial velocity for a critically damped spring that starts at rest at 0, so it swells to
 * [peak] and settles back; x(t) = v·t·e^(−ωt) peaks at v / (ω·e).
 */
private fun kickVelocity(peak: Float, responseSeconds: Float): Float =
    (peak * (2.0 * PI / responseSeconds) * E).toFloat()

internal object TabMenuMotion {
    /** Opening: quick, with a small overshoot so the panel lands softly. */
    val Open get() = spring<Float>(dampingRatio = 0.72f, stiffness = stiffnessFor(0.35f))

    /** Closing: a little faster and nearly critically damped. */
    val Close get() = spring<Float>(dampingRatio = 0.94f, stiffness = stiffnessFor(0.28f))

    /** The highlight gliding between rows; under-damped so it feels attached to the finger. */
    val Row get() = spring<Float>(dampingRatio = 0.58f, stiffness = stiffnessFor(0.38f))

    /** Highlight appearing or fading. */
    val Fade get() = spring<Float>(dampingRatio = 1f, stiffness = stiffnessFor(0.22f))

    private const val PinchOpenResponse = 0.50f
    private const val PinchCloseResponse = 0.36f
    val PinchOpen get() = spring<Float>(dampingRatio = 1f, stiffness = stiffnessFor(PinchOpenResponse))
    val PinchClose get() = spring<Float>(dampingRatio = 1f, stiffness = stiffnessFor(PinchCloseResponse))

    /** How far the capsule narrows, as a fraction of its width, at the moment it opens or closes. */
    val PinchOpenKick = kickVelocity(0.05f, PinchOpenResponse)
    val PinchCloseKick = kickVelocity(0.04f, PinchCloseResponse)

    /** Upper bound for the pinch, so a rapid open/close/open never folds the glass. */
    const val MaxPinch = 0.12f
}

internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Tab content visibility while the capsule turns into the panel. */
internal fun tabMenuTabsAlpha(morph: Float): Float = 1f - smoothstep(0f, 0.6f, morph)

/** Row visibility; rows nearer the bar appear first so the list unfolds upward. */
internal fun tabMenuRowAlpha(morph: Float, row: Int, rowCount: Int): Float {
    val start = 0.2f + 0.07f * (rowCount - 1 - row).coerceAtLeast(0)
    return smoothstep(start, start + 0.6f, morph)
}

@Stable
class TabMenuState internal constructor(private val scope: CoroutineScope) {
    var isOpen by mutableStateOf(false)
        private set

    /** Row the finger (or keyboard) points at, or -1. */
    var highlightedRow by mutableIntStateOf(-1)
        private set

    /** 0 = tab capsule, 1 = shortcut panel. Overshoots slightly while opening. */
    internal val morph = Animatable(0f)

    /** Fraction the glass is briefly shortened along the bar as it opens and closes. */
    internal val pinch = Animatable(0f)

    /** Row the highlight sits on, animated between rows. */
    internal val rowIndicator = Animatable(0f)

    /** Highlight opacity; it only shows while a row is targeted. */
    internal val rowVisibility = Animatable(0f)

    /** True from the moment the menu starts opening until it has fully closed again. */
    val isVisible: Boolean by derivedStateOf { isOpen || morph.value > 0.001f }

    internal var motionEnabled = true
    internal var rowCount = 0

    /** Set by the tab bar to hand its indicator over to the menu and take it back. */
    internal var onOpened: () -> Unit = {}
    internal var onClosed: () -> Unit = {}

    fun open() {
        if (isOpen || rowCount == 0) return
        isOpen = true
        highlightedRow = -1
        scope.launch {
            rowVisibility.snapTo(0f)
            // The highlight rises from the bar, so it starts on the row closest to it.
            rowIndicator.snapTo((rowCount - 1).toFloat())
        }
        animateMorph(1f)
        kickPinch(TabMenuMotion.PinchOpen, TabMenuMotion.PinchOpenKick)
        onOpened()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        animateMorph(0f)
        kickPinch(TabMenuMotion.PinchClose, TabMenuMotion.PinchCloseKick)
        onClosed()
    }

    internal fun highlight(row: Int) {
        val target = if (row in 0 until rowCount) row else -1
        if (target == highlightedRow) return
        highlightedRow = target
        if (target >= 0) scope.launch {
            // Coming back from nothing, the highlight appears in place instead of sliding in.
            if (!motionEnabled || rowVisibility.value < 0.05f) rowIndicator.snapTo(target.toFloat())
            else rowIndicator.animateTo(target.toFloat(), TabMenuMotion.Row)
        }
        scope.launch {
            val visibility = if (target >= 0) 1f else 0f
            if (motionEnabled) rowVisibility.animateTo(visibility, TabMenuMotion.Fade)
            else rowVisibility.snapTo(visibility)
        }
    }

    private fun animateMorph(target: Float) {
        scope.launch {
            if (motionEnabled) {
                // animateTo continues from the current velocity, so reversing mid-way stays smooth.
                morph.animateTo(target, if (target > 0f) TabMenuMotion.Open else TabMenuMotion.Close)
            } else {
                morph.snapTo(target)
            }
        }
    }

    private fun kickPinch(spec: androidx.compose.animation.core.SpringSpec<Float>, kick: Float) {
        if (!motionEnabled) return
        scope.launch {
            pinch.animateTo(0f, spec, initialVelocity = pinch.velocity.coerceAtLeast(0f) + kick)
        }
    }
}

@Composable
fun rememberTabMenuState(): TabMenuState {
    val scope = rememberCoroutineScope()
    val motionEnabled = LocalMotionEnabled.current && !LocalEInkMode.current
    val state = remember(scope) { TabMenuState(scope) }
    SideEffect { state.motionEnabled = motionEnabled }
    return state
}

/**
 * Opens the menu when a pressed pointer rests on the trigger slot: it must stay inside the slot,
 * within [stillRadius] of where it settled, for [holdMillis]. A long press qualifies, and so does
 * dragging the indicator onto the slot and holding it there; a quick swipe never rests, so it
 * only switches tabs.
 */
internal class TabMenuHoldTracker(private val holdMillis: Long, private val stillRadius: Float) {
    private var anchored = false
    private var anchorX = 0f
    private var anchorY = 0f
    private var since = 0L

    /** Feeds a pointer sample; returns true once the pointer has rested long enough. */
    fun update(x: Float, y: Float, inSlot: Boolean, timeMillis: Long): Boolean {
        if (!inSlot) {
            anchored = false
            return false
        }
        if (!anchored || hypot(x - anchorX, y - anchorY) > stillRadius) {
            anchored = true
            anchorX = x
            anchorY = y
            since = timeMillis
            return false
        }
        return timeMillis - since >= holdMillis
    }

    /** When a pointer that stays put would open the menu, or null while it is not resting in the slot. */
    fun deadline(): Long? = if (anchored) since + holdMillis else null
}

internal enum class TabMenuRelease { Select, Stay, Close }

/**
 * Follows the finger that opened the menu. Rows only respond after the finger has left the
 * point where the menu opened, so lifting a long press does not pick the row that happens to
 * be under it.
 */
internal class TabMenuRowTracker(private val armDistance: Float) {
    var armed = false
        private set
    private var originX = 0f
    private var originY = 0f

    fun start(x: Float, y: Float, armed: Boolean) {
        originX = x
        originY = y
        this.armed = armed
    }

    fun move(x: Float, y: Float) {
        if (armed) return
        // Moving up toward the rows arms quickly; a sideways wander needs a longer travel.
        if (originY - y > armDistance || hypot(x - originX, y - originY) > armDistance * 2f) armed = true
    }

    fun release(row: Int, insidePanel: Boolean): TabMenuRelease = when {
        armed && row >= 0 -> TabMenuRelease.Select
        !armed || insidePanel -> TabMenuRelease.Stay
        else -> TabMenuRelease.Close
    }
}

/**
 * Row hit testing in the capsule's coordinates. The panel is anchored to the capsule's bottom
 * edge, so rows keep their place while the capsule is still growing.
 */
internal class TabMenuGeometry(
    private val rowCount: Int,
    private val rowHeight: Float,
    private val padding: Float
) {
    val panelHeight: Float get() = rowCount * rowHeight + padding * 2f

    fun rowAt(x: Float, y: Float, width: Float, height: Float): Int {
        if (x < 0f || x > width) return -1
        val local = y - (height - panelHeight) - padding
        if (local < 0f || local >= rowCount * rowHeight) return -1
        return (local / rowHeight).toInt().coerceIn(0, rowCount - 1)
    }

    fun contains(x: Float, y: Float, width: Float, height: Float): Boolean =
        x in 0f..width && y in (height - panelHeight)..height
}

/**
 * The capsule observes presses before the prism. A tap on the selected trigger or a hold
 * takes over the gesture. Swipes and taps on the other tabs continue to the tab selector.
 */
internal fun Modifier.tabMenuGestures(
    state: TabMenuState,
    canOpen: () -> Boolean,
    inTriggerSlot: (Offset) -> Boolean,
    tapOpensMenu: () -> Boolean,
    geometry: () -> TabMenuGeometry,
    onSelect: (Int) -> Unit
): Modifier = pointerInput(state) {
    val armDistance = 12.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (state.isOpen) {
            // Menu already open: any touch on it is a row pick.
            down.consume()
            trackRows(state, down.id, down.position, armed = true, armDistance, geometry, onSelect)
            return@awaitEachGesture
        }
        if (!canOpen()) return@awaitEachGesture
        val touchSlop = viewConfiguration.touchSlop
        val hold = TabMenuHoldTracker(viewConfiguration.longPressTimeoutMillis, touchSlop)
        var tappingTrigger = tapOpensMenu() && inTriggerSlot(down.position)
        var position = down.position
        var now = down.uptimeMillis
        var rested = hold.update(position.x, position.y, inTriggerSlot(position), now)
        while (!rested) {
            val deadline = hold.deadline()
            val event = if (deadline == null) {
                awaitPointerEvent(PointerEventPass.Initial)
            } else {
                withTimeoutOrNull((deadline - now).coerceAtLeast(1L)) {
                    awaitPointerEvent(PointerEventPass.Initial)
                }
            }
            if (event == null) {
                // No movement until the deadline: the finger is resting on the slot.
                rested = true
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
            tappingTrigger = tappingTrigger && !change.isConsumed && inTriggerSlot(change.position) &&
                (change.position - down.position).getDistance() <= touchSlop &&
                event.changes.none { it.id != down.id && it.pressed }
            if (!change.pressed) {
                if (tappingTrigger && tapOpensMenu() && canOpen()) {
                    change.consume()
                    state.open()
                }
                return@awaitEachGesture
            }
            position = change.position
            now = change.uptimeMillis
            rested = hold.update(position.x, position.y, inTriggerSlot(position), now)
        }
        if (!canOpen()) return@awaitEachGesture
        state.open()
        if (!state.isOpen) return@awaitEachGesture
        trackRows(state, down.id, position, armed = false, armDistance, geometry, onSelect)
    }
}

private suspend fun AwaitPointerEventScope.trackRows(
    state: TabMenuState,
    pointer: PointerId,
    origin: Offset,
    armed: Boolean,
    armDistance: Float,
    geometry: () -> TabMenuGeometry,
    onSelect: (Int) -> Unit
) {
    // The menu grows upwards and pinches around its centre. Track movement relative
    // to its fixed bottom centre so the animation itself cannot arm a stationary hold.
    val tracker = TabMenuRowTracker(armDistance).also {
        it.start(origin.x - size.width / 2f, origin.y - size.height, armed)
    }
    fun rowAt(point: Offset) =
        geometry().rowAt(point.x, point.y, size.width.toFloat(), size.height.toFloat())
    if (armed) state.highlight(rowAt(origin))
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
        val change = event.changes.firstOrNull { it.id == pointer } ?: return
        val point = change.position
        if (!state.isOpen) return
        tracker.move(point.x - size.width / 2f, point.y - size.height)
        if (!change.pressed) {
            val row = rowAt(point)
            val inside = geometry().contains(point.x, point.y, size.width.toFloat(), size.height.toFloat())
            when (tracker.release(row, inside)) {
                TabMenuRelease.Select -> onSelect(row)
                TabMenuRelease.Stay -> state.highlight(-1)
                TabMenuRelease.Close -> state.close()
            }
            return
        }
        state.highlight(if (tracker.armed) rowAt(point) else -1)
    }
}

/**
 * The shortcut rows. Drawn twice by the glass bar: once visibly, and once into the layer the
 * indicator lens samples, so the highlighted row reads through the lens.
 */
@Composable
internal fun TabMenuRows(
    items: List<LiquidGlassMenuItem>,
    contentColor: Color,
    morph: () -> Float,
    accessible: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.padding(vertical = TabMenuPadding)) {
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TabMenuRowHeight)
                    .graphicsLayer {
                        val reveal = tabMenuRowAlpha(morph(), index, items.size)
                        alpha = reveal * if (item.enabled) 1f else 0.4f
                        translationY = (1f - reveal) * 8.dp.toPx()
                    }
                    .then(
                        if (accessible) {
                            Modifier.semantics {
                                role = Role.Button
                                if (!item.enabled) disabled()
                                onClick(label = item.label) {
                                    onSelect(index)
                                    true
                                }
                            }
                        } else {
                            Modifier.clearAndSetSemantics {}
                        }
                    )
                    .padding(horizontal = TabMenuHighlightInset + 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item.icon?.let { icon ->
                    ControlIcon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                }
                Text(
                    text = item.label,
                    color = contentColor,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
