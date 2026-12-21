package com.huangder.lumibooks.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.kyant.backdrop.LocalBackdropSamplingScale
import com.huangder.lumibooks.ui.theme.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil

internal fun canFuse(left: Rect, right: Rect, dp: Float): Boolean =
    left.width >= left.height && right.width >= right.height &&
        minOf(left.height, right.height) >= 28f * dp &&
        right.left - left.right in 0f..16f * dp &&
        abs(left.center.y - right.center.y) <= 3f * dp

private data class Registration(val coordinates: LayoutCoordinates, val profile: FloatingGlass, val tint: Color)
private data class Member(val id: Any, val bounds: Rect, val profile: FloatingGlass, val tint: Color)

// Physical x order also works in RTL. For an interior button prefer the nearer
// edge of the touch, and never skip over another control to find a partner.
internal fun fusionPair(bounds: List<Rect>, touch: Offset, dp: Float): Int? {
    val index = bounds.indexOfFirst { it.contains(touch) }
    if (index < 0) return null
    val target = bounds[index]
    val left = bounds.getOrNull(index - 1)?.takeIf { canFuse(it, target, dp) }
    val right = bounds.getOrNull(index + 1)?.takeIf { canFuse(target, it, dp) }
    return when {
        left == null && right == null -> null
        right == null -> index - 1
        left == null -> index
        touch.x - left.right < right.left - touch.x -> index - 1
        else -> index
    }
}

private data class PairFrame(val left: Member, val right: Member, val pressRight: Boolean)

private class FusionState {
    var host: LayoutCoordinates? = null
    val members = mutableMapOf<Any, Registration>()
    val progress = Animatable(0f).apply { updateBounds(lowerBound = 0f) }
    var drag by mutableFloatStateOf(0f)
    var frame by mutableStateOf<PairFrame?>(null)
    var failed by mutableStateOf(false)
    val drawing by derivedStateOf { !failed && frame != null && progress.value > 0.002f }

    fun hit(x: Float, y: Float, dp: Float): PairFrame? {
        val parent = host?.takeIf { it.isAttached } ?: return null
        if (members.size < 2 || failed) return null
        val root = parent.findRootCoordinates()
        val parts = members.mapNotNull { (id, registration) ->
            val (child, profile, tint) = registration
            if (!child.isAttached || child.findRootCoordinates() !== root) return@mapNotNull null
            Member(id, parent.localBoundingBoxOf(child, clipBounds = false), profile, tint)
        }.sortedBy { it.bounds.left }
        val pos = Offset(x, y)
        val i = fusionPair(parts.map { it.bounds }, pos, dp) ?: return null
        return PairFrame(parts[i], parts[i + 1], parts[i + 1].bounds.contains(pos))
    }
}

private val IndependentShell = Modifier to false
private val LocalFusion = compositionLocalOf<FusionState?> { null }

// Register only the outside shell. Icon layers, tab indicators and menu content stay separate.
@Composable
internal fun fusionMember(profile: FloatingGlass?, tint: Color? = null): Pair<Modifier, Boolean> {
    val group = LocalFusion.current
    if (group == null || profile == null) return IndependentShell
    val id = remember { Any() }
    DisposableEffect(group, id) {
        onDispose {
            group.members.remove(id)
            val frame = group.frame
            if (frame?.left?.id === id || frame?.right?.id === id) group.frame = null
        }
    }
    val registration = remember(group, id, profile, tint) {
        Modifier.onGloballyPositioned { group.members[id] = Registration(it, profile, tint ?: Color.Transparent) }
    }
    val frame = group.frame
    return registration to (group.drawing && (frame?.left?.id === id || frame?.right?.id === id))
}

/** Keep row weight, scroll and padding on the host, outside the optical layer. */
@Composable
internal fun GlassActionRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: @Composable RowScope.() -> Unit
) {
    if (LocalAppTheme.current != "liquid_glass" || Build.VERSION.SDK_INT < 33) {
        Row(modifier, horizontalArrangement, verticalAlignment, content)
        return
    }
    LiquidGlassFusionGroup(modifier = modifier) {
        Row(horizontalArrangement = horizontalArrangement, verticalAlignment = verticalAlignment, content = content)
    }
}

