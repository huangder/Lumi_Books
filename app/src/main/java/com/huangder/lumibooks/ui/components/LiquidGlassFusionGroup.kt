package com.huangder.lumibooks.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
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

private data class Member(val bounds: Rect, val profile: FloatingGlass)
private data class PairFrame(val left: Member, val right: Member, val pressRight: Boolean)

private class FusionState {
    var host: LayoutCoordinates? = null
    val members = mutableMapOf<Any, Pair<LayoutCoordinates, FloatingGlass>>()
    val progress = Animatable(0f).apply { updateBounds(lowerBound = 0f) }
    var drag by mutableFloatStateOf(0f)
    var frame by mutableStateOf<PairFrame?>(null)
    var failed by mutableStateOf(false)
    val drawing by derivedStateOf { !failed && frame != null && progress.value > 0.002f }

    fun hit(x: Float, y: Float, dp: Float): PairFrame? {
        val parent = host?.takeIf { it.isAttached } ?: return null
        if (members.size != 2) return null
        val root = parent.findRootCoordinates()
        val parts = members.values.map { (child, profile) ->
            if (!child.isAttached || child.findRootCoordinates() !== root) return null
            Member(parent.localBoundingBoxOf(child, clipBounds = false), profile)
        }.sortedBy { it.bounds.left }
        val (a, b) = parts
        if (!canFuse(a.bounds, b.bounds, dp)) return null
        val pos = androidx.compose.ui.geometry.Offset(x, y)
        if (!a.bounds.contains(pos) && !b.bounds.contains(pos)) return null
        return PairFrame(a, b, b.bounds.contains(pos))
    }
}

private val IndependentShell = Modifier to false
private val LocalFusion = compositionLocalOf<FusionState?> { null }

// Register only the outside shell. Icon layers, tab indicators and menu content stay separate.
@Composable
internal fun fusionMember(profile: FloatingGlass?): Pair<Modifier, Boolean> {
    val group = LocalFusion.current
    if (group == null || profile == null) return IndependentShell
    val id = remember { Any() }
    DisposableEffect(group, id) {
        onDispose { group.members.remove(id) }
    }
    val registration = remember(group, id, profile) {
        Modifier.onGloballyPositioned { group.members[id] = it to profile }
    }
    return registration to group.drawing
}

@Composable
internal fun LiquidGlassFusionGroup(
    enabled: Boolean = true,
    backdrop: Backdrop? = null,
    content: @Composable () -> Unit
) {
    val source = resolveGlassBackdrop(backdrop, LocalLiquidGlassBackdrop.current, LocalLumiBackgroundBackdrop.current)
    val eligible = enabled && Build.VERSION.SDK_INT >= 33 && source != null &&
        LocalAppTheme.current == "liquid_glass" && LocalLiquidGlassCapability.current.supported &&
        LocalMotionEnabled.current && !LocalReduceTransparency.current &&
        !LocalLiquidGlassContrastEnabled.current && !LocalLiquidGlassControlEdgeForceCanvas.current
    val group = if (eligible) remember(source) { FusionState() } else null
    val scope = rememberCoroutineScope()
    val observer = if (group == null) Modifier else remember(group) {
        Modifier.onGloballyPositioned { group.host = it }.pointerInput(group) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val frame = group.hit(down.position.x, down.position.y, density) ?: return@awaitEachGesture
                group.frame = frame
                group.drag = 0f
                scope.launch { group.progress.animateTo(1f, spring(0.85f, 540f)) }
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val p = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!p.pressed || event.changes.size != 1) break
                        val delta = p.position - down.position
                        if (abs(delta.y) > viewConfiguration.touchSlop * 1.5f) break
                        group.drag = ((if (frame.pressRight) -delta.x else delta.x) / (16f * density)).coerceIn(-1f, 1f)
                    }
                } finally {
                    scope.launch { group.progress.animateTo(0f, spring(0.77f, 330f)) }
                }
            }
        }
    }
    Box(observer, propagateMinConstraints = true) {
        if (Build.VERSION.SDK_INT >= 33 && group != null && source != null) {
            FusionLayer(group, source, Modifier.matchParentSize())
        }
        CompositionLocalProvider(LocalFusion provides group) { content() }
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
    val layer = remember(source, group, frame, shader, dark, transparency, edge) {
        Modifier.layout { measurable, constraints ->
            val halo = ceil(10f * density).toInt()
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val shell = measurable.measure(Constraints.fixed(w + halo * 2, h + halo * 2))
            layout(w, h) { shell.place(-halo, -halo) }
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
                shader.setFloatUniform(name, (rect.center.x + halo) * scale,
                    (rect.center.y + halo) * scale, (rect.width - rect.height) * 0.5f * scale,
                    rect.height * 0.5f * scale)
            }
            setCapsule("leftCap", frame.left.bounds)
            setCapsule("rightCap", frame.right.bounds)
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
