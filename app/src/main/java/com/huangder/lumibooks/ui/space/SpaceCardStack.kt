package com.huangder.lumibooks.ui.space

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** How far each card behind sits above the one in front, so its top edge peeks out. */
internal val StackPeekStep = 9.dp

internal fun stackDestination(front: Int, count: Int, drag: Float): Int =
    (front + if (drag > 0f) count - 1 else 1) % count

/**
 * A pile of cards, like a stacked home-screen widget turned on its side. The front card follows a
 * horizontal swipe and tilts with it; past a third of the width (or on a fling) it flies off and
 * slips back under the pile while the next card rises into place. A right swipe draws the last
 * card out from underneath. The cards behind peek out over the top edge, a little smaller, turned a few
 * degrees and veiled. Vertical swipes are left to whatever scrolls around the pile.
 *
 * [equalHeights]: the pile takes the height of its tallest card seen so far and every card fills
 * it (for cards that size to their text). Otherwise the pile's size comes from [modifier].
 * [card] draws card [index]; it gets the full slot and should paint its own surface.
 */
@Composable
internal fun SpaceCardStack(
    count: Int,
    colors: SpaceColors,
    corner: Dp,
    modifier: Modifier = Modifier,
    peek: Int = 2,
    equalHeights: Boolean = false,
    onFrontChange: (Int) -> Unit = {},
    card: @Composable (index: Int, isFront: Boolean) -> Unit
) {
    if (count <= 0) return
    val motion = LocalMotionEnabled.current && !colors.eInk
    // Reduce motion still crossfades the swap; e-ink simply switches.
    val fadeOnly = !LocalMotionEnabled.current && !colors.eInk
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val stepPx = with(density) { StackPeekStep.toPx() }
    val cornerPx = with(density) { corner.toPx() }
    var front by remember { mutableIntStateOf(0) }
    var grip by remember { mutableFloatStateOf(1f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    // After a swap the cards behind are still a step back; this eases to 0 as they rise.
    var rise by remember { mutableFloatStateOf(0f) }
    // The card that was swiped away, travelling back under the pile.
    var leaving by remember { mutableStateOf<Int?>(null) }
    var leaveFromX by remember { mutableFloatStateOf(0f) }
    var leaveT by remember { mutableFloatStateOf(0f) }
    var fade by remember { mutableFloatStateOf(1f) }
    var drawingPrevious by remember { mutableStateOf(false) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    var tallest by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val latestCount by rememberUpdatedState(count)
    val latestOnFront by rememberUpdatedState(onFrontChange)
    val latestMotion by rememberUpdatedState(motion)
    val latestFadeOnly by rememberUpdatedState(fadeOnly)

    /** A new touch lands mid-animation: jump to the settled pile and follow the finger from there. */
    fun interrupt() {
        settleJob?.cancel()
        rise = 0f
        leaving = null
        leaveT = 0f
        drawingPrevious = false
        fade = 1f
    }

    androidx.compose.runtime.LaunchedEffect(count, motion, fadeOnly) {
        interrupt()
        dragX = 0f
        front %= count
    }

    fun advance() {
        interrupt()
        val old = front % latestCount
        val next = stackDestination(old, latestCount, dragX)
        if (!latestMotion) {
            settleJob = scope.launch {
                if (latestFadeOnly) animate(1f, 0f, animationSpec = tween(75)) { v, _ -> fade = v }
                front = next
                latestOnFront(next)
                dragX = 0f
                if (latestFadeOnly) animate(0f, 1f, animationSpec = tween(75)) { v, _ -> fade = v }
            }
            return
        }
        if (dragX > 0f) {
            // Clear the front card's left edge before changing the draw order. The old front
            // then sinks one slot while the incoming card settles over it from the left.
            drawingPrevious = true
            settleJob = scope.launch {
                animate(dragX, widthPx * 0.62f, animationSpec = tween(100)) { v, _ -> dragX = v }
                front = next
                latestOnFront(next)
                dragX = 0f
                animate(0f, 1f, animationSpec = tween(210, easing = FastOutSlowInEasing)) { v, _ -> leaveT = v }
                drawingPrevious = false
                leaveT = 0f
            }
            return
        }
        // The swiped card swings a little further out, then slides back and tucks under the
        // pile, while the card behind it rises to the front from wherever the swipe left it.
        val progress = (abs(dragX) / widthPx).coerceIn(0f, 1f)
        leaveFromX = dragX
        leaving = old
        leaveT = 0f
        front = next
        latestOnFront(next)
        dragX = 0f
        rise = 1f - progress
        settleJob = scope.launch {
            launch {
                animate(rise, 0f, 0f, spring(dampingRatio = 0.8f, stiffness = 380f)) { v, _ -> rise = v }
            }
            animate(0f, 1f, 0f, spring(dampingRatio = 1f, stiffness = 240f, visibilityThreshold = 0.002f)) { v, _ -> leaveT = v }
            leaving = null
        }
    }

    fun settleBack(velocity: Float) {
        interrupt()
        settleJob = scope.launch {
            if (latestMotion) {
                val direction = sign(dragX)
                animate(dragX, 0f, velocity, spring(dampingRatio = 0.82f, stiffness = 460f)) { v, _ ->
                    dragX = direction * (direction * v).coerceAtLeast(0f)
                }
            } else {
                dragX = 0f
            }
        }
    }

    /** Shrinks, lifts, tilts and hazes a card [e] steps behind the front. */
    fun Modifier.haze(e: () -> Float): Modifier = drawWithContent {
        drawContent()
        val depth = e()
        if (depth <= 0.01f) return@drawWithContent
        if (colors.eInk) {
            drawRoundRect(
                androidx.compose.ui.graphics.Color.Black,
                cornerRadius = CornerRadius(cornerPx), style = Stroke(1.dp.toPx())
            )
        } else {
            // Cards further back sit in a soft haze, like frosted acrylic.
            drawRoundRect(colors.panel.copy(alpha = (0.26f * depth).coerceIn(0f, 0.55f)), cornerRadius = CornerRadius(cornerPx))
        }
    }

    // Every card stays composed (piles are short), and each keeps its key as it moves through
    // the pile, so a swap only changes layer transforms: nothing is rebuilt mid-swipe.
    val previous = stringResource(com.huangder.lumibooks.R.string.space_previous_card)
    val next = stringResource(com.huangder.lumibooks.R.string.space_next_card)
    androidx.compose.ui.layout.Layout(
        modifier = modifier
            .semantics {
                if (count > 1) customActions = listOf(
                    CustomAccessibilityAction(previous) { dragX = 1f; advance(); true },
                    CustomAccessibilityAction(next) { dragX = -1f; advance(); true }
                )
            }
            .onSizeChanged {
                widthPx = it.width.coerceAtLeast(1).toFloat()
                // Remember the tallest card seen so the pile never shrinks under the finger.
                if (equalHeights && it.height > tallest) tallest = it.height
            }
            .pointerInput(count, motion, fadeOnly) {
                if (count <= 1) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var total = Offset.Zero
                    var claimed = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!claimed) {
                            if (change.isConsumed) return@awaitEachGesture
                            total += change.positionChange()
                            if (total.getDistance() > viewConfiguration.touchSlop) {
                                // Only a clearly sideways swipe belongs to the pile.
                                if (abs(total.x) <= abs(total.y) * 1.2f) return@awaitEachGesture
                                claimed = true
                                val retained = if (leaving == null && !drawingPrevious) dragX else 0f
                                interrupt()
                                grip = 1.24f - .68f * (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragX = retained + total.x - sign(total.x) * viewConfiguration.touchSlop
                                tracker.addPosition(change.uptimeMillis, change.position)
                                change.consume()
                            }
                        } else {
                            tracker.addPosition(change.uptimeMillis, change.position)
                            dragX = (dragX + change.positionChange().x).coerceIn(-widthPx, widthPx)
                            change.consume()
                        }
                    }
                    if (!claimed) return@awaitEachGesture
                    val velocity = tracker.calculateVelocity().x
                    val flung = abs(velocity) > 900f * density.density && sign(velocity) == sign(dragX)
                    if (abs(dragX) > widthPx * 0.35f || flung) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        advance()
                    } else {
                        settleBack(velocity)
                    }
                }
            },
        content = {
            val gone = leaving?.takeIf { it < count }
            // Where the swiped card ends: the last peeking slot, or just behind it (faded) in a deep pile.
            val endDepth = minOf(count - 1, peek + 1).toFloat()
            val hiddenAtEnd = count - 1 > peek
            val base = front % count
            // Back to front; the returning card is drawn first, under everything.
            val order = buildList {
                if (gone != null) add(-1 to gone)
                for (d in count - 1 downTo 0) {
                    val index = (base + d) % count
                    if (index != gone) add(d to index)
                }
            }
            for ((d, index) in order) {
                key(index) {
                    val layer = if (d < 0) {
                        Modifier
                            .graphicsLayer {
                                val t = leaveT
                                val dir = sign(leaveFromX).takeIf { it != 0f } ?: -1f
                                val e = endDepth * t
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                translationX = leaveFromX * (1f - t) + dir * widthPx * 0.22f * kotlin.math.sin(Math.PI.toFloat() * t)
                                val s = 1f - 0.06f * e
                                scaleX = s
                                scaleY = s
                                translationY = -stepPx * e
                                rotationZ = (leaveFromX / widthPx * 8f * grip) * (1f - t) + stackTilt(endDepth) * t
                                alpha = if (hiddenAtEnd) (1f - t * t) else 1f
                            }
                            .haze { endDepth * leaveT }
                    } else {
                        fun depth(): Float {
                            if (!motion) return d.toFloat()
                            if (drawingPrevious && dragX == 0f) {
                                return if (d == 0) 0.45f * (1f - leaveT) else d - (1f - leaveT) * 0.55f
                            }
                            if (dragX > 0f) {
                                val pull = (dragX / (widthPx * 0.62f)).coerceIn(0f, 1f)
                                return if (d == count - 1) endDepth + (0.45f - endDepth) * pull else d + 0.45f * pull
                            }
                            val progress = (-dragX / widthPx).coerceIn(0f, 1f)
                            return if (d == 0) rise else (d + rise - progress).coerceAtLeast(0f)
                        }
                        Modifier
                            .graphicsLayer {
                                val e = depth()
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                val s = 1f - 0.06f * e.coerceAtMost(peek + 1f)
                                scaleX = s
                                scaleY = s
                                translationY = -stepPx * e.coerceAtMost(peek + 1f)
                                val returning = drawingPrevious && dragX == 0f
                                val pull = (dragX / (widthPx * 0.62f)).coerceIn(0f, 1f)
                                translationX = when {
                                    !motion -> 0f
                                    returning && d == 0 -> -widthPx * 0.64f * (1f - leaveT)
                                    returning && d == 1 -> widthPx * 0.38f * (1f - leaveT)
                                    dragX > 0f && d == count - 1 -> -widthPx * 0.64f * pull
                                    dragX > 0f && d == 0 -> widthPx * 0.38f * pull
                                    d == 0 -> dragX
                                    else -> 0f
                                }
                                rotationZ = stackTilt(e) + translationX / widthPx * 8f * grip
                                alpha = if (d == 0) fade else (peek + 1f - e).coerceIn(0f, 1f)
                            }
                            .haze { depth().coerceAtMost(peek + 1f) }
                    }
                    Box(if (d == 0) layer else layer.clearAndSetSemantics {}, propagateMinConstraints = true) {
                        card(index, d == 0)
                    }
                }
            }
            if (count > 1) StackDots(count = count, current = base, colors = colors, modifier = Modifier)
        }
    ) { measurables, constraints ->
        val dots = if (count > 1) measurables.last() else null
        val cards = if (dots != null) measurables.dropLast(1) else measurables
        val width = constraints.maxWidth
        val placeables = if (equalHeights) {
            // Size to the tallest card; shorter ones are stretched to match on the next pass.
            val min = maxOf(tallest, constraints.minHeight).coerceAtMost(constraints.maxHeight)
            cards.map { it.measure(constraints.copy(minWidth = width, maxWidth = width, minHeight = min)) }
        } else {
            cards.map { it.measure(androidx.compose.ui.unit.Constraints.fixed(width, constraints.maxHeight)) }
        }
        val height = if (equalHeights) {
            (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        } else constraints.maxHeight
        val dotsPlaceable = dots?.measure(androidx.compose.ui.unit.Constraints())
        layout(width, height) {
            placeables.forEach { it.place(0, 0) }
            dotsPlaceable?.let {
                it.place(width - it.width + 9.dp.roundToPx(), (height - it.height) / 2)
            }
        }
    }
}

/** Tilt for a card [e] steps behind the front: +3°, then −2.5°, then +1.5°. */
private fun stackTilt(e: Float): Float = when {
    e <= 1f -> 3f * e
    e <= 2f -> 3f + (-2.5f - 3f) * (e - 1f)
    else -> -2.5f + (1.5f + 2.5f) * (e - 2f).coerceAtMost(1f)
}

/** Page dots down the pile's right edge, outside the card, like a stacked widget's. */
@Composable
private fun StackDots(count: Int, current: Int, colors: SpaceColors, modifier: Modifier) {
    val active = if (colors.eInk) androidx.compose.ui.graphics.Color.Black else AppColors.Accent
    val idle = if (colors.eInk) androidx.compose.ui.graphics.Color(0xFF999999) else colors.cardInkSoft.copy(alpha = 0.35f)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        repeat(count) { i ->
            Box(
                Modifier
                    .width(4.dp)
                    .height(if (i == current) 10.dp else 4.dp)
                    .clip(CircleShape)
                    .background(if (i == current) active else idle)
            )
        }
    }
}
