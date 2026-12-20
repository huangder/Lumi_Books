package com.huangder.lumibooks.ui.space

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

internal const val SWEEP_MS = 640f
internal const val TRANSITION_MS = 1180
internal val LocalSpaceWave = compositionLocalOf<SpaceWave?> { null }

internal fun waveRadius(o: Offset, w: Float, h: Float, t: Float): Float =
    hypot(max(o.x, w - o.x), max(o.y, h - o.y)) * 1.24f * t

internal fun smoothInterval(x: Float, from: Float, to: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// Local time is measured from the crest crossing the centre of each object.
// Keep the follow-through independent of the narrow refraction band.
internal fun waveImpulse(age: Float): Float = when {
    age < -95f -> 0f
    age < 0f -> .72f * smoothInterval(age, -95f, 0f)
    age < 145f -> .72f - 1.72f * smoothInterval(age, 0f, 145f)
    age < 365f -> -1f + 1.18f * smoothInterval(age, 145f, 365f)
    else -> .18f * (1f - smoothInterval(age, 365f, 590f))
}

internal fun waveArrival(center: Offset, origin: Offset, width: Float, height: Float): Float {
    val delta = center - origin
    val skew = .32f * delta.x / width * min(width, height) * .28f
    return (delta.getDistance() + skew).coerceAtLeast(0f) /
        waveRadius(origin, width, height, 1f).coerceAtLeast(1f) * SWEEP_MS
}

internal class SpaceWave {
    val clock = Animatable(0f)
    var incomingLayer by mutableStateOf<Modifier>(Modifier)
    var origin by mutableStateOf(Offset.Zero)
    var bounds by mutableStateOf(Offset.Zero)
    var root by mutableStateOf(Offset.Zero)
}

@Composable
internal fun Modifier.spaceWaveItem(weight: Float = 1f, anchorY: Float = .5f): Modifier {
    val wave = LocalSpaceWave.current ?: return this
    var anchor by remember(wave) { mutableStateOf(Offset.Unspecified) }
    return onGloballyPositioned { coordinates ->
        // Freeze the rest point while the parent panel and children are moving.
        if (wave.clock.value == 0f || anchor == Offset.Unspecified) {
            anchor = coordinates.positionInRoot() + Offset(coordinates.size.width * .5f, coordinates.size.height * anchorY)
        }
    }.graphicsLayer {
        val ms = wave.clock.value
        val bounds = wave.bounds
        if (ms <= 0f || anchor == Offset.Unspecified || bounds.x <= 0f || bounds.y <= 0f) return@graphicsLayer
        val center = anchor - wave.root
        val side = ((center.x - wave.origin.x) / bounds.x * 2f).coerceIn(-1f, 1f)
        val age = ms - waveArrival(center, wave.origin, bounds.x, bounds.y)
        val impulse = waveImpulse(age) * weight
        val rise = min(34.dp.toPx(), bounds.y * .041f)
        transformOrigin = TransformOrigin(.5f, anchorY)
        translationY = rise * impulse
        translationX = -side * rise * .38f * impulse
        scaleX = 1f - .047f * impulse
        scaleY = 1f - .079f * impulse
        rotationZ = side * impulse * 3.8f
        rotationX = impulse * 7f
        cameraDistance = 24f * density
    }
}
