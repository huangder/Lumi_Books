package com.huangder.lumibooks.ui.components

import android.os.Build
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.huangder.lumibooks.ui.theme.AppPresentation
import com.huangder.lumibooks.ui.theme.AppSurfaceRole
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kyant.shapes.RoundedRectangularShape
import com.huangder.lumibooks.ui.theme.ContinuousCornerBasedShape
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalLumiBackgroundBackdrop
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassHdrHighlightEnabled
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassTransparency
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.cardOutline
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

internal fun resolveGlassBackdrop(explicit: Backdrop?, local: Backdrop?, artwork: Backdrop?): Backdrop? =
    explicit ?: local ?: artwork
/** Visible glass depth. The first surface is level 1; level 4 degrades to a
 * normal surface so a dialog can never become an unreadable stack of glass. */
val LocalLiquidGlassLayer = staticCompositionLocalOf { 0 }

private fun tonalGlassHighlight(baseColor: Color): Color {
    val opaqueBase = baseColor.copy(alpha = 1f)
    val lightenFraction = when {
        opaqueBase.luminance() >= 0.92f -> 0f
        opaqueBase.luminance() <= 0.08f -> 0.28f
        else -> 0.40f
    }
    return lerp(opaqueBase, Color.White, lightenFraction)
}

internal val LiquidGlassOutlineWidth = 0.5.dp
private const val LiquidGlassOutlineAlpha = 0.62f

internal fun liquidGlassHighlight(): Highlight =
    Highlight.Default.copy(alpha = LiquidGlassOutlineAlpha)

internal fun liquidGlassFallbackOutlineBrush(): Brush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.30f),
        Color.White.copy(alpha = 0.08f)
    )
)

/**
 * Creates a highlight in scRGB so only the pressed spot can use luminance above
 * the SDR white point. Keeping every gradient stop in the same color space is
 * important: mixed sRGB/scRGB stops can produce banding on some HDR pipelines.
 */
private fun hdrHighlightColor(
    source: Color,
    luminanceScale: Float,
    alpha: Float
): Color {
    val extended = source.convert(ColorSpaces.ExtendedSrgb)
    return Color(
        red = (extended.red * luminanceScale).coerceIn(-0.5f, 7.5f),
        green = (extended.green * luminanceScale).coerceIn(-0.5f, 7.5f),
        blue = (extended.blue * luminanceScale).coerceIn(-0.5f, 7.5f),
        alpha = alpha.coerceIn(0f, 1f),
        colorSpace = ColorSpaces.ExtendedSrgb
    )
}

@Composable
fun ProvideLiquidGlassBackdrop(
    backdrop: Backdrop?,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(
        LocalLiquidGlassBackdrop provides (backdrop ?: LocalLumiBackgroundBackdrop.current),
        content = content
    )
}

