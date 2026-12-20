package com.huangder.lumibooks.ui.components

import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassTransparency
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSurfaceRole
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppFeaturedCard
import com.huangder.lumibooks.ui.theme.LocalAppPageGroup
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.LocalLumiBackgroundBackdrop
import com.huangder.lumibooks.ui.theme.cardOutline
import com.huangder.lumibooks.ui.theme.themedControls
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens

@Composable
internal fun LumiCardWithControlBackdrop(
    modifier: Modifier,
    shape: Shape,
    content: @Composable (Modifier) -> Unit
) {
    val surface = Modifier.lumiCardSurface(shape = shape)
    val sampleCard = LocalAppTheme.current == "liquid_glass" && LocalLiquidGlassCapability.current.supported &&
        themedControls()?.hasCardPhoto(LocalAppPageGroup.current) == true
    if (!sampleCard) {
        content(modifier.then(surface))
        return
    }

    val cardBackdrop = rememberLayerBackdrop()
    Box(modifier) {
        // Capture the painted card alone so its glass controls never sample their own output.
        Box(Modifier.matchParentSize().layerBackdrop(cardBackdrop).then(surface))
        ProvideLiquidGlassBackdrop(cardBackdrop) { content(Modifier) }
    }
}

@Composable
fun Modifier.lumiCardSurface(
    color: Color = AppColors.CardBg,
    shape: Shape = RectangleShape,
    controlEdge: Boolean = false,
    role: AppSurfaceRole = if (controlEdge) AppSurfaceRole.Control else AppSurfaceRole.Content,
    showOutline: Boolean = true,
    fallbackOutline: Color = Color.Unspecified,
    featured: AppFeaturedCard? = null
): Modifier {
    // Content groups are a stable reading plane. Only controls sample the artwork.
    if (role == AppSurfaceRole.Content) {
        val customization = themedControls()
        val group = LocalAppPageGroup.current
        val corner = if (featured == null) customization?.cardCorner(group) else customization?.featuredCardCorner(featured)
        val cardShape = if (corner == null || shape == RectangleShape) shape else AppRoundedCornerShape(corner)
        val fill = customization?.contentCard(group, color, cardShape) ?: Modifier.background(color, cardShape)
        val edge = if (!showOutline) null else if (featured == null) customization?.cardEdge(group, cardShape)
            else customization?.featuredCardEdge(featured, cardShape)
        val surface = then(edge ?: Modifier).then(fill)
        return if (showOutline && edge == null) {
            surface.cardOutline(cardShape, includeLiquidGlass = true, fallback = fallbackOutline)
        } else surface
    }
    if (LocalReduceTransparency.current &&
        com.huangder.lumibooks.ui.theme.LocalAppTheme.current != "liquid_glass"
    ) return background(color, shape)
    val backdrop = LocalLumiBackgroundBackdrop.current ?: return background(color, shape)
    val dark = LocalIsDarkTheme.current
    val transparency = LocalLiquidGlassTransparency.current
    val profile = if (LocalAppTheme.current == "liquid_glass") resolveFloatingGlass(
        requested = null, role = role, controlEdge = controlEdge, roundButton = false,
        fallback = color, scrim = Color.Transparent, dark = dark,
        protectedSurface = LocalReduceTransparency.current || LocalLiquidGlassContrastEnabled.current
    ) else null
    val refraction = remember(shape) { GlassRefractionState() }
    val wash = remember(profile, transparency, dark) { profile?.wash(transparency, dark) }
    val tint = if (dark) Color(0xFF151518).copy(alpha = 0.42f)
        else Color.White.copy(alpha = 0.42f)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (profile == null) {
                blur(8.dp.toPx())
            } else {
                val original = renderEffect
                val inset = padding
                refraction.render(
                    supported = android.os.Build.VERSION.SDK_INT >= 33 && supportsLiquidGlassLens(shape),
                    normalBlurPx = profile.blurRadius(transparency).toPx(),
                    fallbackBlurPx = 8.dp.toPx(),
                    resetEffects = { renderEffect = original; padding = inset },
                    blur = { blur(it) },
                    refract = { lens(profile.lensHeight.toPx(), profile.lensAmount.toPx()) },
                    onFailure = { android.util.Log.w("LiquidGlass", "Control lens unavailable", it) }
                )
            }
        },
        highlight = null,
        shadow = { profile?.shadow ?: com.kyant.backdrop.shadow.Shadow.Default },
        onDrawSurface = { if (wash != null) drawRect(wash) else drawRect(tint) }
    ).then(
        if (controlEdge && (
            com.huangder.lumibooks.ui.theme.LocalAppTheme.current != "liquid_glass" ||
                LocalLiquidGlassControlEdgeEnabled.current
        )) Modifier.liquidGlassControlEdge(
            shape, color, dark, LocalLiquidGlassControlEdgeForceCanvas.current, soft = profile != null
        ) else Modifier.border(0.5.dp, Color.White.copy(alpha = 0.38f), shape)
    )
}
