package com.huangder.lumibooks.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.LumiSymbols
import kotlin.math.abs

// Both the visible strip and the refracted copy read these values in the draw pass.
internal class TabIconMotion(
    val interaction: MutableInteractionSource,
    private val press: State<Float>,
    private val indicator: LiquidGlassTabMotionState,
    private val index: Int
) {
    var elapsed by mutableFloatStateOf(0f)
    val compression: Float
        get() {
            val drag = indicator.pressProgress.coerceIn(0f, 1f)
            if (drag == 0f) return press.value
            val proximity = 1f - smoothstep(0f, 1f, abs(indicator.value - index))
            return maxOf(press.value, drag * proximity * .65f)
        }
}

@Composable
internal fun rememberTabIconMotions(
    selected: Int,
    indicator: LiquidGlassTabMotionState
): List<TabIconMotion> {
    val motions = tabs.indices.map { index ->
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val press = animateFloatAsState(
            if (pressed) 1f else 0f, VisualMotion.tween(if (pressed) 78 else 110), label = "tab press"
        )
        remember(indicator) { TabIconMotion(interaction, press, indicator, index) }
    }
    // Initial composition, label changes and resizing the bar aren't selections.
    val previous = remember(indicator) { mutableIntStateOf(selected) }
    LaunchedEffect(indicator, selected) {
        if (previous.intValue == selected) return@LaunchedEffect
        previous.intValue = selected
        val motion = motions.getOrNull(selected) ?: return@LaunchedEffect
        val duration = when (tabs[selected].icons) {
            AppIcons.HomeTab -> 350
            AppIcons.BookshelfTab -> 450
            else -> 420
        }
        try {
            animate(0f, duration.toFloat(), animationSpec = VisualMotion.tween(duration, easing = LinearEasing)) { ms, _ ->
                motion.elapsed = ms
            }
        } finally {
            // A rapid second selection cancels the first and restores its original vector.
            motion.elapsed = 0f
        }
    }
    return motions
}

internal fun Modifier.animateTabIcon(tab: TabItem, motion: TabIconMotion, tint: Color) = drawWithContent {
    val ms = motion.elapsed
    val press = motion.compression * (1f - smoothstep(0f, 120f, ms))
    if (ms == 0f && press == 0f) {
        drawContent()
        return@drawWithContent
    }
    scale(1f + .035f * press, 1f - .08f * press, Offset(center.x, size.height * .9f)) {
        when {
            ms == 0f -> this@drawWithContent.drawContent()
            tab.icons === AppIcons.HomeTab -> this@drawWithContent.drawHome(ms)
            tab.icons === AppIcons.BookshelfTab -> scale(size.width / 24f, Offset.Zero) { drawBooks(ms, tint) }
            tab.icons === AppIcons.StatisticsTab -> scale(size.width / 24f, Offset.Zero) { drawBars(ms, tint) }
            else -> this@drawWithContent.drawContent()
        }
    }
}

private fun pulse(ms: Float, start: Float, peak: Float, end: Float): Float =
    smoothstep(start, peak, ms) - smoothstep(peak, end, ms)

private fun ContentDrawScope.drawHome(ms: Float) {
    // Stretch from the foundation first so the roof leads the lift.
    val stretch = -.075f * pulse(ms, 0f, 65f, 120f) + .073f * pulse(ms, 65f, 122f, 183f) -
        .054f * pulse(ms, 185f, 237f, 290f) + .019f * pulse(ms, 242f, 292f, 350f)
    val rise = pulse(ms, 97f, 169f, 236f)
    translate(top = -size.height * .078f * rise) {
        scale(1f - stretch * .55f, 1f + stretch, Offset(center.x, size.height * 22f / 24f)) {
            this@drawHome.drawContent()
        }
    }
}

private val books by lazy {
    LumiSymbols.libraryBooks.map { data ->
        PathParser().parsePathString(data).toPath().apply { fillType = PathFillType.EvenOdd }
    }
}

private fun DrawScope.drawBooks(ms: Float, tint: Color) {
    books.forEachIndexed { index, book ->
        val time = ms - index * 35f
        val lift = pulse(time, 12f, 125f, 242f)
        val settle = pulse(time, 210f, 254f, 345f)
        val height = when (index) {
            0 -> 3.6f
            1 -> 4.8f
            2 -> 2.5f
            else -> 3.2f
        }
        translate(top = -height * lift + .65f * settle) {
            if (index == books.lastIndex) {
                rotate(6.8f * lift - 1.8f * settle, Offset(21.6f, 21.7f)) { drawPath(book, tint) }
            } else drawPath(book, tint)
        }
    }
}

private fun DrawScope.drawBars(ms: Float, tint: Color) {
    repeat(3) { index ->
        val time = ms - 38f * index
        val height = when (index) {
            0 -> 10f
            1 -> 19f
            else -> 12.5f
        }
        val shrink = pulse(time, 0f, 78f, 207f)
        val overshoot = pulse(time, 128f, 200f, 284f) - .26f * pulse(time, 245f, 279f, 344f)
        val h = height * (1f - .64f * shrink + .1f * overshoot)
        drawRoundRect(tint, Offset(2f + 7.25f * index, 21.5f - h), Size(5.5f, h), CornerRadius(1.5f))
    }
}