internal fun Modifier.liquidGlassBackdrop(
    backdrop: Backdrop,
    shape: Shape,
    lensShape: Shape = shape,
    isDark: Boolean,
    transparency: Float,
    contentScrimColor: Color = Color.Transparent,
    contrastScrimColor: Color = Color.Transparent,
    tintColor: Color? = null,
    pressProgress: Float = 0f,
    scaleOnPress: Boolean = true,
    buttonInteractionState: LiquidGlassButtonInteractionState? = null,
    buttonInteraction: Boolean = false,
    applyButtonTransform: Boolean = true,
    motionEnabled: Boolean = true,
    reduceTransparency: Boolean = false,
    /** Extra blur on top of the transparency-derived amount, for animated glass. */
    blurBoostPx: Float = 0f,
    fallbackBlurRadius: Dp = AppPresentation.ControlFallbackBlur,
    refractionState: GlassRefractionState,
    shadowRadius: Dp = 24.dp,
    shadowAlpha: Float = 0.16f,
    pressedShadowAlpha: Float = 0.08f,
    controlEdge: Boolean = false,
    controlEdgeColor: Color = tintColor ?: contentScrimColor,
    controlEdgeForceCanvas: Boolean = false,
    floatingGlass: FloatingGlass? = null,
    nestedControl: Boolean = false,
    blurBoostPxProvider: (() -> Float)? = null
): Modifier {
    val lensSupported = Build.VERSION.SDK_INT >= 33 && !reduceTransparency && supportsLiquidGlassLens(lensShape)
    val nativeOutlineSupported = supportsLiquidGlassHighlight(shape)
    val surfaceColor = if (isDark) {
        Color(0xFF101012).copy(alpha = 0.34f - transparency * 0.24f)
    } else {
        Color.White.copy(alpha = 0.32f - transparency * 0.28f)
    }
    val wash = floatingGlass?.wash(transparency, isDark)
    val glassModifier = drawBackdrop(
        backdrop = backdrop,
        // The lens library only accepts rounded rectangular/corner-based shapes. A G2
        // superellipse is clipped and outlined with its real path outside this effect;
        // the same-radius rounded rectangle is only the SDF proxy used by the lens.
        // CornerBasedShape supplies its radii to the lens SDF while createOutline keeps
        // the real continuous mask. Do not clip this layer: buttons expand on press.
        shape = { lensShape },
        effects = {
            val effectiveBlurBoostPx = if (reduceTransparency) 0f
                else (blurBoostPxProvider?.invoke() ?: blurBoostPx).coerceAtLeast(0f)
            vibrancy()
            val baseEffect = renderEffect
            val basePadding = padding
            refractionState.render(
                supported = lensSupported,
                normalBlurPx = (floatingGlass?.blurRadius(transparency)
                    ?: liquidGlassBlurRadius(transparency).dp).toPx() + effectiveBlurBoostPx,
                fallbackBlurPx = fallbackBlurRadius.toPx() + effectiveBlurBoostPx,
                resetEffects = { renderEffect = baseEffect; padding = basePadding },
                blur = { radius -> blur(radius) },
                refract = {
                    if (floatingGlass != null) {
                        lens(floatingGlass.lensHeight.toPx(), floatingGlass.lensAmount.toPx())
                    } else if (buttonInteraction) {
                        lens(12.dp.toPx(), 24.dp.toPx())
                    } else {
                        lens(
                            (12.dp + 4.dp * pressProgress).toPx(),
                            (24.dp + 4.dp * pressProgress).toPx(),
                            chromaticAberration = pressProgress > 0.05f
                        )
                    }
                },
                onFailure = { android.util.Log.w("LiquidGlass", "Refraction unavailable; using blur fallback", it) }
            )
        },
        layerBlock = {
            if (buttonInteraction && applyButtonTransform) {
                val interactionProgress = buttonInteractionState?.scaleProgress ?: pressProgress
                val transform = liquidGlassButtonLayerTransform(
                    width = size.width,
                    height = size.height,
                    pressProgress = interactionProgress,
                    dragOffset = buttonInteractionState?.offset ?: Offset.Zero,
                    expansionPx = 4.dp.toPx(),
                    motionEnabled = motionEnabled,
                    wobble = buttonInteractionState?.wobble ?: 0f,
                    wobbleVertical = buttonInteractionState?.wobbleIsVertical ?: false
                )
                translationX = transform.translationX
                translationY = transform.translationY
                scaleX = transform.scaleX
                scaleY = transform.scaleY
            } else {
                val scale = if (scaleOnPress) 1f + 0.075f * pressProgress else 1f
                scaleX = scale
                scaleY = scale
            }
        },
        highlight = if (nativeOutlineSupported && !controlEdge) {
            { liquidGlassHighlight() }
        } else {
            null
        },
        // The outer surface already casts the shadow for embedded controls.
        shadow = if (floatingGlass != null && nestedControl) null else {
            {
                floatingGlass?.shadow ?: Shadow(
                    radius = shadowRadius + 4.dp * pressProgress,
                    alpha = if (buttonInteraction) 0f else shadowAlpha + pressProgress * pressedShadowAlpha
                )
            }
        },
        innerShadow = if (floatingGlass != null) null else {
            {
                InnerShadow(
                    radius = 4.dp + 2.dp * pressProgress,
                    alpha = if (buttonInteraction) 0f else 0.04f + pressProgress * 0.08f
                )
            }
        },
        onDrawSurface = {
            if (wash != null) drawRect(wash) else drawRect(surfaceColor)
            if (tintColor != null) {
                drawRect(tintColor, blendMode = BlendMode.Hue)
                drawRect(tintColor.copy(alpha = 0.75f))
            } else if (wash == null && contentScrimColor.alpha > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        colors = listOf(
                            contentScrimColor.copy(
                                alpha = (contentScrimColor.alpha * 1.28f).coerceAtMost(1f)
                            ),
                            contentScrimColor.copy(alpha = contentScrimColor.alpha * 0.72f)
                        )
                    )
                )
            }
            if (contrastScrimColor.alpha > 0f) drawRect(contrastScrimColor)
        }
    )
    // Kyant's highlight shader only understands CornerBasedShape. Keep custom G2 paths on
    // the same single 0.5dp outline without layering a second border over normal shapes.
    return if (controlEdge) {
        glassModifier.liquidGlassControlEdge(shape, controlEdgeColor, isDark, controlEdgeForceCanvas, floatingGlass != null)
    } else if (nativeOutlineSupported) {
        glassModifier
    } else {
        glassModifier.border(LiquidGlassOutlineWidth, liquidGlassFallbackOutlineBrush(), shape)
    }
}

