package com.huangder.lumibooks.ui.components

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.util.lerp
import com.huangder.lumibooks.ui.theme.AppPresentation
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.effect
import com.kyant.backdrop.effects.vibrancy

internal fun Modifier.softNavigationShadow(
    shape: () -> Shape,
    isDark: Boolean,
    elevation: Dp = 16.dp,
    clip: Boolean = false
): Modifier = graphicsLayer {
    this.shape = shape()
    this.clip = clip
    shadowElevation = elevation.toPx()
    ambientShadowColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.12f)
    spotShadowColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.16f)
}

internal fun navigationGlassScrimAlpha(transparency: Float, isDark: Boolean): Float {
    val amount = transparency.coerceIn(0f, 1f)
    return lerp(0.96f, if (isDark) 0.14f else 0.10f, amount * amount)
}

/** The backdrop stays the same size while the outline grows upward. */
@Composable
internal fun NavigationLiquidMenuSurface(
    shape: () -> Shape,
    menuSize: DpSize,
    backdrop: Backdrop?,
    baseColor: Color,
    isDark: Boolean,
    transparency: Float,
    modifier: Modifier = Modifier
) {
    val reduceTransparency = LocalReduceTransparency.current
    val contrastEnabled = LocalLiquidGlassContrastEnabled.current
    val adjusted = liquidGlassContrastTransparency(contrastEnabled, transparency)
    val scrim = baseColor.copy(alpha = navigationGlassScrimAlpha(adjusted, isDark))
    val contrastScrim = liquidGlassContrastScrim(contrastEnabled, baseColor)
    val rimShape = remember(shape) { DrawTimeShape(shape) }
    val glass = if (backdrop != null && !reduceTransparency) {
        Modifier.drawPlainBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                val frost = (18.dp * (1f - adjusted)).toPx()
                if (frost > 0.1f) blur(frost)
            },
            onDrawSurface = {
                drawRect(scrim)
                if (contrastScrim.alpha > 0f) drawRect(contrastScrim)
            }
        )
    } else {
        Modifier.background(baseColor)
    }

    Box(modifier.softNavigationShadow(shape, isDark, clip = true)) {
        Box(
            Modifier.matchParentSize()
                .wrapContentSize(Alignment.BottomCenter, unbounded = true)
                .requiredSize(menuSize.width, menuSize.height)
                .then(glass)
        )
        Box(
            Modifier.matchParentSize()
                .then(if (LocalLiquidGlassControlEdgeEnabled.current) {
                    Modifier.liquidGlassControlEdge(
                        rimShape, baseColor, isDark, LocalLiquidGlassControlEdgeForceCanvas.current,
                        soft = !reduceTransparency && !contrastEnabled
                    )
                } else Modifier.border(0.5.dp, MenuHairlineBrush, rimShape))
        )
    }
}

/** Scoped to the menu so arbitrary paths never reach Backdrop's rounded-rectangle lens. */
@Composable
internal fun LiquidMenuSurface(
    frame: () -> LiquidMenuFrame,
    shape: () -> Shape,
    backdrop: Backdrop?,
    baseColor: Color,
    isDark: Boolean,
    transparency: Float,
    blurBoost: () -> Dp = { 0.dp },
    modifier: Modifier = Modifier
) {
    val optics = rememberMenuOptics()
    val reduceTransparency = LocalReduceTransparency.current
    val refractionState = remember { GlassRefractionState() }
    // Both rims resolve the animated outline while drawing, so the morph never recomposes here.
    val drawnShape = remember(shape) { DrawTimeShape(shape) }
    val edge = if (LocalLiquidGlassControlEdgeEnabled.current) {
        Modifier.liquidGlassControlEdge(
            drawnShape, baseColor, isDark, LocalLiquidGlassControlEdgeForceCanvas.current,
            soft = !reduceTransparency && !LocalLiquidGlassContrastEnabled.current
        )
    } else {
        // Without the optical rim, a plain hairline still traces the animated outline.
        Modifier.border(0.5.dp, MenuHairlineBrush, drawnShape)
    }
    // Like sheet containers, derive frosting from the user's transparency with
    // a readability offset. Menus use 15 percentage points (70% becomes 55%).
    val menuTransparency = liquidGlassContrastTransparency(
        LocalLiquidGlassContrastEnabled.current,
        (transparency - 0.15f).coerceIn(0f, 0.85f)
    )
    // A light veil above the sampled backdrop softens background lettering while
    // preserving the glass tint. Foreground menu text is drawn after this layer.
    val scrim = baseColor.copy(alpha = if (isDark) 0.36f else 0.28f)
    val contrastScrim = liquidGlassContrastScrim(LocalLiquidGlassContrastEnabled.current, baseColor)
    val surface = if (backdrop != null) {
        Modifier.drawPlainBackdrop(
            backdrop = backdrop,
            shape = shape,
            effects = {
                val extraBlur = menuSurfaceBlurBoostPx(reduceTransparency, blurBoost().toPx())
                vibrancy()
                val baseEffect = renderEffect
                val basePadding = padding
                refractionState.render(
                    supported = Build.VERSION.SDK_INT >= 33 && optics != null,
                    normalBlurPx = liquidGlassBlurRadius(menuTransparency).dp.toPx() + extraBlur,
                    fallbackBlurPx = AppPresentation.OverlayFallbackBlur.toPx() + extraBlur,
                    resetEffects = { renderEffect = baseEffect; padding = basePadding },
                    blur = { radius -> blur(radius) },
                    refract = { effect(optics!!.effect(frame(), padding, density, content = false, samplingScale = samplingScale)) },
                    onFailure = { Log.w("LiquidMenuOptics", "Refraction unavailable; using blur fallback", it) }
                )
            },
            onDrawSurface = {
                drawRect(scrim)
                if (contrastScrim.alpha > 0f) drawRect(contrastScrim)
            }
        )
    } else {
        Modifier.background(baseColor.copy(alpha = 0.92f)).background(contrastScrim)
    }
    Box(
        modifier
            .softNavigationShadow(shape, isDark, clip = true)
            .then(surface)
            .then(edge)
    )
}

