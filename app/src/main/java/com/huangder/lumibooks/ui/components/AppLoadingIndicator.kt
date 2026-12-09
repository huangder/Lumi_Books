package com.huangder.lumibooks.ui.components

import android.animation.ValueAnimator
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.MutableCubic
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.TransformResult
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.pill
import androidx.graphics.shapes.star
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalAppThemeVariant
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalMotionPreference
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import kotlinx.coroutines.delay

@Composable
internal fun DeferredLoadingIndicator(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(250)
        visible = true
    }
    if (visible) {
        Box(modifier, contentAlignment = Alignment.Center) {
            AppLoadingIndicator(animate = false)
        }
    }
}

@Composable
internal fun AppLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    background: Color = AppColors.PageBg,
    animate: Boolean = true
) {
    val theme = LocalAppTheme.current
    val variant = LocalAppThemeVariant.current
    val eInk = LocalEInkMode.current
    val glass = variant == "liquid_glass" && theme == "liquid_glass"
    val surface = background.compositeOver(AppColors.WindowBg)
    val color = when {
        eInk -> Color.Black
        glass -> glassLoadingColor(surface)
        theme == "material3" -> MaterialTheme.colorScheme.primary
        else -> AppColors.Accent
    }
    val indicator = modifier.size(size)
    if (!animate || eInk || !LocalMotionEnabled.current || !rememberSystemLoadingMotionEnabled()) {
        Canvas(indicator.progressSemantics()) {
            val diameter = this.size.minDimension * 0.5f
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset((this.size.width - diameter) / 2f, (this.size.height - diameter) / 2f),
                size = Size(diameter, diameter),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )
        }
        return
    }

    when {
        glass -> {
            val shadow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                !LocalReduceTransparency.current
            ) {
                Modifier.loadingSilhouetteShadow(lightGlyph = color == Color.White)
            } else Modifier
            MorphingLoadingGlyph(indicator.then(shadow), color, ExpressiveLoadingMorphs)
        }
        theme == "material3" -> MorphingLoadingGlyph(indicator, color, ExpressiveLoadingMorphs)
        variant == "lumi_chan" -> CircularProgressIndicator(indicator, color = color, strokeWidth = 2.dp)
        else -> MorphingLoadingGlyph(indicator, color, FlatLoadingMorphs)
    }
}

private fun fourLobedLoadingShape(): RoundedPolygon =
    RoundedPolygon.star(4, innerRadius = 0.74f, rounding = CornerRounding(0.28f, 0.64f))

private val FlatLoadingMorphs by lazy {
    loadingMorphs(
        RoundedPolygon.circle(),
        fourLobedLoadingShape(),
        RoundedPolygon.pill(width = 2f, height = 1.2f)
    )
}

private val ExpressiveLoadingMorphs by lazy {
    loadingMorphs(
        RoundedPolygon.star(10, innerRadius = 0.83f, rounding = CornerRounding(0.19f, 0.75f)),
        RoundedPolygon.star(9, innerRadius = 0.86f, rounding = CornerRounding(0.29f, 0.65f)),
        RoundedPolygon(5, rounding = CornerRounding(0.25f, 0.6f)),
        RoundedPolygon.pill(width = 2f, height = 1.15f),
        RoundedPolygon.star(12, innerRadius = 0.76f, rounding = CornerRounding(0.13f, 0.45f)),
        fourLobedLoadingShape(),
        RoundedPolygon.circle().transformed { x, y -> TransformResult(x, y * 0.73f) }
    )
}

private fun loadingMorphs(vararg polygons: RoundedPolygon): List<Morph> {
    val shapes = polygons.map { it.normalized() }
    return shapes.mapIndexed { index, polygon -> Morph(polygon, shapes[(index + 1) % shapes.size]) }
}

@Composable
private fun MorphingLoadingGlyph(modifier: Modifier, color: Color, morphs: List<Morph>) {
    val path = remember { Path() }
    val cubic = remember { MutableCubic() }
    val transition = rememberInfiniteTransition(label = "loadingGlyph")
    val stepMillis = (650 * LocalMotionPreference.current.visualDurationScale).toInt()
    val phase = transition.animateFloat(
        initialValue = 0f,
        targetValue = morphs.size.toFloat(),
        animationSpec = infiniteRepeatable(tween(stepMillis * morphs.size, easing = LinearEasing)),
        label = "loadingGlyphPhase"
    )
    Canvas(modifier.progressSemantics()) {
        val step = phase.value
        val index = step.toInt()
        val fraction = FastOutSlowInEasing.transform(step - index)
        path.rewind()
        var first = true
        morphs[index % morphs.size].forEachCubic(fraction, cubic) { segment ->
            if (first) {
                path.moveTo(segment.anchor0X, segment.anchor0Y)
                first = false
            }
            path.cubicTo(
                segment.control0X, segment.control0Y,
                segment.control1X, segment.control1Y,
                segment.anchor1X, segment.anchor1Y
            )
        }
        path.close()
        val side = size.minDimension * 0.57f
        val rotation = 360f * (index + fraction + step) / morphs.size
        rotate(rotation) {
            translate((size.width - side) / 2f, (size.height - side) / 2f) {
                scale(side, side, pivot = Offset.Zero) { drawPath(path, color) }
            }
        }
    }
}

internal fun glassLoadingColor(background: Color): Color {
    val ink = Color(0xFF202124)
    val backgroundLuminance = background.luminance() + 0.05f
    val whiteContrast = 1.05f / backgroundLuminance
    val inkContrast = backgroundLuminance / (ink.luminance() + 0.05f)
    return if (whiteContrast >= inkContrast) Color.White else ink
}

@Composable
private fun rememberSystemLoadingMotionEnabled(): Boolean {
    var enabled by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    LaunchedEffect(Unit) {
        val scale = coroutineContext[MotionDurationScale] ?: return@LaunchedEffect
        snapshotFlow { scale.scaleFactor > 0f }.collect { enabled = it }
    }
    return enabled
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Modifier.loadingSilhouetteShadow(lightGlyph: Boolean): Modifier {
    val density = LocalDensity.current
    val radius = with(density) { 3.dp.toPx() }
    val offset = with(density) { 1.dp.toPx() }
    val tint = (if (lightGlyph) Color.White else Color.Black).copy(alpha = 0.10f)
    val effect = remember(radius, offset, tint) {
        val silhouette = RenderEffect.createColorFilterEffect(
            BlendModeColorFilter(tint.toArgb(), BlendMode.SRC_IN)
        )
        val feathered = RenderEffect.createBlurEffect(radius, radius, silhouette, Shader.TileMode.DECAL)
        val shadow = RenderEffect.createOffsetEffect(0f, offset, feathered)
        val glyph = RenderEffect.createOffsetEffect(0f, 0f)
        RenderEffect.createBlendModeEffect(shadow, glyph, BlendMode.SRC_OVER).asComposeRenderEffect()
    }
    return graphicsLayer { renderEffect = effect }
}