internal fun supportsLiquidGlassLens(shape: Shape): Boolean =
    shape is CornerBasedShape || shape is RoundedRectangularShape

// Backdrop's highlight lighting assumes circular corners. Continuous masks use
// the cached path rim instead; the lens still reads their radius as an SDF proxy.
internal fun supportsLiquidGlassHighlight(shape: Shape): Boolean =
    shape is CornerBasedShape && shape !is ContinuousCornerBasedShape

@Composable
fun Modifier.liquidGlassSheetSurface(
    fallbackColor: Color,
    shape: Shape,
    backdrop: Backdrop? = null,
    forceFallback: Boolean = false,
    /** Tablet cards are already inset by their frame; only edge-anchored sheets float off the edge. */
    cardSheet: Boolean = usesCardSheets()
): Modifier {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val isDark = LocalIsDarkTheme.current
    val transparency = LocalLiquidGlassTransparency.current
    val activeBackdrop = backdrop ?: LocalLiquidGlassBackdrop.current
    val refractionState = remember { GlassRefractionState() }
    val contrastScrim = liquidGlassContrastScrim(LocalLiquidGlassContrastEnabled.current, fallbackColor)

    return if (isLiquidGlass) {
        val floatingShape = AppRoundedCornerShape(AppPresentation.SheetCorner)
        val sheetTransparency = liquidGlassContrastTransparency(
            LocalLiquidGlassContrastEnabled.current,
            (transparency - 0.10f).coerceIn(0f, 0.90f)
        )
        val scrimAlpha = (0.81f - sheetTransparency * 0.25f).coerceIn(0.58f, 0.81f)
        val floatingSurface = (if (cardSheet) this else padding(start = 14.dp, end = 14.dp, bottom = 12.dp))
            .shadow(
                elevation = 22.dp,
                shape = floatingShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.18f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.40f else 0.30f)
            )

        if (activeBackdrop != null && !forceFallback) {
            val reduceTransparency = LocalReduceTransparency.current
            // Same inputs must yield the same modifier: a fresh element makes the backdrop
            // node rebuild its whole RenderEffect chain on every recomposition.
            floatingSurface.then(
                remember(
                    activeBackdrop, floatingShape, isDark, sheetTransparency, reduceTransparency,
                    refractionState, fallbackColor, scrimAlpha, contrastScrim
                ) {
                    Modifier.liquidGlassBackdrop(
                        backdrop = activeBackdrop,
                        shape = floatingShape,
                        isDark = isDark,
                        transparency = sheetTransparency,
                        reduceTransparency = reduceTransparency,
                        fallbackBlurRadius = AppPresentation.OverlayFallbackBlur,
                        refractionState = refractionState,
                        contentScrimColor = fallbackColor.copy(alpha = scrimAlpha),
                        contrastScrimColor = contrastScrim,
                        scaleOnPress = false
                    )
                }
            )
        } else {
            floatingSurface
                .clip(floatingShape)
                .background(fallbackColor)
                .background(contrastScrim)
                .border(
                    width = LiquidGlassOutlineWidth,
                    brush = liquidGlassFallbackOutlineBrush(),
                    shape = floatingShape
                )
        }
    } else {
        val surfaceShape = if (cardSheet) AppRoundedCornerShape(AppPresentation.SheetCorner) else shape
        shadow(
            elevation = 24.dp,
            shape = surfaceShape,
            ambientColor = Color.Black.copy(alpha = 0.12f),
            spotColor = Color.Black.copy(alpha = 0.16f)
        )
            .clip(surfaceShape)
            .background(fallbackColor)
    }
}

