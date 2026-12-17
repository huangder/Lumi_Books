package com.huangder.lumibooks.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.animation.VisualMotion.Feel
import com.huangder.lumibooks.ui.theme.*
import kotlin.math.abs

internal fun swatchAt(x: Float, width: Float, count: Int): Int =
    if (x < 0 || x >= width || count < 1) -1
    else ((x / width * (count * 32 - 10) + 5) / 32).toInt().coerceIn(0, count - 1)

@Composable
internal fun HighlightSwatches(current: Int?, ink: Color, pick: (Int) -> Unit, expanded: Boolean = true) {
    val colors = ReaderHighlightPalette
    val count = colors.size
    val motion = LocalMotionEnabled.current
    val glass = LocalAppTheme.current == "liquid_glass" && motion && !LocalReduceTransparency.current
    val open = remember { Animatable(if (motion) 0f else 1f) }
    val latestPick by rememberUpdatedState(pick)
    var active by remember { mutableIntStateOf(-1) }
    LaunchedEffect(motion, expanded) {
        open.animateTo(if (expanded) 1f else 0f, VisualMotion.physical(if (expanded) Feel.Settle else Feel.Lead, motion))
    }
    Box(Modifier.testTag("highlightSwatches").size((count * 32 - 10).dp, 32.dp).pointerInput(count) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            try {
                active = swatchAt(down.position.x, size.width.toFloat(), count)
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed || event.changes.size > 1) break
                    change.consume()
                    active = if (change.position.y in 0f..size.height.toFloat())
                        swatchAt(change.position.x, size.width.toFloat(), count) else -1
                    if (!change.pressed) {
                        if (active >= 0) latestPick(active)
                        break
                    }
                }
            } finally {
                active = -1
            }
        }
    }) {
        // Only the short neck between separating drops is drawn. No blur pass.
        if (glass) {
            val neck = remember { Path() }
            Canvas(Modifier.matchParentSize()) {
                val step = 32.dp.toPx() * open.value
                val radius = 11.dp.toPx()
                if (step > radius && step < 2.8f * radius) {
                    val y = center.y
                    val h = radius * .68f
                    val waist = h * (2.8f - step / radius).coerceIn(0f, 1f)
                    repeat(count - 1) { i ->
                        val x = center.x + (i - (count - 1) / 2f) * step
                        val mid = x + step / 2
                        neck.reset()
                        neck.moveTo(x, y - h)
                        neck.cubicTo(mid, y - waist, mid, y - waist, x + step, y - h)
                        neck.lineTo(x + step, y + h)
                        neck.cubicTo(mid, y + waist, mid, y + waist, x, y + h)
                        neck.close()
                        drawPath(neck, lerp(colors[i].second, colors[i + 1].second, .5f), alpha = waist / h)
                    }
                }
            }
        }
        colors.forEachIndexed { i, (_, color) ->
            val label = stringResource(R.string.annotation_tag_color_number, i + 1)
            val scale by animateFloatAsState(if (active == i) 1.22f else 1f,
                VisualMotion.physical(Feel.Pop, motion), label = "swatchScale")
            val shift by animateFloatAsState(if (active >= 0 && abs(i - active) == 1) (i - active) * 2f else 0f,
                VisualMotion.physical(Feel.Follow, motion), label = "swatchShift")
            Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.CenterLeft).absoluteOffset(x = (i * 32).dp)
                .size(22.dp).graphicsLayer {
                    translationX = ((i - (count - 1) / 2f) * 32 * (open.value - 1f) + shift).dp.toPx()
                    scaleX = scale
                    scaleY = scale
                }.semantics {
                    contentDescription = label
                    selected = current == i
                    role = Role.Button
                    onClick { latestPick(i); true }
                }.background(color, CircleShape)
                .then(if (current == i || active == i) Modifier.border(2.dp, ink, CircleShape) else Modifier))
        }
    }
}
