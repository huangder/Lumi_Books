package com.huangder.lumibooks.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import kotlin.math.min

/** Rise a fixed distance, independent of the height of the sheet or its full-screen host. */
@Composable
internal fun Modifier.quickSheetEntrance(centered: Boolean = false): Modifier {
    if (!LocalMotionEnabled.current) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(190, easing = LinearOutSlowInEasing))
    }
    return graphicsLayer {
        val fraction = progress.value
        // Material places the sheet below its modifier's bounds. An offscreen alpha layer
        // would clip the translated content until the fade completes.
        compositingStrategy = CompositingStrategy.ModulateAlpha
        translationY = (if (centered) 16.dp else 48.dp).toPx() * (1f - fraction)
        alpha = (fraction * 1.5f).coerceAtMost(1f)
    }
}

suspend fun Animatable<Float, AnimationVector1D>.animateBottomSheetIn() {
    animateTo(
        targetValue = 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 500f,
            visibilityThreshold = 0.001f
        )
    )
}

suspend fun Animatable<Float, AnimationVector1D>.animateBottomSheetOut() {
    animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
    )
}

/** Applies the same predictive-back scale distances used by Material 3 ModalBottomSheet. */
@Composable
fun Modifier.materialBottomSheetMotion(
    entryOffset: Float,
    predictiveBackProgress: Float,
    alpha: Float = 1f,
    /** Tablet card sheets (see adaptiveSheetFrame); panels that stay docked pass false. */
    centeredCard: Boolean = usesCardSheets()
): Modifier = materialBottomSheetMotion(
    { entryOffset }, predictiveBackProgress, alpha, centeredCard
)

/** Reads animated offsets within the layer so a frame does not recompose the sheet. */
@Composable
fun Modifier.materialBottomSheetMotion(
    entryOffset: () -> Float,
    predictiveBackProgress: Float,
    alpha: Float = 1f,
    centeredCard: Boolean = usesCardSheets()
): Modifier {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val motionEnabled = LocalMotionEnabled.current
    return graphicsLayer {
        val offset = entryOffset()
        val progress = predictiveBackProgress.coerceIn(0f, 1f)
        if (centeredCard && motionEnabled) {
            // Centered cards rise a short distance and fade like hosted dialogs instead of
            // travelling their full height from the screen edge.
            val entry = offset.coerceIn(0f, 1f)
            translationY = entry * size.height * 0.10f + min(24.dp.toPx(), size.height) * progress
            this.alpha = alpha.coerceIn(0f, 1f) * (1f - entry)
            val entryScale = 1f - entry * 0.10f
            scaleX = if (size.width > 0f) {
                entryScale * (1f - min(48.dp.toPx(), size.width) * progress / size.width)
            } else {
                entryScale
            }
            scaleY = if (size.height > 0f) {
                entryScale * (1f - min(24.dp.toPx(), size.height) * progress / size.height)
            } else {
                entryScale
            }
            transformOrigin = TransformOrigin.Center
            return@graphicsLayer
        }
        if (!motionEnabled) {
            translationY = 0f
            this.alpha = alpha.coerceIn(0f, 1f) *
                (1f - offset.coerceIn(0f, 1f))
            scaleX = 1f
            scaleY = 1f
            transformOrigin = TransformOrigin(0.5f, 1f)
            return@graphicsLayer
        }
        if (!isLiquidGlass) {
            val entry = offset.coerceIn(0f, 1f)
            val curvedEntry = 1f - FastOutSlowInEasing.transform(1f - entry)
            translationY = curvedEntry * size.height + min(24.dp.toPx(), size.height) * progress
            this.alpha = alpha.coerceIn(0f, 1f)
            scaleX = 1f
            scaleY = 1f
            transformOrigin = TransformOrigin(0.5f, 1f)
            return@graphicsLayer
        }

        val entry = offset.coerceIn(-0.06f, 1.08f)
        val hiddenProgress = offset.coerceIn(0f, 1f)
        translationY = entry * size.height
        this.alpha = alpha.coerceIn(0f, 1f) * (1f - hiddenProgress)

        // Entry overshoot is shared by translation and scale for floating glass sheets.
        val entryScaleX = 1f - entry * 0.14f
        val entryScaleY = 1f - entry * 0.14f
        scaleX = if (size.width > 0f) {
            entryScaleX * (1f - min(48.dp.toPx(), size.width) * progress / size.width)
        } else {
            entryScaleX
        }
        scaleY = if (size.height > 0f) {
            entryScaleY * (1f - min(24.dp.toPx(), size.height) * progress / size.height)
        } else {
            entryScaleY
        }
        transformOrigin = TransformOrigin(0.5f, 1f)
    }
}