@Composable
fun LiquidGlassSheetContainer(
    fallbackColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    forceFallback: Boolean = false,
    surfaceVisible: Boolean = true,
    contentAlignment: Alignment = Alignment.TopStart,
    /** Tablet card sheet (see adaptiveSheetFrame); non-sheet panels pass false. */
    cardSheet: Boolean = usesCardSheets(),
    content: @Composable BoxScope.() -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val parentBackdrop = backdrop ?: LocalLiquidGlassBackdrop.current
    // The export layer is only recorded for a visible glass surface.
    val containerBackdrop = if (isLiquidGlass && surfaceVisible) rememberLayerBackdrop() else null
    val contentShape = if (isLiquidGlass || cardSheet) AppRoundedCornerShape(AppPresentation.SheetCorner) else shape

    // 弹层保持手机端宽度（平板不拉长，避免内容排版被拉伸）。
    // widthIn 必须位于调用方 fillMaxWidth 之前（外层）才能生效，
    // 因此用外层 Box 居中 + 内层限宽容器实现。
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(modifier = Modifier.widthIn(max = AppPresentation.SheetMaxWidth)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (containerBackdrop != null) Modifier.layerBackdrop(containerBackdrop) else Modifier
                    )
                    .then(
                        if (surfaceVisible) {
                            Modifier.liquidGlassSheetSurface(
                                fallbackColor = fallbackColor,
                                shape = shape,
                                backdrop = parentBackdrop,
                                forceFallback = forceFallback,
                                cardSheet = cardSheet
                            )
                        } else {
                            Modifier
                        }
                     )
            )
            ProvideLiquidGlassBackdrop(containerBackdrop) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isLiquidGlass && !cardSheet) {
                                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp)
                            } else {
                                Modifier
                            }
                        )
                        // Match the inset glass surface. Caller padding stays inside this
                        // boundary so edge buttons retain room for their pressed stretch.
                        .clip(contentShape)
                        .clipToBounds()
                        .then(contentModifier),
                    contentAlignment = contentAlignment,
                    content = content
                )
            }
        }
    }
}

@Composable
fun LiquidGlassColumnSheetContainer(
    fallbackColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    forceFallback: Boolean = false,
    surfaceVisible: Boolean = true,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit
) {
    LiquidGlassSheetContainer(
        fallbackColor = fallbackColor,
        shape = shape,
        modifier = modifier,
        backdrop = backdrop,
        forceFallback = forceFallback,
        surfaceVisible = surfaceVisible
    ) {
        Column(
            modifier = contentModifier.fillMaxWidth(),
            verticalArrangement = verticalArrangement,
            content = content
        )
    }
}

