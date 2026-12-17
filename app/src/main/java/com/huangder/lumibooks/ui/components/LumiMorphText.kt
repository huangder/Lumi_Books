package com.huangder.lumibooks.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalEInkMode

// Align numeric runs by place, then match unchanged label characters in reading order.
internal fun morphOrigins(old: String, next: String): IntArray {
    val result = IntArray(next.length) { -1 }
    var cursor = 0
    for (i in next.indices) {
        if (next[i].isDigit()) continue
        val j = old.indexOf(next[i], cursor)
        if (j >= 0) {
            result[i] = j
            cursor = j + 1
        }
    }
    val runs = numberRuns
    runs.findAll(old).zip(runs.findAll(next)).forEach { (a, b) ->
        val fraction = b.range.first > 0 && next[b.range.first - 1] == '.'
        repeat(minOf(a.value.length, b.value.length)) { k ->
            val i = if (fraction) b.range.first + k else b.range.last - k
            val j = if (fraction) a.range.first + k else a.range.last - k
            if (next[i] == old[j]) result[i] = j
        }
    }
    return result
}

private val numberRuns = Regex("[0-9]+")

private class MorphFrame {
    var target: TextLayoutResult? = null
    var source: TextLayoutResult? = null
    var origins = IntArray(0)
    var direction = 1f
}

@Composable
internal fun LumiMorphText(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    maxLines: Int = 1, softWrap: Boolean = false, overflow: TextOverflow = TextOverflow.Ellipsis
) = LumiMorphText(AnnotatedString(text), modifier, color, fontSize, fontWeight, maxLines, softWrap, overflow)

@Composable
internal fun LumiMorphText(
    text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null,
    maxLines: Int = 1, softWrap: Boolean = false, overflow: TextOverflow = TextOverflow.Ellipsis
) {
    val value = text.text
    // Preserve native shaping for bidi, combining sequences, emoji and long strings.
    val enabled = LocalMotionEnabled.current && !LocalEInkMode.current && value.length in 1..32 &&
        value.all { it in ' '..'~' || it.code in 0x4e00..0x9fff || it.code in 0x3041..0x3096 ||
            it.code in 0xac00..0xd7a3 || it in "…·：，。" }
    if (!enabled) {
        Text(text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
            maxLines = maxLines, softWrap = softWrap, overflow = overflow)
        return
    }
    val frame = remember { MorphFrame() }
    val progress = remember { Animatable(1f) }
    val numeric = value.any(Char::isDigit)
    LaunchedEffect(value) {
        if (frame.source != null || frame.target?.layoutInput?.text?.text?.let { it != value } == true) {
            // During rapid scrubbing keep the latest digits legible rather than restarting at zero.
            val carry = if (numeric) (1f - progress.value) * .64f else 0f
            progress.snapTo(carry)
            progress.animateTo(1f, VisualMotion.tween(if (numeric) 195 else 295,
                easing = androidx.compose.animation.core.CubicBezierEasing(.23f, .36f, .28f, 1f)))
            frame.source = null
        }
    }
    val width = if (numeric) Modifier else Modifier.animateContentSize(VisualMotion.spring(.90f, 365f))
    Text(text, modifier.then(width).drawWithContent {
        val from = frame.source
        val to = frame.target
        val t = progress.value
        if (t >= 1f || from == null || to == null || to.layoutInput.text.text != value ||
            from.hasVisualOverflow || to.hasVisualOverflow || from.lineCount != 1 || to.lineCount != 1) {
            drawContent()
            return@drawWithContent
        }
        val dy = size.height * .52f * frame.direction
        val travel = t + .22f * t * (1f - t)
        clipRect {
            fun glyph(layout: TextLayoutResult, i: Int, x: Float, y: Float, opacity: Float) {
                val box = layout.getBoundingBox(i)
                translate(x, y) {
                    clipRect(box.left, 0f, box.right, layout.size.height.toFloat()) {
                        drawText(layout, topLeft = Offset.Zero, alpha = opacity)
                    }
                }
            }
            for (j in from.layoutInput.text.indices) {
                if (j !in frame.origins) glyph(from, j, 0f, -dy * t, 1f - t)
            }
            for (i in value.indices) {
                val j = frame.origins[i]
                if (j < 0) glyph(to, i, 0f, dy * (1f - travel), t)
                else glyph(to, i, (from.getBoundingBox(j).left - to.getBoundingBox(i).left) * (1f - travel), 0f, 1f)
            }
        }
    }, color = color, fontSize = fontSize, fontWeight = fontWeight, maxLines = maxLines,
        softWrap = softWrap, overflow = overflow, onTextLayout = { layout ->
            val old = frame.target
            if (old != null && old.layoutInput.text.text != value) {
                val before = old.layoutInput.text.text
                frame.origins = morphOrigins(before, value)
                frame.source = old
                val a = before.filter(Char::isDigit).toLongOrNull()
                val b = value.filter(Char::isDigit).toLongOrNull()
                frame.direction = if (a != null && b != null && a > b) -1f else 1f
            }
            frame.target = layout
        })
}

@Composable
internal fun Modifier.lumiPress(source: InteractionSource): Modifier {
    if (!LocalMotionEnabled.current || LocalEInkMode.current) return this
    val pressed by source.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) .965f else 1f,
        VisualMotion.physical(if (pressed) VisualMotion.Feel.Press else VisualMotion.Feel.Release, true),
        label = "controlPress")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
internal fun DrawnCheck(color: Color, edge: Dp, fraction: Float) {
    Canvas(Modifier.size(edge)) {
        val a = Offset(size.width * .12f, size.height * .52f)
        val b = Offset(size.width * .39f, size.height * .78f)
        val c = Offset(size.width * .90f, size.height * .22f)
        val p = fraction.coerceIn(0f, 1f)
        if (p > 0) drawLine(color, a, a + (b - a) * (p / .34f).coerceAtMost(1f),
            size.width * .15f, StrokeCap.Round)
        if (p > .34f) drawLine(color, b, b + (c - b) * ((p - .34f) / .66f),
            size.width * .15f, StrokeCap.Round)
    }
}

@Composable
internal fun SuccessTick(color: Color) {
    val motion = LocalMotionEnabled.current && !LocalEInkMode.current
    val tick = remember(motion) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(tick) { if (motion) tick.animateTo(1f, VisualMotion.tween(235)) }
    DrawnCheck(color, 20.dp, tick.value)
}
