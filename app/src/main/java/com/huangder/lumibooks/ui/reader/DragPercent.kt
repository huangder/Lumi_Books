package com.huangder.lumibooks.ui.reader

import kotlinx.coroutines.flow.first
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.theme.*

@Composable
internal fun DragPercent(value: Float, dragging: Boolean, color: Color) {
    val text = formatReadingProgressPercent(value)
    if (!LocalMotionEnabled.current) {
        Text(text, fontSize = AppType.Footnote, fontWeight = FontWeight.Bold, color = color)
        return
    }
    val px = with(LocalDensity.current) { AppType.Footnote.toPx() }
    val paint = remember(px) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textSize = px
            textAlign = Paint.Align.CENTER
        }
    }
    val cell = remember(px) { paint.measureText("0") }
    val line = px * 1.45f
    val zoom by animateFloatAsState(if (dragging) 1.08f else 1f,
        VisualMotion.physical(VisualMotion.Feel.Release, true), label = "percentZoom")
    val current = text.padStart(7)
    val latest by rememberUpdatedState(current)
    val latestValue by rememberUpdatedState(value)
    var displayed by remember { mutableStateOf(current) }
    var previous by remember { mutableStateOf(current) }
    var offset by remember { mutableFloatStateOf(0f) }
    // A single frame loop samples the latest number. Intermediate targets are never queued.
    LaunchedEffect(dragging) {
        offset = 0f
        if (!dragging) return@LaunchedEffect
        displayed = latest
        var last = latest
        var lastValue = latestValue
        var start = 0L
        var launchOffset = 0f
        val duration = VisualMotion.durationMillis(145).coerceAtLeast(1) * 1_000_000L
        while (true) {
            if (offset == 0f && latest == last) {
                androidx.compose.runtime.snapshotFlow { latest }.first { it != last }
            }
            withFrameNanos { now ->
                if (latest != last) {
                    previous = last
                    val direction = if (latestValue > lastValue) 1f else -1f
                    // Keep the incoming digit under the finger during fast reversals.
                    launchOffset = if (offset == 0f) direction * .55f
                        else direction * .24f + offset * .34f
                    last = latest
                    displayed = last
                    lastValue = latestValue
                    start = now
                }
                val remaining = (1f - (now - start).toFloat() / duration).coerceIn(0f, 1f)
                offset = launchOffset * remaining * remaining * (1.65f - .65f * remaining)
            }
        }
    }
    val dimensions = with(LocalDensity.current) { Modifier.size((cell * 7.65f).toDp(), line.toDp()) }
    Canvas(dimensions.graphicsLayer { scaleX = zoom; scaleY = zoom }.semantics { contentDescription = text }) {
        paint.color = color.toArgb()
        val canvas = drawContext.canvas.nativeCanvas
        val baseline = (line - paint.ascent() - paint.descent()) / 2
        val dy = if (dragging) offset else 0f
        canvas.save()
        canvas.clipRect(0f, 0f, size.width, line)
        val digits = if (dragging) displayed else current
        for (i in digits.indices) {
            val x = cell * (i + if (i == 6) .86f else .5f)
            val changed = dy != 0f && digits[i] != previous[i]
            if (changed) canvas.drawText(previous, i, i + 1, x, baseline + (dy - kotlin.math.sign(dy)) * line, paint)
            canvas.drawText(digits, i, i + 1, x, baseline + if (changed) dy * line else 0f, paint)
        }
        canvas.restore()
    }
}