@Composable
fun LiquidGlassSurface(
    shape: Shape,
    fallbackColor: Color,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    contentScrimColor: Color = Color.Transparent,
    tintColor: Color? = null,
    transparencyOverride: Float? = null,
    forceFallback: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    interactive: Boolean = onClick != null,
    pressFeedbackEnabled: Boolean = true,
    effectPadding: Dp = 0.dp,
    /** Extra blur used by animated glass (menus); 0 keeps the surface untouched. */
    blurBoost: Dp = 0.dp,
    /** Used only when refraction is unavailable; normal glass follows transparency. */
    fallbackBlurRadius: Dp? = null,
    decorationModifier: Modifier? = null,
    contentAlignment: Alignment = Alignment.Center,
    /** Optical control rim; large surfaces keep their existing edge unless explicitly opted in. */
    controlEdge: Boolean = false,
    /** Record only the finished surface, so child controls cannot sample the raw page. */
    provideSurfaceBackdrop: Boolean = false,
    /** Material is independent of click handling; containers opt into Overlay explicitly. */
    role: AppSurfaceRole = AppSurfaceRole.Control,
    /** Animated extra blur, resolved only when drawing; replaces [blurBoost] when supplied. */
    blurBoostProvider: (() -> Dp)? = null,
    /** Animated clipping outline, resolved in the layer instead of composition. */
    shapeProvider: (() -> Shape)? = null,
    floatingGlass: FloatingGlass? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val glassLayer = LocalLiquidGlassLayer.current + if (role == AppSurfaceRole.Content) 0 else 1
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" &&
        role != AppSurfaceRole.Content &&
        LocalLiquidGlassCapability.current.supported &&
        !forceFallback && glassLayer <= 3
    val isDark = LocalIsDarkTheme.current
    val useControlEdge = controlEdge && LocalLiquidGlassControlEdgeEnabled.current
    val forceCanvasEdge = LocalLiquidGlassControlEdgeForceCanvas.current
    val edgeColor = tintColor ?: fallbackColor
    val contrastScrim = liquidGlassContrastScrim(
        LocalLiquidGlassContrastEnabled.current,
        tintColor ?: contentScrimColor.takeIf { it.alpha > 0f } ?: fallbackColor
    )
    val transparency = liquidGlassContrastTransparency(
        LocalLiquidGlassContrastEnabled.current,
        (transparencyOverride ?: LocalLiquidGlassTransparency.current).coerceIn(0f, 1f)
    )
    val hdrHighlightEnabled = LocalLiquidGlassHdrHighlightEnabled.current
    val motionEnabled = LocalMotionEnabled.current
    val inheritedBackdrop = LocalLiquidGlassBackdrop.current
    val globalBackdrop = LocalLumiBackgroundBackdrop.current
    // A caller-provided or locally provided backdrop belongs to the surface's
    // actual page. The global Lumi artwork is only the final fallback.
    val activeBackdrop = resolveGlassBackdrop(backdrop, inheritedBackdrop, globalBackdrop)
    val refractionState = remember { GlassRefractionState() }
    val surfaceBackdrop = if (provideSurfaceBackdrop && isLiquidGlass) rememberLayerBackdrop() else null
    val density = LocalDensity.current
    val surfaceClip = if (shapeProvider == null) Modifier.clip(shape) else Modifier.graphicsLayer {
        this.shape = shapeProvider()
        clip = true
    }
    val clickInteractionSource = remember { MutableInteractionSource() }
    val pressed by clickInteractionSource.collectIsPressedAsState()
    val pageScene = com.huangder.lumibooks.ui.animation.LocalPageScene.current
    val pageInMotion = pageScene?.let { it.moving || it.coveredBy?.moving == true } == true
    val pressScale by animateFloatAsState(
        targetValue = if (!pageInMotion && !isLiquidGlass && enabled && pressFeedbackEnabled && onClick != null && motionEnabled && pressed) 0.96f else 1f,
        // Springy rather than a linear dip, so the fallback press still feels elastic.
        animationSpec = if (motionEnabled && !pageInMotion) {
            if (pressed) spring(dampingRatio = 0.7f, stiffness = 1400f) else spring(dampingRatio = 0.4f, stiffness = 520f)
        } else snap(),
        label = "liquidGlassSurfacePressScale"
    )
    val lensShape = remember(shape, density) {
        if (shape is G2ContinuousCornerShape) {
            RoundedCornerShape(with(density) { shape.cornerRadius.toDp() })
        } else {
            shape
        }
    }
    val interactionState = if (interactive) {
        val animationScope = rememberCoroutineScope()
        remember(animationScope) { LiquidGlassButtonInteractionState(animationScope) }
    } else {
        null
    }
    val latestOnClick = rememberUpdatedState(onClick)
    val handlesButtonGesture = isLiquidGlass && enabled && pressFeedbackEnabled &&
        motionEnabled && interactionState != null && !pageInMotion
    LaunchedEffect(handlesButtonGesture, interactionState) {
        if (!handlesButtonGesture) interactionState?.reset()
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = clickInteractionSource,
            indication = null,
            enabled = enabled,
            role = Role.Button
        ) {
            latestOnClick.value?.invoke()
        }
    } else {
        Modifier
    }
    val interactionModifier = if (interactionState != null) {
        Modifier.liquidGlassButtonGesture(
            state = interactionState,
            enabled = handlesButtonGesture
        )
    } else {
        Modifier
    }
    // Callers usually pass a fresh provider lambda. Reading it through state keeps the
    // glass modifier itself stable; the effect block observes the read, so a replaced
    // provider still re-resolves the blur without rebuilding the modifier chain.
    val latestBlurBoostProvider = rememberUpdatedState(blurBoostProvider)
    val hasBlurBoostProvider = blurBoostProvider != null
    val reduceTransparency = LocalReduceTransparency.current
    val nestedControl = glassLayer > 1
    val floating = if (!isLiquidGlass) null else resolveFloatingGlass(
        requested = floatingGlass,
        role = role,
        controlEdge = controlEdge,
        roundButton = shape == CircleShape && onClick != null,
        fallback = fallbackColor,
        scrim = contentScrimColor,
        dark = isDark,
        protectedSurface = reduceTransparency || tintColor != null || LocalLiquidGlassContrastEnabled.current
    )
    val fusionProfile = floating ?: floatingGlass.takeIf { tintColor != null && isLiquidGlass }
    val (registration, fused) = fusionMember(
        fusionProfile.takeIf { enabled && activeBackdrop != null && role == AppSurfaceRole.Control },
        tintColor
    )
    val surfaceModifier = if (fused) Modifier else if (isLiquidGlass && activeBackdrop != null) {
        // Same inputs must yield the same modifier: a fresh element makes the backdrop
        // node rebuild its whole RenderEffect chain on every recomposition.
        remember(
            activeBackdrop, shape, lensShape, isDark, transparency, reduceTransparency,
            contentScrimColor, contrastScrim, tintColor, interactionState, handlesButtonGesture,
            motionEnabled, density, blurBoost, hasBlurBoostProvider, role, fallbackBlurRadius,
            refractionState, useControlEdge, edgeColor, forceCanvasEdge, floating, nestedControl
        ) {
            Modifier.liquidGlassBackdrop(
                backdrop = activeBackdrop,
                shape = shape,
                lensShape = lensShape,
                isDark = isDark,
                transparency = transparency,
                reduceTransparency = reduceTransparency,
                contentScrimColor = contentScrimColor,
                contrastScrimColor = contrastScrim,
                tintColor = tintColor,
                scaleOnPress = false,
                buttonInteractionState = interactionState,
                buttonInteraction = handlesButtonGesture,
                applyButtonTransform = false,
                motionEnabled = motionEnabled,
                blurBoostPx = with(density) { blurBoost.toPx() },
                blurBoostPxProvider = if (hasBlurBoostProvider) {
                    { latestBlurBoostProvider.value?.let { with(density) { it().toPx() } } ?: 0f }
                } else null,
                fallbackBlurRadius = liquidGlassFallbackBlurRadius(role, fallbackBlurRadius?.value).dp,
                refractionState = refractionState,
                floatingGlass = floating,
                nestedControl = nestedControl,
                shadowRadius = 24.dp,
                shadowAlpha = 0f,
                pressedShadowAlpha = 0.02f,
                controlEdge = useControlEdge,
                controlEdgeColor = edgeColor,
                controlEdgeForceCanvas = forceCanvasEdge
            )
        }
    } else if (isLiquidGlass) {
        val fallbackScrim = if (tintColor != null) {
            tintColor.copy(alpha = 0.75f)
        } else if (contentScrimColor.alpha > 0f) {
            contentScrimColor
        } else {
            fallbackColor.copy(alpha = 0.42f)
        }
        Modifier
            .then(surfaceClip)
            .background(fallbackColor)
            .background(
                Brush.verticalGradient(
                    listOf(
                        fallbackScrim.copy(alpha = (fallbackScrim.alpha * 1.20f).coerceAtMost(0.88f)),
                        fallbackScrim.copy(alpha = fallbackScrim.alpha * 0.76f)
                    )
                )
            )
            .background(contrastScrim)
            .then(
                if (useControlEdge) Modifier.liquidGlassControlEdge(shape, edgeColor, isDark, forceCanvasEdge, floating != null)
                else Modifier.border(LiquidGlassOutlineWidth, liquidGlassFallbackOutlineBrush(), shape)
            )
    } else {
        Modifier
            .then(surfaceClip)
            .background(fallbackColor)
    }
    val activeInteractionState = interactionState.takeIf { handlesButtonGesture }
    val surfaceTransformModifier = if (activeInteractionState != null) {
        Modifier.graphicsLayer {
            val transform = liquidGlassButtonLayerTransform(
                size.width, size.height, activeInteractionState.scaleProgress,
                activeInteractionState.offset, 4.dp.toPx(), motionEnabled,
                maxTranslationPx = 6.dp.toPx(),
                wobble = activeInteractionState.wobble,
                wobbleVertical = activeInteractionState.wobbleIsVertical
            )
            translationX = transform.translationX
            translationY = transform.translationY
            scaleX = transform.scaleX
            scaleY = transform.scaleY
        }
    } else Modifier
    val contentTransformModifier = if (activeInteractionState != null) {
        Modifier.graphicsLayer {
            val transform = liquidGlassButtonContentTransform(liquidGlassButtonLayerTransform(
                size.width, size.height, activeInteractionState.scaleProgress,
                activeInteractionState.offset, 4.dp.toPx(), motionEnabled,
                maxTranslationPx = 6.dp.toPx(),
                wobble = activeInteractionState.wobble,
                wobbleVertical = activeInteractionState.wobbleIsVertical
            ))
            translationX = transform.translationX
            translationY = transform.translationY
            scaleX = transform.scaleX
            scaleY = transform.scaleY
            clip = false
        }
    } else Modifier

    val drawPressedHighlight: DrawScope.() -> Unit = {
        val pressProgress = interactionState?.pressProgress ?: 0f
        val highlightPosition = interactionState?.position
        if (handlesButtonGesture && highlightPosition != null && pressProgress > 0.001f) {
            val highlightCenter = Offset(
                x = highlightPosition.x.coerceIn(0f, size.width),
                y = highlightPosition.y.coerceIn(0f, size.height)
            )
            val radius = size.minDimension * if (isDark) 1.5f else 1.1f
            val tonalHighlight = tonalGlassHighlight(fallbackColor)
            val highlightColors = if (hdrHighlightEnabled) {
                listOf(
                    hdrHighlightColor(
                        // The specular core is neutral white so it can cross the
                        // SDR white point even on a dark glass surface.
                        source = Color.White,
                        luminanceScale = if (isDark) 1.30f else 1.25f,
                        alpha = (if (isDark) 0.58f else 0.42f) * pressProgress
                    ),
                    hdrHighlightColor(
                        source = tonalHighlight,
                        luminanceScale = 1.06f,
                        alpha = (if (isDark) 0.18f else 0.10f) * pressProgress
                    ),
                    hdrHighlightColor(
                        source = tonalHighlight,
                        luminanceScale = 1f,
                        alpha = 0f
                    )
                )
            } else {
                listOf(
                    Color.White.copy(alpha = (if (isDark) 0.15f else 0.18f) * pressProgress),
                    tonalHighlight.copy(alpha = (if (isDark) 0.08f else 0.06f) * pressProgress),
                    tonalHighlight.copy(alpha = 0f)
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = highlightColors,
                    center = highlightCenter,
                    radius = radius
                ),
                radius = radius,
                center = highlightCenter,
                blendMode = BlendMode.Plus
            )
        }
    }

    // Keep native elevation off transparent surfaces. Backdrop masks its own shadow outside the rim.
    Box(
        modifier = modifier
            .then(decorationModifier ?: Modifier)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(clickModifier)
            .then(interactionModifier),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(effectPadding)
                .then(registration)
                .then(if (surfaceBackdrop != null) Modifier.layerBackdrop(surfaceBackdrop) else Modifier)
                .then(surfaceTransformModifier)
                .then(surfaceModifier)
                .then(surfaceClip)
                .drawWithContent {
                if (isDark && !fused) drawPressedHighlight()
                drawContent()
            }
            .cardOutline(shape, includeLiquidGlass = role == AppSurfaceRole.Content)
        )
        val surfaceScope = this
        CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides (surfaceBackdrop ?: activeBackdrop),
            LocalLiquidGlassLayer provides glassLayer
        ) {
            Box(
                modifier = Modifier.then(contentTransformModifier),
                contentAlignment = contentAlignment
            ) {
                with(surfaceScope) { content() }
            }
        }
        if (!isDark && !fused) {
            // Draw the specular light over the icon as well as the glass. Dark mode
            // keeps its existing highlight below the content and its original brightness.
            Box(Modifier.matchParentSize().padding(effectPadding)
                .then(surfaceTransformModifier)
                .then(surfaceClip)
                .drawWithContent { drawContent(); drawPressedHighlight() })
        }
    }
}