@Composable
internal fun LiquidGlassFusionGroup(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backdrop: Backdrop? = null,
    content: @Composable () -> Unit
) {
    val source = resolveGlassBackdrop(backdrop, LocalLiquidGlassBackdrop.current, LocalLumiBackgroundBackdrop.current)
    val eligible = Build.VERSION.SDK_INT >= 33 && source != null &&
        LocalAppTheme.current == "liquid_glass" && LocalLiquidGlassCapability.current.supported &&
        LocalMotionEnabled.current && !LocalReduceTransparency.current &&
        !LocalLiquidGlassContrastEnabled.current && !LocalLiquidGlassControlEdgeForceCanvas.current
    val group = if (eligible) remember(source) { FusionState() } else null
    // Removing this ancestor pointer node on long press detaches the tab menu's
    // active hit path. Pause the glass effect without interrupting the child's drag.
    val fusionEnabled by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    val observer = if (group == null) Modifier else remember(group) {
        Modifier.onGloballyPositioned { group.host = it }.pointerInput(group) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (!fusionEnabled) return@awaitEachGesture
                val frame = group.hit(down.position.x, down.position.y, density) ?: return@awaitEachGesture
                group.frame = frame
                group.drag = 0f
                scope.launch { group.progress.animateTo(1f, spring(0.85f, 540f)) }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (!fusionEnabled) break
                        val p = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!p.pressed || event.changes.size != 1) break
                        val delta = p.position - down.position
                        if (abs(delta.y) > viewConfiguration.touchSlop * 1.5f) break
                        // A horizontal list can claim this gesture in the main pass.
                        // Observe its decision without consuming the child's click.
                        if (abs(delta.x) > viewConfiguration.touchSlop) {
                            val final = awaitPointerEvent(PointerEventPass.Final)
                            if (final.changes.any { it.id == down.id && it.isConsumed }) break
                        }
                        group.drag = ((if (frame.pressRight) -delta.x else delta.x) / (16f * density)).coerceIn(-1f, 1f)
                    }
                } finally {
                    scope.launch { group.progress.animateTo(0f, spring(0.77f, 330f)) }
                }
            }
        }
    }
    Box(modifier.then(observer), propagateMinConstraints = true) {
        if (enabled && Build.VERSION.SDK_INT >= 33 && group != null && source != null) {
            FusionLayer(group, source, Modifier.matchParentSize())
        }
        CompositionLocalProvider(LocalFusion provides group.takeIf { enabled }) { content() }
    }
}

@RequiresApi(33)
@Composable
private fun FusionLayer(group: FusionState, source: Backdrop, modifier: Modifier) {
    val dark = LocalIsDarkTheme.current
    val transparency = LocalLiquidGlassTransparency.current
    val edge = LocalLiquidGlassControlEdgeEnabled.current
    // Keep the compiled program across gestures, but no offscreen layer while idle.
    val program = remember(group) { lazy { RuntimeShader(GlassFusionShader) } }
    if (!group.drawing) return
    val shader = try {
        program.value
    } catch (failure: Exception) {
        SideEffect { group.failed = true }
        android.util.Log.w("GlassFusion", "Using independent controls", failure)
        return
    }
    val frame = group.frame ?: return
    // The Backdrop node clips to its measurement. Expand only the non-interactive
    // sibling, so the raised rim and shadow can extend beyond the touch bounds.
    // Bound the offscreen allocation to the two active members, even on long scrolling rows.
    val x = frame.left.bounds.left.toInt()
    val y = minOf(frame.left.bounds.top, frame.right.bounds.top).toInt()
    val width = ceil(frame.right.bounds.right).toInt() - x
    val height = ceil(maxOf(frame.left.bounds.bottom, frame.right.bounds.bottom)).toInt() - y
    val layer = remember(source, group, frame, shader, dark, transparency, edge) {
        Modifier.layout { measurable, constraints ->
            val halo = ceil(10f * density).toInt()
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val shell = measurable.measure(Constraints.fixed(width + halo * 2, height + halo * 2))
            layout(w, h) { shell.place(x - halo, y - halo) }
        }.drawPlainBackdrop(source, shape = { RectangleShape }, effects = {
            val a = frame.left.profile
            val b = frame.right.profile
            val t = group.progress.value.coerceIn(0f, 1f)
            vibrancy()
            blur(maxOf(a.blurRadius(transparency), b.blurRadius(transparency)).toPx())
            padding = 0f
            val halo = ceil(10f * density)
            val scale = samplingScale
            fun setCapsule(name: String, rect: Rect) {
                shader.setFloatUniform(name, (rect.center.x - x + halo) * scale,
                    (rect.center.y - y + halo) * scale, (rect.width - rect.height) * 0.5f * scale,
                    rect.height * 0.5f * scale)
            }
            setCapsule("leftCap", frame.left.bounds)
            setCapsule("rightCap", frame.right.bounds)
            shader.setColorUniform("leftTint", frame.left.tint.toArgb())
            shader.setColorUniform("rightTint", frame.right.tint.toArgb())
            shader.setFloatUniform("optics", density * scale, t, if (frame.pressRight) 1f else 0f, group.drag)
            shader.setFloatUniform("material", a.opacity(transparency, dark), b.opacity(transparency, dark),
                if (dark) 1f else 0f, if (edge) 1f else 0f)
            shader.setFloatUniform("lens", a.lensHeight.toPx() * scale, a.lensAmount.toPx() * scale)
            val fused = RenderEffect.createRuntimeShaderEffect(shader, "content")
            renderEffect = renderEffect?.let { RenderEffect.createChainEffect(fused, it) } ?: fused
        })
    }
    // This layer includes the fine rim as well as the blur. Respect the adaptive
    // governor and the explicitly selected performance mode.
    val quality = LocalLiquidGlassSamplingQuality.current
    val scale = minOf(quality.tabPrismScale, maxOf(quality.scale, 2f / 3f))
    CompositionLocalProvider(LocalBackdropSamplingScale provides scale) {
        Box(modifier.then(layer))
    }
}