internal fun menuSurfaceBlurBoostPx(reduceTransparency: Boolean, requestedPx: Float): Float =
    if (reduceTransparency) 0f else requestedPx.coerceAtLeast(0f)

private val MenuHairlineBrush = Brush.linearGradient(
    listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.10f))
)

/**
 * Defers to [resolve] whenever an outline is requested. Modifiers that build their outline in a
 * draw cache (border, the control rim) then follow an animated shape by redrawing alone.
 * Not for modifiers that cache outlines by shape identity, such as background(shape).
 */
internal class DrawTimeShape(private val resolve: () -> Shape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        resolve().createOutline(size, layoutDirection, density)
}

@Composable
internal fun rememberMenuOptics(): LiquidMenuOptics? {
    val reduceTransparency = LocalReduceTransparency.current
    return remember(reduceTransparency) {
        if (!reduceTransparency && Build.VERSION.SDK_INT >= 33) {
            runCatching { LiquidMenuOptics() }
                .onFailure { Log.w("LiquidMenuOptics", "Menu refraction unavailable; keeping shape and blur", it) }
                .getOrNull()
        } else null
    }
}

@RequiresApi(33)
internal class LiquidMenuOptics {
    private val shader = RuntimeShader(MenuLensShader)

    fun effect(
        frame: LiquidMenuFrame,
        padding: Float,
        density: Float,
        content: Boolean,
        samplingScale: Float = 1f
    ): RenderEffect {
        shader.setFloatUniform("size", frame.bounds.width * samplingScale, frame.bounds.height * samplingScale)
        shader.setFloatUniform("padding", padding * samplingScale)
        shader.setFloatUniform("radius", frame.radius * samplingScale)
        shader.setFloatUniform("neck", frame.neck)
        shader.setFloatUniform("side", frame.nearX, frame.nearY)
        shader.setFloatUniform("band", (if (content) 28f else 16f + 4f * frame.distortion) * density * samplingScale)
        shader.setFloatUniform("amount", (if (content) 17f * frame.distortion else 24f + 9f * frame.distortion) * density * samplingScale)
        shader.setFloatUniform("warpContent", if (content) frame.distortion else 0f)
        shader.setFloatUniform("surfaceLens", if (content) 0f else 1f)
        return RenderEffect.createRuntimeShaderEffect(shader, "content")
    }

    fun contentEffect(frame: LiquidMenuFrame, density: Float): androidx.compose.ui.graphics.RenderEffect? =
        if (frame.distortion < 0.001f) null else effect(frame, 0f, density, true).asComposeRenderEffect()
}

// Inverse of LiquidMenuFrame.warp. Refraction uses a same-radius circular SDF proxy,
// as Backdrop does for continuous Shapes. The surface mask and rim use the actual
// continuous outline; the existing optical warp and timing remain unchanged.
private const val MenuLensShader = """
uniform shader content;
uniform float2 size;
uniform float padding;
uniform float radius;
uniform float neck;
uniform float2 side;
uniform float band;
uniform float amount;
uniform float warpContent;
uniform float surfaceLens;

float2 unwarp(float2 p) {
    float v = clamp(p.y / size.y, 0.0, 1.0);
    float near = side.y < 0.0 ? 1.0 - v : v;
    float pinch = neck * near * near * near;
    float center = size.x * 0.5;
    return float2(center + (p.x - center - side.x * center * pinch) / (1.0 - pinch), p.y);
}
float distanceToEdge(float2 p) {
    float2 q = abs(unwarp(p) - size * 0.5) - (size * 0.5 - radius);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
}
half4 main(float2 coord) {
    float2 p = coord - padding;
    float d = distanceToEdge(p);
    float2 gradient = float2(
        distanceToEdge(p + float2(0.75, 0.0)) - distanceToEdge(p - float2(0.75, 0.0)),
        distanceToEdge(p + float2(0.0, 0.75)) - distanceToEdge(p - float2(0.0, 0.75))
    );
    float gradientLength = max(length(gradient), 0.001);
    float2 normal = gradient / gradientLength;
    // Correct the distance for the narrowing neck so the lens keeps a stable
    // thickness as the outline stretches. At rest this is the rounded-rect SDF.
    float depth = max(-d * 1.5 / gradientLength, 0.0);
    float edge = 1.0 - smoothstep(0.0, band, depth);
    // A circular cross-section produces the pronounced compression at the rim
    // used by the other liquid-glass controls. It remains present when settled.
    float rim = clamp(1.0 - depth / band, 0.0, 1.0);
    float lens = 1.0 - sqrt(max(1.0 - rim * rim, 0.0));
    float displacement = mix(edge * edge, lens, surfaceLens);
    float2 samplePoint = mix(p, unwarp(p), warpContent * 0.65) - normal * amount * displacement;
    return content.eval(samplePoint + padding);
}
"""
