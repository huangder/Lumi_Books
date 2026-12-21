package com.huangder.lumibooks.ui.components

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import android.os.Build
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.DpSize
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.SpringSpec
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppShapes
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.BiasAbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassTransparency
import com.huangder.lumibooks.ui.theme.LocalLumiBackgroundBackdrop
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.directionalIcon
import com.huangder.lumibooks.domain.model.MenuAnimationStyle
import com.huangder.lumibooks.ui.theme.LocalMenuAnimationStyle
import com.huangder.lumibooks.ui.theme.AppType
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

data class LiquidGlassMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    val dividerBefore: Boolean = false,
    val groupTitle: String? = null,
    val selectedState: (() -> Boolean)? = null,
    val subtitle: String? = null,
    val submenuItems: List<LiquidGlassMenuItem> = emptyList(),
    val enabled: Boolean = true,
    val newFeature: NewFeature? = null,
    val onClick: () -> Unit = {}
) {
    fun isSelected(): Boolean = selectedState?.invoke() ?: selected
}

/**
 * Spring parameters for the anchored menu morph.
 *
 * Normalized progress (0 = the trigger control's own rectangle, 1 = the settled
 * menu rectangle) is animated with these specs. Keep every value overridable so
 * one menu can be tuned without editing the animation logic.
 */
data class LiquidGlassMenuMotion(
    val openStiffness: Float = DefaultOpenStiffness,
    val openDampingRatio: Float = DefaultOpenDampingRatio,
    /** Extra kick added on top of the momentum carried over from an interruption. */
    val openInitialVelocity: Float = 0f,
    val closeStiffness: Float = DefaultCloseStiffness,
    val closeDampingRatio: Float = DefaultCloseDampingRatio,
    /** Extra kick added on top of the momentum carried over from an interruption. */
    val closeInitialVelocity: Float = 0f,
    /**
     * Phase at which a close counts as finished. A critically damped return creeps through its
     * last few percent for a long time while nothing visible changes; ending there hands the
     * trigger back promptly instead of redrawing an invisible tail.
     */
    val closeVisibilityThreshold: Float = LiquidGlassMenuMorph.ProgressVisibilityThreshold
) {
    internal fun openSpec(): SpringSpec<Float> = spring(
        dampingRatio = openDampingRatio,
        stiffness = openStiffness,
        visibilityThreshold = LiquidGlassMenuMorph.ProgressVisibilityThreshold
    )

    internal fun closeSpec(): SpringSpec<Float> = spring(
        dampingRatio = closeDampingRatio,
        stiffness = closeStiffness,
        visibilityThreshold = closeVisibilityThreshold
    )

    companion object {
        /**
         * Readable anticipation and travel, followed by a visible, soft overshoot.
         * A spring's duration scales with `1 / sqrt(stiffness)`, so the values
         * here are the single knob for overall speed: quartering stiffness
         * roughly doubles the time taken while keeping the damping ratio (and
         * therefore the overshoot) identical.
         */
        const val DefaultOpenStiffness = 150f
        const val DefaultOpenDampingRatio = 0.62f

        /** Closing is quicker and only barely under-damped, so it settles softly. */
        const val DefaultCloseStiffness = 220f
        const val DefaultCloseDampingRatio = 0.80f

        val Default = LiquidGlassMenuMotion()
        internal val Legacy = LiquidGlassMenuMotion(120f, 0.7f, 0f, 155f, 0.82f)
    }
}

data class LiquidGlassMenuSpec(
    val anchorBounds: Rect,
    val width: Dp,
    val items: List<LiquidGlassMenuItem>,
    val alignEnd: Boolean = true,
    val maxVisibleItems: Int = 8,
    /**
     * Corner radius of the trigger control. `null` treats the trigger as a
     * capsule (half of its shortest side), which is what circular glass buttons
     * need so the menu can start out as the button itself.
     */
    val anchorCornerRadius: Dp? = null,
    val motion: LiquidGlassMenuMotion = LiquidGlassMenuMotion.Default,
    val onDismiss: () -> Unit = {},
    val sourceId: Any? = null,
    val preferAbove: Boolean = false,
    /** Window-space area that stays interactive, e.g. the TTS playback capsule. */
    val passThroughBounds: (() -> Rect)? = null,
    val surfaceColor: Color = Color.Unspecified,
    val contentColor: Color = Color.Unspecified,
    val forceSolid: Boolean = false,
    /** A viewport-sized panel that uses opacity only, independent of the global menu style. */
    val fadeOnlyPanel: Boolean = false,
    /** Disable for compact selectors whose first option overlaps the trigger hit area. */
    val keepTriggerInteractive: Boolean = true,
    /** Embedded playback controls remain visible and usable beside their menu. */
    val keepAnchorVisible: Boolean = false,
    /** The host supplies scrolling and an atomic, single-submission selection callback. */
    val content: (@Composable (enabled: Boolean, select: (() -> Unit) -> Unit) -> Unit)? = null,
    /** How a tap outside the menu closes it. Back and the trigger always return to the trigger. */
    val outsideDismissStyle: LiquidMenuCloseStyle = LiquidMenuCloseStyle.ReturnToSource,
    /**
     * Called when a [LiquidMenuCloseStyle.Vanish] close has finished, before the trigger is
     * released, so the caller can remove the trigger without it flashing back for a frame.
     */
    val onVanished: (() -> Unit)? = null,
    val rowPositioned: ((Int, LayoutCoordinates) -> Unit)? = null,
    val highlightedRow: (() -> Int)? = null,
    val matchAnchorCapsule: Boolean = false
)

/**
 * Geometry and timing math for the anchored menu morph.
 *
 * The container *is* the animation: it starts on the trigger control's rectangle
 * and settles on the menu rectangle, so the user reads one piece of glass
 * changing shape instead of a second panel popping in next to the button.
 * Keeping this free of Compose state makes every curve unit-testable.
 */
internal object LiquidGlassMenuMorph {
    /** Spring visibility threshold; also the Animatable's own threshold. */
    const val ProgressVisibilityThreshold = 0.001f

    /** Corner radius the expanded menu settles on. */
    const val TargetCornerRadiusDp = 24f

    /** Progress where the anticipation squash ends and the growth takes over. */
    const val SquashEnd = 0.35f

    /** How much smaller than the trigger the glass gets at the deepest point. */
    const val SquashAmount = 0.12f

    const val PressEnd = 0.28f
    const val PressAmount = 0.10f

    /** Container opacity reaches 1 here, both while opening and while closing. */
    const val FadeInEnd = 0.15f

    /** Blur added on top of the surface blur while the container is still fresh. */
    const val BlurBoostDp = 10f

    /** Growth progress at which the contents start to surface. */
    const val ContentRevealStart = 0.15f

    /** How far a row travels while it surfaces. */
    const val ItemTravelDp = 8f

    /** Row scale at the moment it starts to surface. */
    const val ItemStartScale = 1f

    /** Blur applied to the whole content group while it surfaces. */
    const val ContentBlurDp = 6f

    /** Total reveal spread across all items; small enough to read as one group. */
    const val ItemRevealSpread = 0.06f

    /** Lowest reveal at which a row starts accepting taps. */
    const val ItemClickableReveal = 0.55f

    /** How far past the target a spring may overshoot before the geometry clamps. */
    private const val MaxOvershoot = 0.10f

    /** Exponent that locks the anchored edge early in the expansion. */
    private const val NearEdgeExponent = 0.4f

    private const val AnchorMatchTolerancePx = 1f

    fun sameAnchor(first: Rect?, second: Rect): Boolean {
        if (first == null) return false
        return abs(first.left - second.left) < AnchorMatchTolerancePx &&
            abs(first.top - second.top) < AnchorMatchTolerancePx &&
            abs(first.width - second.width) < AnchorMatchTolerancePx &&
            abs(first.height - second.height) < AnchorMatchTolerancePx
    }

    /** A menu re-anchored on the same control resumes from the current shape. */
    fun keepsCurrentProgress(currentAnchor: Rect?, newAnchor: Rect, progress: Float): Boolean =
        progress > 0f && sameAnchor(currentAnchor, newAnchor)

    fun menuHeightPx(
        itemCount: Int,
        maxVisibleItems: Int,
        rowHeightPx: Float,
        paddingPx: Float
    ): Float = itemCount.coerceAtMost(maxVisibleItems).coerceAtLeast(0) * rowHeightPx + paddingPx

    /** Radius of a trigger that has no explicit shape: a capsule. */
    fun capsuleCornerRadiusPx(anchor: Rect): Float = min(anchor.width, anchor.height) / 2f

    fun capsuleBounds(source: Rect, target: Rect, phase: Float): Rect {
        val growth = easeBetween(0.07f, 1f, phase)
        val squeeze = easeBetween(0f, 0.20f, phase) * (1f - easeBetween(0.20f, 0.7f, phase))
        val inset = target.width * squeeze * 0.045f
        return Rect(target.left + inset, lerp(source.top, target.top, growth), target.right - inset, target.bottom)
    }

    fun targetRect(
        anchor: Rect,
        widthPx: Float,
        heightPx: Float,
        hostWidthPx: Float,
        hostHeightPx: Float,
        marginPx: Float,
        gapPx: Float,
        alignEnd: Boolean,
        overlapAnchor: Boolean = true,
        preferAbove: Boolean = false
    ): Rect {
        val width = widthPx.coerceIn(1f, (hostWidthPx - marginPx * 2f).coerceAtLeast(1f))
        val height = heightPx.coerceIn(1f, (hostHeightPx - marginPx * 2f).coerceAtLeast(1f))
        val preferredX = if (alignEnd) anchor.right - width else anchor.left
        val x = preferredX.coerceIn(
            marginPx,
            (hostWidthPx - width - marginPx).coerceAtLeast(marginPx)
        )
        val belowY = if (overlapAnchor) anchor.top else anchor.bottom + gapPx
        val aboveY = if (overlapAnchor) anchor.bottom - height else anchor.top - height - gapPx
        val y = if (!preferAbove && belowY + height <= hostHeightPx - marginPx) {
            belowY
        } else {
            aboveY.coerceAtLeast(marginPx)
        }
        val safeY = y.coerceIn(marginPx, (hostHeightPx - height - marginPx).coerceAtLeast(marginPx))
        return Rect(x, safeY, x + width, safeY + height)
    }

    /** 1 right after the touch, decaying to 0 as the container starts growing. */
    fun touchImpulse(progress: Float): Float =
        ((SquashEnd - progress) / SquashEnd).coerceIn(0f, 1f)

    /**
     * Parabolic anticipation: while the container is still trigger-sized it
     * compresses to [SquashAmount] below its own size and springs back, so the
     * glass reads as being pressed before it stretches out into the menu.
     */
    fun squashScale(progress: Float, continuous: Boolean = false): Float {
        val end = if (continuous) PressEnd else SquashEnd
        val amount = if (continuous) PressAmount else SquashAmount
        val peak = end / 2f
        if (progress <= 0f || progress >= end) return 1f
        val offset = (progress - peak) / peak
        return 1f - amount * (1f - offset * offset)
    }

    /**
     * 0 while the glass compresses, then 0..1 for the actual morph. Deliberately
     * unbounded above so the spring's overshoot survives the remap; [morphRect]
     * is what clamps it to the allowed overshoot.
     */
    fun growthProgress(progress: Float, continuous: Boolean = true): Float {
        val end = if (continuous) PressEnd else SquashEnd
        return ((progress - end) / (1f - end)).coerceAtLeast(0f)
    }

    /** Opacity of the container: quick fade in when opening, fade out when closing. */
    fun containerAlpha(progress: Float): Float = (progress / FadeInEnd).coerceIn(0f, 1f)

    /** Animated glass blur: very blurry while fresh, crisp once settled. */
    fun blurBoostDp(progress: Float): Float =
        (1f - progress.coerceIn(0f, 1f)) * BlurBoostDp

    /**
     * +1 when the stable (anchored) edge on this axis is the trailing one, -1
     * when it is the leading one. The anchored edge is whichever edge of the
     * trigger ends up closest to its counterpart on the menu, which keeps the
     * menu glued to the side of the button it grew out of.
     */
    fun nearEdgeBias(
        sourceStart: Float,
        sourceEnd: Float,
        targetStart: Float,
        targetEnd: Float
    ): Float = if (abs(targetEnd - sourceEnd) <= abs(targetStart - sourceStart)) 1f else -1f

    fun nearEdgeBiasX(source: Rect, target: Rect): Float =
        nearEdgeBias(source.left, source.right, target.left, target.right)

    fun nearEdgeBiasY(source: Rect, target: Rect): Float =
        nearEdgeBias(source.top, source.bottom, target.top, target.bottom)

    /** Corner of the menu the trigger stays attached to. */
    fun nearAlignment(source: Rect, target: Rect): Alignment =
        BiasAbsoluteAlignment(nearEdgeBiasX(source, target), nearEdgeBiasY(source, target))

    fun morphRect(source: Rect, target: Rect, progress: Float, continuous: Boolean = true): Rect {
        val clamped = growthProgress(progress, continuous).coerceIn(0f, 1f + MaxOvershoot)
        val nearT = clamped.coerceAtLeast(0f).pow(NearEdgeExponent)
        val farT = clamped
        val nearX = nearEdgeBiasX(source, target)
        val nearY = nearEdgeBiasY(source, target)

        val left = lerp(source.left, target.left, if (nearX < 0f) nearT else farT)
        val right = lerp(source.right, target.right, if (nearX > 0f) nearT else farT)
        val top = lerp(source.top, target.top, if (nearY < 0f) nearT else farT)
        val bottom = lerp(source.bottom, target.bottom, if (nearY > 0f) nearT else farT)

        val scale = squashScale(progress, continuous)
        if (scale >= 1f) return Rect(left, top, right, bottom)

        // The squash only happens while the container is still the trigger's own
        // rectangle, so compressing around its centre squashes the button itself.
        val centerX = (left + right) / 2f
        val centerY = (top + bottom) / 2f
        val halfWidth = (right - left) / 2f * scale
        val halfHeight = (bottom - top) / 2f * scale
        return Rect(
            centerX - halfWidth,
            centerY - halfHeight,
            centerX + halfWidth,
            centerY + halfHeight
        )
    }

    /** [growthProgress] drives the radius, so the squashing button keeps its own. */
    private fun easeBetween(start: Float, end: Float, phase: Float): Float {
        val fraction = ((phase - start) / (end - start)).coerceIn(0f, 1f)
        return fraction * fraction * (3f - 2f * fraction)
    }

    fun capsuleTabsAlpha(phase: Float): Float = 1f - easeBetween(0.06f, 0.57f, phase)

    fun capsuleRowsAlpha(phase: Float): Float = easeBetween(0.24f, 0.88f, phase)

    fun capsuleRowReveal(phase: Float, index: Int, count: Int): Float {
        val stagger = (count - 1 - index).coerceAtLeast(0) * 0.06f
        return easeBetween(0.22f + stagger, 0.86f + stagger, phase)
    }

    fun cornerRadiusPx(sourceRadiusPx: Float, targetRadiusPx: Float, growthProgress: Float): Float =
        lerp(sourceRadiusPx, targetRadiusPx, growthProgress.coerceIn(0f, 1f + MaxOvershoot))

    fun contentProgress(growthProgress: Float): Float =
        ((growthProgress - ContentRevealStart) / (0.85f - ContentRevealStart)).coerceIn(0f, 1f)

    fun sourceAlpha(progress: Float): Float = (1f - growthProgress(progress) / 0.3f).coerceIn(0f, 1f)

    fun windowToHost(bounds: Rect, hostOrigin: Offset): Rect = bounds.translate(-hostOrigin)

    fun itemRevealProgress(contentProgress: Float, index: Int, count: Int): Float {
        if (count <= 1) return contentProgress
        val start = ItemRevealSpread * index / (count - 1).toFloat()
        return ((contentProgress - start) / (1f - ItemRevealSpread)).coerceIn(0f, 1f)
    }

    /** Distance a row still has to travel along the growth axis before settling. */
    fun itemTravelPx(reveal: Float): Float = (1f - reveal.coerceIn(0f, 1f)) * ItemTravelDp

    /** Text stays at its final scale throughout the reveal. */
    fun itemScale(reveal: Float): Float = lerp(ItemStartScale, 1f, reveal.coerceIn(0f, 1f))

    /** The whole content group un-blurs as it surfaces. */
    fun contentBlurDp(contentProgress: Float): Float =
        (1f - contentProgress.coerceIn(0f, 1f)) * ContentBlurDp
}

@Stable
class LiquidGlassMenuHostState {
    var activeMenu by mutableStateOf<LiquidGlassMenuSpec?>(null)
        private set
    internal var displayedMenu by mutableStateOf<LiquidGlassMenuSpec?>(null)
    internal var drawingSourceId by mutableStateOf<Any?>(null)
    internal var measured by mutableStateOf(false)
    internal var expandedSubmenuIndex by mutableIntStateOf(-1)
        private set
    /** How the currently closing menu leaves; read when its close starts. */
    internal var closeStyle by mutableStateOf(LiquidMenuCloseStyle.ReturnToSource)
        private set
    private val anchors = mutableMapOf<Any, LiquidGlassMenuAnchor>()

    internal fun register(anchor: LiquidGlassMenuAnchor) { anchors[anchor.id] = anchor }

    internal fun unregister(anchor: LiquidGlassMenuAnchor) {
        if (anchors[anchor.id] !== anchor) return
        anchors.remove(anchor.id)
        if (activeMenu?.sourceId == anchor.id) dismiss()
        if (displayedMenu?.sourceId == anchor.id) {
            displayedMenu = null
            drawingSourceId = null
        }
    }

    internal fun source(spec: LiquidGlassMenuSpec): LiquidGlassMenuAnchor? = anchors[spec.sourceId]
    internal fun ownsDrawing(id: Any): Boolean = drawingSourceId == id
    // Hide the source only after the overlay has taken ownership of its recorded layer.
    // Keeping the real control visible during the handoff prevents a one-frame flash when
    // a liquid menu is opened. Normal menus intentionally keep the source visible throughout.
    internal fun hidesSource(id: Any): Boolean = ownsDrawing(id) && displayedMenu?.keepAnchorVisible != true

    internal fun sameSource(first: LiquidGlassMenuSpec?, second: LiquidGlassMenuSpec): Boolean =
        if (first?.sourceId != null || second.sourceId != null) first?.sourceId == second.sourceId
        else LiquidGlassMenuMorph.sameAnchor(first?.anchorBounds, second.anchorBounds)

    private fun resolve(spec: LiquidGlassMenuSpec): LiquidGlassMenuSpec {
        if (spec.sourceId != null) return spec
        val anchor = anchors.values.firstOrNull {
            LiquidGlassMenuMorph.sameAnchor(it.rootBounds, spec.anchorBounds)
        }
        return if (anchor == null) spec else spec.copy(sourceId = anchor.id)
    }

    fun show(spec: LiquidGlassMenuSpec) {
        val previous = activeMenu
        closeStyle = LiquidMenuCloseStyle.ReturnToSource
        activeMenu = resolve(spec)
        if (previous !== spec) expandedSubmenuIndex = -1
        if (previous !== spec) previous?.onDismiss?.invoke()
    }

    fun dismiss(style: LiquidMenuCloseStyle = LiquidMenuCloseStyle.ReturnToSource) {
        val previous = activeMenu
        if (previous != null) closeStyle = style
        activeMenu = null
        previous?.onDismiss?.invoke()
    }

    fun isActive(spec: LiquidGlassMenuSpec): Boolean = sameSource(activeMenu, resolve(spec))

    fun toggle(spec: LiquidGlassMenuSpec) {
        if (isActive(spec)) dismiss() else show(spec)
    }

    fun back() {
        if (activeMenu != null && expandedSubmenuIndex >= 0) expandedSubmenuIndex = -1
        else dismiss()
    }

    internal fun toggleSubmenu(spec: LiquidGlassMenuSpec, index: Int) {
        if (!isActive(spec)) return
        expandedSubmenuIndex = if (expandedSubmenuIndex == index) -1 else index
    }

    internal fun select(spec: LiquidGlassMenuSpec, action: () -> Unit): Boolean {
        if (!isActive(spec)) return false
        dismiss()
        action()
        return true
    }
}

val LocalLiquidGlassMenuHost = staticCompositionLocalOf<LiquidGlassMenuHostState?> { null }

private val MenuItemRowHeight = 44.dp
private val TabShortcutRowHeight = 52.dp
private val MenuContentPadding = 8.dp
private val MenuScreenMargin = 12.dp
private val WideSourceMenuMaxWidth = 220.dp
private val MenuAnchorGap = 6.dp
private val MenuItemCornerRadius = 12.dp
private const val ReducedMotionFadeMillis = 100
private const val PanelScrimAlpha = 0.24f

/**
 * Back handling for the menu overlay.
 *
 * [OnBackPressedDispatcher] only reaches the most recently added enabled callback, and this host
 * wraps the page it overlays: every page level handler (navigation, folder/edit modes, bottom
 * sheets) registers after it, so a plain back handler would lose to them and the page would go
 * back while the menu stays on screen. Re-adding the callback whenever a menu opens puts it back
 * on top of the queue, so back always closes the open menu first and everything opened on top of
 * the menu still wins.
 */
@Composable
private fun MenuOverlayBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val currentOnBack by rememberUpdatedState(onBack)
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(dispatcher, lifecycleOwner, enabled) {
        if (dispatcher == null || !enabled) return@DisposableEffect onDispose { }
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                currentOnBack()
            }
        }
        dispatcher.addCallback(lifecycleOwner, callback)
        onDispose { callback.remove() }
    }
}

@Composable
fun LiquidGlassMenuHost(
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
    content: @Composable BoxScope.() -> Unit
) {
    val hostState = remember { LiquidGlassMenuHostState() }
    val motionEnabled = LocalMotionEnabled.current
    val liquidTheme = LocalAppTheme.current == "liquid_glass" && LocalLiquidGlassCapability.current.supported
    val menuStyle = LocalMenuAnimationStyle.current
    val currentMenuStyle by rememberUpdatedState(menuStyle)
    // Finish an outgoing menu with its original renderer when selecting a new style.
    var displayedStyle by remember { mutableStateOf(menuStyle) }
    val progress = remember { Animatable(0f, LiquidGlassMenuMorph.ProgressVisibilityThreshold) }
    // Animatable clears velocity when its coroutine is cancelled; retain the last frame
    // separately so a new open/close target can continue the interrupted spring.
    var animationVelocity by remember { mutableFloatStateOf(0f) }
    // 0 follows the opening path, 1 the closing one; crossing quickly keeps a reversal seamless.
    val closeMix = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    val activeMenu = hostState.activeMenu
    // Menus need the visible page (covers, text and controls), not only Lumi's artwork.
    // Keep this capture private: descendants retain their existing backdrop and cannot
    // sample themselves. The menu overlay is a sibling, outside the recorded content.
    val pageBackdrop = rememberLayerBackdrop()
    val backgroundBackdrop = backdrop ?: LocalLumiBackgroundBackdrop.current
    val menuBackdrop = if (backgroundBackdrop != null) {
        rememberCombinedBackdrop(backgroundBackdrop, pageBackdrop)
    } else pageBackdrop
    // Only glass menus refract the page; solid ones never need the capture.
    val capturePage = liquidTheme && listOfNotNull(activeMenu, hostState.displayedMenu).any { !it.forceSolid }
    var hostWindowBounds by remember { mutableStateOf(Rect.Zero) }
    var hostRootOrigin by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(activeMenu, motionEnabled, liquidTheme) {
        fun motionFor(menu: LiquidGlassMenuSpec): LiquidGlassMenuMotion = when {
            menu.fadeOnlyPanel -> LiquidMenuGeometry.LegacyMotion
            displayedStyle == MenuAnimationStyle.LIQUID && menu.motion == LiquidGlassMenuMotion.Default -> LiquidMenuGeometry.Motion
            menu.sourceId == null -> LiquidGlassMenuMotion.Legacy
            else -> menu.motion
        }
        suspend fun animateCapsuleTo(target: Float, durationMillis: Int, easing: Easing) {
            val start = progress.value
            if (start == target) return
            val duration = durationMillis * abs(target - start)
            var elapsed = 0f
            var last = withFrameNanos { it }
            while (elapsed < duration) {
                val frame = withFrameNanos { it }
                // Keep the intervening shapes visible when rendering misses a frame.
                elapsed += ((frame - last) / 1_000_000f).coerceIn(0f, 26f)
                last = frame
                progress.snapTo(lerp(start, target, easing.transform((elapsed / duration).coerceAtMost(1f))))
            }
        }
        suspend fun closeDisplayed() {
            val closing = hostState.displayedMenu ?: return
            val motion = motionFor(closing)
            val style = hostState.closeStyle
            if (closing.fadeOnlyPanel && !motionEnabled) {
                fade.animateTo(0f, tween(if (motionEnabled) 190 else ReducedMotionFadeMillis, easing = FastOutSlowInEasing))
            } else if (motionEnabled && closing.fadeOnlyPanel) {
                progress.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
                animationVelocity = 0f
            } else if (motionEnabled && displayedStyle == MenuAnimationStyle.NORMAL) {
                fade.animateTo(0f, tween(140, easing = FastOutSlowInEasing))
            } else if (motionEnabled && closing.matchAnchorCapsule) {
                animateCapsuleTo(0f, 320, CubicBezierEasing(.29f, .05f, .53f, 1f))
            } else if (motionEnabled) {
                coroutineScope {
                    // From the settled panel both paths coincide, so switch at once.
                    if (progress.value >= 0.97f) closeMix.snapTo(1f)
                    else launch { closeMix.animateTo(1f, tween(LiquidMenuGeometry.CloseMixMillis)) }
                    if (style == LiquidMenuCloseStyle.Vanish) {
                        progress.animateTo(0f, tween(LiquidMenuGeometry.VanishMillis, easing = FastOutSlowInEasing))
                    } else {
                        progress.animateTo(0f, motion.closeSpec(), animationVelocity + motion.closeInitialVelocity) {
                            animationVelocity = velocity
                        }
                    }
                }
                animationVelocity = 0f
            } else {
                fade.animateTo(0f, tween(ReducedMotionFadeMillis))
            }
            // Let a vanishing menu's owner drop the trigger before it is released and redrawn.
            if (style == LiquidMenuCloseStyle.Vanish) closing.onVanished?.invoke()
            hostState.displayedMenu = null
            hostState.drawingSourceId = null
        }
        val requested = activeMenu
        if (requested == null) {
            closeDisplayed()
            return@LaunchedEffect
        }
        val requestedStyle = if (requested.matchAnchorCapsule) MenuAnimationStyle.LIQUID else currentMenuStyle
        val current = hostState.displayedMenu
        val resume = hostState.sameSource(current, requested) && current != null &&
            displayedStyle == requestedStyle
        if (!resume) {
            closeDisplayed()
            displayedStyle = requestedStyle
            progress.snapTo(0f)
            closeMix.snapTo(0f)
            animationVelocity = 0f
            fade.snapTo(0f)
            hostState.measured = false
        }
        hostState.displayedMenu = requested
        snapshotFlow { hostState.measured }.first { it }
        if (hostState.displayedMenu !== requested) return@LaunchedEffect
        if (requested.fadeOnlyPanel && !motionEnabled) {
            hostState.drawingSourceId = null
            progress.snapTo(1f)
            animationVelocity = 0f
            fade.animateTo(1f, tween(ReducedMotionFadeMillis, easing = FastOutSlowInEasing))
        } else if (motionEnabled && requested.fadeOnlyPanel) {
            hostState.source(requested)?.takeIf { it.recorded }?.let {
                hostState.drawingSourceId = it.id
            }
            fade.snapTo(1f)
            animationVelocity = 0f
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
            animationVelocity = 0f
        } else if (motionEnabled && displayedStyle == MenuAnimationStyle.NORMAL) {
            hostState.drawingSourceId = null
            progress.snapTo(1f)
            animationVelocity = 0f
            fade.animateTo(1f, tween(190, easing = FastOutSlowInEasing))
        } else if (motionEnabled && requested.matchAnchorCapsule) {
            val source = hostState.source(requested)
            withFrameNanos { }
            if (source?.recorded == false) withFrameNanos { }
            if (source?.recorded == true) hostState.drawingSourceId = source.id
            fade.snapTo(1f)
            animateCapsuleTo(1f, 435, CubicBezierEasing(.24f, .28f, .31f, 1f))
        } else if (motionEnabled) {
            hostState.source(requested)?.takeIf { it.recorded }?.let {
                hostState.drawingSourceId = it.id
            }
            fade.snapTo(1f)
            val motion = motionFor(requested)
            coroutineScope {
                if (progress.value <= 0.02f) closeMix.snapTo(0f)
                else launch { closeMix.animateTo(0f, tween(LiquidMenuGeometry.CloseMixMillis)) }
                progress.animateTo(1f, motion.openSpec(), animationVelocity + motion.openInitialVelocity) {
                    animationVelocity = velocity
                }
            }
            animationVelocity = 0f
        } else {
            hostState.drawingSourceId = null
            progress.snapTo(1f)
            animationVelocity = 0f
            fade.animateTo(1f, tween(ReducedMotionFadeMillis))
        }
    }

    MenuOverlayBackHandler(enabled = hostState.displayedMenu != null || activeMenu != null) {
        hostState.back()
    }
    DisposableEffect(hostState) { onDispose { hostState.dismiss() } }

    ProvideLiquidGlassBackdrop(backdrop) {
        CompositionLocalProvider(LocalLiquidGlassMenuHost provides hostState) {
            BoxWithConstraints(
                modifier = modifier.onGloballyPositioned {
                    hostWindowBounds = it.boundsInWindow()
                    hostRootOrigin = it.boundsInRoot().topLeft
                }
            ) {
                Box(
                    Modifier.fillMaxSize().then(if (capturePage) Modifier.layerBackdrop(pageBackdrop) else Modifier),
                    content = content
                )
                val menu = hostState.displayedMenu
                if (menu != null) {
                    val density = LocalDensity.current
                    val view = LocalView.current
                    val insets = WindowInsets.safeDrawing
                    val safeTop = (insets.getTop(density) - hostWindowBounds.top).coerceAtLeast(0f)
                    val safeBottom = (insets.getBottom(density) - (view.height - hostWindowBounds.bottom)).coerceAtLeast(0f)
                    val source = hostState.source(menu)
                    val sourceRect = source?.let {
                        LiquidGlassMenuMorph.windowToHost(it.windowBounds, hostWindowBounds.topLeft)
                    } ?: menu.anchorBounds.translate(-hostRootOrigin)
                    val passThrough = menu.passThroughBounds?.invoke()?.let {
                        LiquidGlassMenuMorph.windowToHost(it, hostWindowBounds.topLeft)
                    }
                    val hostWidthPx = with(density) { maxWidth.toPx() }
                    val hostHeightPx = with(density) { maxHeight.toPx() }
                    Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                        MenuDismissLayer(
                            widthPx = hostWidthPx,
                            heightPx = hostHeightPx,
                            passThrough = passThrough,
                            scrimAlpha = if (menu.fadeOnlyPanel) {
                                {
                                    val shown = if (motionEnabled) LiquidGlassMenuMorph.containerAlpha(progress.value) else fade.value
                                    PanelScrimAlpha * shown
                                }
                            } else null,
                            onDismiss = { position ->
                                if (menu.keepTriggerInteractive && hostState.activeMenu == null && sourceRect.contains(position)) {
                                    hostState.show(menu)
                                } else hostState.dismiss(menu.outsideDismissStyle)
                            }
                        )
                        key(menu.sourceId ?: menu.anchorBounds, displayedStyle) {
                            AnchoredLiquidGlassMenu(
                                spec = menu,
                                hostState = hostState,
                                progress = progress,
                                closeMix = closeMix,
                                fade = fade,
                                source = source,
                                sourceRect = sourceRect,
                                hostWidthPx = hostWidthPx,
                                hostHeightPx = hostHeightPx,
                                safeTop = safeTop,
                                safeBottom = safeBottom,
                                motionEnabled = motionEnabled,
                                menuStyle = displayedStyle,
                                backdrop = menuBackdrop,
                                protectedBounds = passThrough
                            )
                        }
                        if (source?.kind == LiquidGlassMenuAnchorKind.Standalone && menu.keepTriggerInteractive) {
                            // Keep the trigger's end icon as a toggle without covering the
                            // first option's label when the source is a wide text selector.
                            val hitWidth = min(sourceRect.width, sourceRect.height)
                            val hitLeft = if (LocalLayoutDirection.current == LayoutDirection.Ltr) {
                                sourceRect.right - hitWidth
                            } else sourceRect.left
                            Box(
                                Modifier.absoluteOffset {
                                    IntOffset(hitLeft.roundToInt(), sourceRect.top.roundToInt())
                                }.size(
                                    with(density) { hitWidth.toDp() },
                                    with(density) { sourceRect.height.toDp() }
                                ).pointerInput(menu.sourceId) {
                                    detectTapGestures { hostState.toggle(menu) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuDismissLayer(
    widthPx: Float,
    heightPx: Float,
    passThrough: Rect?,
    /** Dims the page behind bottom panels; read while drawing. Null draws nothing. */
    scrimAlpha: (() -> Float)?,
    onDismiss: (Offset) -> Unit
) {
    val density = LocalDensity.current
    val hole = passThrough?.intersect(Rect(0f, 0f, widthPx, heightPx))
    val regions = if (hole == null || hole.isEmpty) listOf(Rect(0f, 0f, widthPx, heightPx)) else listOf(
        Rect(0f, 0f, widthPx, hole.top),
        Rect(0f, hole.bottom, widthPx, heightPx),
        Rect(0f, hole.top, hole.left, hole.bottom),
        Rect(hole.right, hole.top, widthPx, hole.bottom)
    )
    regions.filterNot { it.isEmpty }.forEach { rect ->
        Box(
            Modifier.absoluteOffset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
                .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
                .then(if (scrimAlpha == null) Modifier else Modifier.drawBehind {
                    val alpha = scrimAlpha()
                    if (alpha > 0f) drawRect(Color.Black, alpha = alpha)
                })
                .pointerInput(onDismiss) { detectTapGestures { onDismiss(it + rect.topLeft) } }
        )
    }
}

@Composable
private fun LiquidGlassMenuRow(
    item: LiquidGlassMenuItem,
    enabled: Boolean,
    isLiquidGlass: Boolean,
    hasSelection: Boolean,
    hasIcons: Boolean,
    expanded: Boolean,
    motionEnabled: Boolean,
    textColor: Color,
    modifier: Modifier = Modifier,
    tabShortcut: Boolean = false,
    onClick: () -> Unit
) {
    val itemSelected = item.isSelected()
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val discovery = item.newFeature?.let { discovery() }
    val itemColor = when {
        item.destructive -> AppColors.Destructive
        !isLiquidGlass && itemSelected -> AppColors.Accent
        else -> textColor
    }.copy(alpha = if (item.enabled) 1f else 0.38f)
    Row(
        modifier.fillMaxWidth().heightIn(min = if (tabShortcut) TabShortcutRowHeight else MenuItemRowHeight)
            .then(if (hasSelection) Modifier.semantics { selected = itemSelected } else Modifier)
            .clip(if (tabShortcut) CircleShape else AppRoundedCornerShape(MenuItemCornerRadius))
            .drawBehind {
                if (expanded || (tabShortcut && pressed)) {
                    drawRect(textColor.copy(alpha = if (tabShortcut) 0.085f else 0.10f))
                }
            }
            .clickable(
                enabled = enabled && item.enabled,
                indication = null,
                interactionSource = interactions,
                onClick = {
                    item.newFeature?.let { discovery?.read(it) }
                    onClick()
                }
            )
            .padding(horizontal = if (tabShortcut) 16.dp else 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasSelection) {
            Box(Modifier.width(18.dp), contentAlignment = Alignment.CenterStart) {
                if (itemSelected) Icon(AppIcons.Check, null, tint = itemColor, modifier = Modifier.size(12.dp))
            }
        }
        item.icon?.let {
            Icon(it, null, tint = itemColor, modifier = Modifier.size(if (tabShortcut) 24.dp else 16.dp))
            Spacer(Modifier.width(if (tabShortcut) 12.dp else 6.dp))
        }
        if (hasIcons && item.icon == null) Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.label, color = itemColor,
                fontSize = when {
                    tabShortcut -> 17.sp
                    LocalUseMaterial3Theme.current -> 13.sp
                    else -> AppType.BodySmall
                },
                fontWeight = if (tabShortcut) FontWeight.Medium else null,
                lineHeight = if (tabShortcut) 24.sp else 20.sp,
                textAlign = if (!isLiquidGlass && item.icon == null) androidx.compose.ui.text.style.TextAlign.Center
                    else androidx.compose.ui.text.style.TextAlign.Start
            )
            item.subtitle?.let {
                Text(it, color = itemColor.copy(alpha = itemColor.alpha * 0.70f),
                    fontSize = AppType.Caption2, lineHeight = 16.sp)
            }
        }
        item.newFeature?.let { FeatureMark(it, Modifier.padding(end = 4.dp)) }
        if (item.submenuItems.isNotEmpty()) {
            Icon(
                directionalIcon(AppIcons.CaretRight, AppIcons.CaretLeft), null,
                tint = itemColor.copy(alpha = 0.7f),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

/**
 * Places its single child on the current morph bounds. Size and position are resolved during
 * layout, so the morph re-measures this subtree instead of recomposing it. The layout itself has
 * no pointer input; taps outside the child still reach the dismiss layer underneath.
 */
@Composable
private fun MenuMorphLayout(geometry: MenuMorphGeometry, content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val bounds = geometry.current().bounds
        val width = constraints.constrainWidth(bounds.width.roundToInt().coerceAtLeast(1))
        val height = constraints.constrainHeight(bounds.height.roundToInt().coerceAtLeast(1))
        val menu = measurables.single().measure(Constraints.fixed(width, height))
        layout(constraints.maxWidth, constraints.maxHeight) {
            menu.place(bounds.left.roundToInt(), bounds.top.roundToInt())
        }
    }
}

/**
 * Menu surface for everything except the refracting glass droplet. The categories panel is
 * solid even in the glass theme, and its shadow and clip follow the morph from a layer block.
 * The shared surface resolves the outline and extra blur in its drawing modifiers.
 */
@Composable
private fun MenuFallbackSurface(
    shape: () -> Shape,
    blurBoost: () -> Dp,
    color: Color,
    backdrop: Backdrop?,
    isDark: Boolean,
    isLiquidGlass: Boolean,
    forceSolid: Boolean,
    matchAnchorCapsule: Boolean,
    modifier: Modifier
) {
    if (forceSolid && LocalAppTheme.current == "liquid_glass") {
        Box(
            modifier
                .graphicsLayer {
                    this.shape = shape()
                    clip = true
                    shadowElevation = 8.dp.toPx()
                }
                .background(color)
        )
        return
    }
    val frameShape = remember(shape) { DrawTimeShape(shape) }
    val outlineColor = AppColors.TextPrimary.copy(alpha = if (isDark) 0.14f else 0.08f)
    val shadow = when {
        matchAnchorCapsule -> Modifier.softNavigationShadow(shape, isDark)
        isLiquidGlass -> Modifier
        else -> Modifier.graphicsLayer {
            this.shape = shape()
            shadowElevation = 8.dp.toPx()
        }
    }
    LiquidGlassSurface(
        shape = frameShape,
        shapeProvider = shape,
        fallbackColor = color,
        modifier = modifier,
        backdrop = backdrop,
        contentScrimColor = color.copy(alpha = if (isDark) 0.68f else 0.62f),
        forceFallback = forceSolid,
        blurBoostProvider = blurBoost,
        fallbackBlurRadius = com.huangder.lumibooks.ui.theme.AppPresentation.OverlayFallbackBlur,
        decorationModifier = if (isLiquidGlass) shadow else shadow.drawWithContent {
            drawContent()
            // Resolve the live outline while drawing so the hairline follows the
            // liquid morph as well as the settled primary and secondary cards.
            drawOutline(
                outline = shape().createOutline(size, layoutDirection, this),
                color = outlineColor,
                style = Stroke(1.dp.toPx())
            )
        },
        role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Overlay
    ) {}
}

/**
 * The anchored menu at one value of the morph phase. Every layout, layer and draw block of a
 * frame reads the same instance, so the (possibly warped) outline is built once per frame.
 */
internal class MenuMorphSnapshot(
    val phase: Float,
    val growth: Float,
    val bounds: Rect,
    val cornerRadius: Float,
    /** Droplet outline, or null while the container morphs as a rounded rectangle. */
    val droplet: LiquidMenuFrame?,
    val shape: Shape,
    /** How far the menu content has surfaced, 0..1. */
    val reveal: Float,
    /** Opacity of the trigger's recorded layer while the menu takes over from it. */
    val handoff: Float,
    /** Smear of the trigger squeezed into the droplet, 0..1. */
    val smear: Float = 0f,
    /** The staged droplet path; false for the legacy panel and submenu morphs. */
    val staged: Boolean = false
) {
    /** What the glass optics refract: the droplet, or a settled panel of the same bounds. */
    val opticsFrame: LiquidMenuFrame = droplet ?: LiquidMenuFrame(bounds, cornerRadius, 0f, 0f, 0f, 0f)

    /** Whole-container opacity of a vanishing droplet. */
    val alpha: Float get() = droplet?.alpha ?: 1f

    /** Strength of the press wash at the start of the opening. */
    val highlight: Float get() = droplet?.highlight ?: 0f
}

/**
 * Turns the animated phase into [MenuMorphSnapshot]s for one fixed set of inputs. A new instance
 * is remembered only when the anchor, measured target or presentation changes, never per frame.
 * [current] reads the animation, so call it from the layout or draw scope that should follow it.
 */
private class MenuMorphGeometry(
    private val progress: Animatable<Float, AnimationVector1D>,
    /** 0 = opening path, 1 = closing path; see [LiquidMenuGeometry.frame]. */
    private val closeMix: () -> Float,
    private val closeStyle: () -> LiquidMenuCloseStyle,
    /** Bottom panels and cascading submenus keep the pre-droplet morph. */
    private val legacy: Boolean,
    private val source: () -> Rect,
    private val target: () -> Rect,
    private val sourceRadius: Float,
    private val targetRadius: Float,
    /** False renders the settled menu; fades are handled by the caller. */
    private val animated: Boolean,
    private val motionEnabled: Boolean,
    private val continuous: Boolean,
    private val droplet: Boolean,
    private val panel: Boolean,
    private val continuousCorners: Boolean,
    private val matchAnchorCapsule: Boolean,
    private val density: Density
) {
    private var latest: MenuMorphSnapshot? = null
    private var latestSource: Rect? = null
    private var latestTarget: Rect? = null
    private var latestMix = -1f
    private var latestStyle: LiquidMenuCloseStyle? = null

    fun current(): MenuMorphSnapshot {
        val phase = if (animated) progress.value else 1f
        val source = source()
        val target = target()
        val mix = if (animated && !legacy) closeMix() else 0f
        val style = closeStyle()
        latest?.takeIf {
            it.phase == phase && latestSource == source && latestTarget == target &&
                latestMix == mix && latestStyle == style
        }?.let { return it }
        latestSource = source
        latestTarget = target
        latestMix = mix
        latestStyle = style
        return resolve(phase, source, target, mix, style).also { latest = it }
    }

    private fun resolve(
        phase: Float,
        source: Rect,
        target: Rect,
        mix: Float,
        style: LiquidMenuCloseStyle
    ): MenuMorphSnapshot {
        val growth = LiquidGlassMenuMorph.growthProgress(phase, continuous)
        val staged = droplet && !legacy
        val capsuleBounds = if (matchAnchorCapsule) LiquidGlassMenuMorph.capsuleBounds(source, target, phase) else null
        val dropletFrame = when {
            !droplet || matchAnchorCapsule -> null
            legacy -> LiquidMenuGeometry.legacyFrame(source, target, phase, sourceRadius, targetRadius)
            else -> LiquidMenuGeometry.frame(source, target, phase, sourceRadius, targetRadius, style, mix)
        }
        val bounds = when {
            !animated -> target
            capsuleBounds != null -> capsuleBounds
            dropletFrame != null -> dropletFrame.bounds
            else -> LiquidGlassMenuMorph.morphRect(source, target, phase, continuous)
        }
        val cornerRadius = LiquidGlassMenuMorph.cornerRadiusPx(sourceRadius, targetRadius, growth)
            .coerceIn(0f, bounds.minDimension.coerceAtLeast(0f) / 2f)
        val shape = when {
            panel -> panelShape(growth)
            dropletFrame != null -> LiquidMenuShape(dropletFrame, continuousCorners)
            else -> AppShapes.rounded(cornerRadius, continuousCorners)
        }
        val reveal = when {
            matchAnchorCapsule -> 1f
            staged -> LiquidMenuGeometry.contentAlpha(phase, mix)
            droplet -> LiquidMenuGeometry.legacyContentAlpha(phase)
            continuous -> LiquidGlassMenuMorph.contentProgress(growth)
            else -> ((growth - 0.68f) / 0.32f).coerceIn(0f, 1f)
        }
        val handoff = when {
            matchAnchorCapsule -> LiquidGlassMenuMorph.capsuleTabsAlpha(phase)
            staged -> LiquidMenuGeometry.squeezedSourceAlpha(phase, style, mix)
            droplet -> LiquidMenuGeometry.legacySourceAlpha(phase)
            else -> LiquidGlassMenuMorph.sourceAlpha(phase)
        }
        val smear = when {
            matchAnchorCapsule -> (4f * handoff * (1f - handoff))
            !staged -> 0f
            style == LiquidMenuCloseStyle.Vanish -> LiquidMenuGeometry.sourceSmear(phase) * (1f - mix)
            else -> LiquidMenuGeometry.sourceSmear(phase)
        }
        return MenuMorphSnapshot(
            phase, growth, bounds, cornerRadius, dropletFrame, shape, reveal, handoff,
            smear = smear, staged = staged && !matchAnchorCapsule
        )
    }

    /** The bottom panel keeps a sheet's square bottom edge; its top corners morph like a menu. */
    private fun panelShape(growth: Float): Shape {
        if (!motionEnabled) return AppShapes.rounded(24.dp, 24.dp, 0.dp, 0.dp, continuousCorners)
        val top = with(density) { LiquidGlassMenuMorph.cornerRadiusPx(sourceRadius, targetRadius, growth).toDp() }
        val bottom = with(density) { lerp(sourceRadius, 0f, growth.coerceIn(0f, 1f)).toDp() }
        return AppShapes.rounded(top, top, bottom, bottom, continuousCorners)
    }
}
@Composable
private fun AnchoredLiquidGlassMenu(
    spec: LiquidGlassMenuSpec,
    hostState: LiquidGlassMenuHostState,
    progress: Animatable<Float, AnimationVector1D>,
    closeMix: Animatable<Float, AnimationVector1D>? = null,
    fade: Animatable<Float, AnimationVector1D>,
    source: LiquidGlassMenuAnchor?,
    sourceRect: Rect,
    hostWidthPx: Float,
    hostHeightPx: Float,
    safeTop: Float,
    safeBottom: Float,
    motionEnabled: Boolean,
    menuStyle: MenuAnimationStyle,
    backdrop: Backdrop?,
    protectedBounds: Rect? = null,
    isSubmenu: Boolean = false,
    liveSource: (() -> Rect)? = null,
    placeSubmenu: ((Float, Float) -> Rect)? = null,
    acceptInput: Boolean = true,
    returningWithParent: Boolean = false
) {
    val density = LocalDensity.current
    val isDark = LocalIsDarkTheme.current
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !spec.forceSolid
    // A secondary pane always opens/closes as an ordinary card. Only a whole-stack
    // dismissal borrows the primary menu's liquid return.
    val normalMotion = !spec.fadeOnlyPanel &&
        (menuStyle == MenuAnimationStyle.NORMAL || (isSubmenu && !returningWithParent))
    val fadeOnlyPanel = spec.fadeOnlyPanel
    val glassSurface = isLiquidGlass && LocalLiquidGlassCapability.current.supported
    // The categories sheet keeps its solid surface, but still uses the same
    // anchor handoff and liquid geometry as the glass menus. Menus without a recorded
    // trigger still grow from their anchor rectangle as a droplet.
    val droplet = !normalMotion && (source != null || isSubmenu || !spec.fadeOnlyPanel)
    val legacyDroplet = fadeOnlyPanel || isSubmenu
    val layoutDirection = LocalLayoutDirection.current
    val continuous = source != null || isSubmenu
    val embedded = source?.kind == LiquidGlassMenuAnchorKind.Embedded
    // The spring shapes the container only for the animated styles; the rest render settled.
    val animated = motionEnabled && !normalMotion
    val margin = with(density) { MenuScreenMargin.toPx() }
    val gap = with(density) { MenuAnchorGap.toPx() }
    val availableHeight = (hostHeightPx - safeTop - safeBottom - margin * 2f).coerceAtLeast(1f)
    // A menu grown from a wide capsule or field stays a compact card instead of spanning the
    // whole control, as in the reference.
    val wideSource = !isSubmenu && !spec.fadeOnlyPanel && sourceRect.width > sourceRect.height * 2.5f
    val desiredWidthPx = if (spec.matchAnchorCapsule) sourceRect.width else with(density) {
        spec.width.toPx().let { if (wideSource) min(it, WideSourceMenuMaxWidth.toPx()) else it }
    }
    val widthPx = desiredWidthPx.coerceIn(1f, (hostWidthPx - 2f * margin).coerceAtLeast(1f))
    val menuWidth = with(density) { widthPx.toDp() }
    val aboveHeight = (sourceRect.top - safeTop - margin - gap).coerceAtLeast(1f)
    val belowHeight = (hostHeightPx - safeBottom - sourceRect.bottom - margin - gap).coerceAtLeast(1f)
    val panelHeightPx = hostHeightPx * 0.85f
    val protectedHeight = protectedBounds?.let {
        if (sourceRect.center.y < it.center.y) it.top - safeTop - margin - gap
        else hostHeightPx - safeBottom - it.bottom - margin - gap
    }?.coerceAtLeast(MenuItemRowHeight.value * density.density)
    val maxHeightPx = if (isSubmenu) min(availableHeight, protectedHeight ?: availableHeight)
    else if (fadeOnlyPanel) panelHeightPx else if (embedded || normalMotion) {
        if (spec.preferAbove) aboveHeight else maxOf(aboveHeight, belowHeight)
    } else availableHeight
    // When rows overflow, stop the viewport halfway through a row: the half-visible row
    // (plus the edge fade) tells the user the menu scrolls without an explicit hint.
    val overflowsRowCap = spec.content == null && spec.items.size > spec.maxVisibleItems.coerceAtLeast(1)
    val rowCapPx = with(density) {
        val rows = spec.maxVisibleItems.coerceAtLeast(1).toFloat().let { if (overflowsRowCap) it - 0.5f else it }
        val rowHeight = if (spec.matchAnchorCapsule) TabShortcutRowHeight else MenuItemRowHeight
        (rowHeight * rows * density.fontScale.coerceAtLeast(1f) +
            MenuContentPadding * (if (overflowsRowCap) 1 else 2)).toPx()
    }
    val maxContentHeight = with(density) { (if (fadeOnlyPanel) maxHeightPx else min(maxHeightPx, rowCapPx)).toDp() }
    var measuredHeightPx by remember { mutableStateOf(0f) }
    val targetRect = if (fadeOnlyPanel) Rect(
        0f,
        hostHeightPx - panelHeightPx,
        hostWidthPx,
        hostHeightPx
    ) else LiquidGlassMenuMorph.targetRect(
        anchor = sourceRect.translate(Offset(0f, -safeTop)),
        widthPx = widthPx,
        heightPx = measuredHeightPx.coerceAtLeast(1f),
        hostWidthPx = hostWidthPx,
        hostHeightPx = hostHeightPx - safeTop - safeBottom,
        marginPx = margin,
        gapPx = gap,
        alignEnd = spec.alignEnd == (layoutDirection == LayoutDirection.Ltr),
        overlapAnchor = continuous && !embedded && !normalMotion,
        preferAbove = spec.preferAbove
    ).translate(Offset(0f, safeTop))
    val sourceRadius = with(density) { (spec.anchorCornerRadius ?: source?.cornerRadius)?.toPx() }
        ?: LiquidGlassMenuMorph.capsuleCornerRadiusPx(sourceRect)
    val targetRadius = if (spec.matchAnchorCapsule) sourceRadius else LiquidGlassMenuMorph.TargetCornerRadiusDp * density.density
    val continuousCorners = !spec.matchAnchorCapsule && AppShapes.usesContinuousCorners(LocalAppTheme.current)
    val sourceProvider = liveSource ?: remember(sourceRect) { { sourceRect } }
    val targetProvider = if (placeSubmenu != null) remember(placeSubmenu, widthPx, measuredHeightPx) {
        { placeSubmenu(widthPx, measuredHeightPx.coerceAtLeast(1f)) }
    } else remember(targetRect) { { targetRect } }
    val geometry = remember(
        progress, closeMix, sourceProvider, targetProvider, sourceRadius, targetRadius, animated,
        motionEnabled, continuous, droplet, legacyDroplet, fadeOnlyPanel, continuousCorners, spec.matchAnchorCapsule, density
    ) {
        MenuMorphGeometry(
            progress = progress,
            closeMix = { closeMix?.value ?: 0f },
            closeStyle = { hostState.closeStyle },
            legacy = legacyDroplet,
            source = sourceProvider, target = targetProvider,
            sourceRadius = sourceRadius, targetRadius = targetRadius,
            animated = animated, motionEnabled = motionEnabled, continuous = continuous,
            droplet = droplet, panel = fadeOnlyPanel, continuousCorners = continuousCorners,
            matchAnchorCapsule = spec.matchAnchorCapsule, density = density
        )
    }
    val childReturnProgress = remember { Animatable(1f) }
    var childReturning by remember { mutableStateOf(false) }
    val childFade = remember { Animatable(0f) }
    val retreat = remember { Animatable(0f) }
    var displayedChild by remember { mutableIntStateOf(-1) }
    val requestedChild = if (isSubmenu) -1 else hostState.expandedSubmenuIndex
    val closing = !hostState.isActive(spec)
    val rowRects = remember(spec.items) { mutableStateMapOf<Int, Rect>() }
    var contentCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Keep the child's ordinary fade/scale frozen when switching into a whole-stack
    // return. Its separate return phase starts at 1, even if opening was interrupted,
    // so the first liquid frame exactly matches the currently drawn card.
    LaunchedEffect(requestedChild, closing, motionEnabled, menuStyle) {
        if (isSubmenu) return@LaunchedEffect
        suspend fun transition(open: Boolean, restoreParent: Boolean) = coroutineScope {
            launch {
                if (!open && childReturning && motionEnabled) {
                    childReturnProgress.animateTo(0f, tween(190, easing = FastOutSlowInEasing))
                } else {
                    childFade.animateTo(if (open) 1f else 0f,
                        tween(if (motionEnabled) if (open) 180 else 140 else 0))
                }
            }
            if (restoreParent || open) launch {
                retreat.animateTo(if (open) 1f else 0f,
                    tween(if (!motionEnabled) 0 else if (open) 280 else 190, easing = FastOutSlowInEasing))
            }
        }
        if (closing) {
            if (displayedChild >= 0 && motionEnabled && menuStyle == MenuAnimationStyle.LIQUID) {
                childReturning = true
            }
            transition(false, restoreParent = false)
        } else if (requestedChild < 0) {
            transition(false, restoreParent = true)
            displayedChild = -1
            childFade.snapTo(0f)
            childReturning = false
            childReturnProgress.snapTo(1f)
        } else {
            if (displayedChild >= 0 && (displayedChild != requestedChild || childReturning)) {
                transition(false, restoreParent = false)
                childFade.snapTo(0f)
            }
            childReturning = false
            childReturnProgress.snapTo(1f)
            displayedChild = requestedChild
            transition(true, restoreParent = false)
        }
    }

    val childWidthPx = with(density) {
        min(192.dp.toPx(), (hostWidthPx - margin * 2f - widthPx * 0.96f - gap)
            .coerceAtLeast(144.dp.toPx()))
    }
    val cascadeSafeArea = Rect(margin, safeTop + margin, hostWidthPx - margin, hostHeightPx - safeBottom - margin)
    val retreatShift = CascadingMenuGeometry.parentShift(
        targetRect, childWidthPx, cascadeSafeArea, gap, layoutDirection == LayoutDirection.Rtl)
    val shiftX = {
        if (displayedChild < 0 || isSubmenu) 0f
        else retreatShift * retreat.value * geometry.current().growth.coerceIn(0f, 1f)
    }

    // From here on, animated values are read inside layout, layer and draw blocks only.
    val ownsSource = { animated && source != null && hostState.ownsDrawing(spec.sourceId ?: Unit) }
    val handoffAlpha = { morph: MenuMorphSnapshot -> if (ownsSource()) morph.handoff else 0f }
    val color = spec.surfaceColor.takeOrElse { AppColors.CardBg }
    val backdropBase = spec.surfaceColor.takeOrElse { AppColors.WindowBg }.copy(alpha = 1f)
    // Partial page captures can have transparent regions, including beyond a list's bounds.
    // Complete the sampled surface before lens/blur so those regions cannot form a rectangle.
    val menuBackdrop = backdrop?.let {
        rememberBackdrop(it) { drawCapturedBackdrop ->
            drawRect(backdropBase)
            drawCapturedBackdrop()
        }
    }
    val textColor = spec.contentColor.takeOrElse { AppColors.TextPrimary }
    val enabled by remember(geometry, hostState, spec, acceptInput) {
        derivedStateOf {
            acceptInput && hostState.sameSource(hostState.activeMenu, spec) && geometry.current().let { morph ->
                morph.reveal > LiquidGlassMenuMorph.ItemClickableReveal && (!droplet || morph.phase >= 0.96f)
            }
        }
    }
    val containerAlpha = {
        when {
            !hostState.measured -> 0f
            normalMotion || !motionEnabled -> fade.value
            isSubmenu -> fade.value * LiquidGlassMenuMorph.containerAlpha(progress.value)
            // The liquid handoff begins once the overlay owns the trigger's recorded layer.
            // An immediate/programmatic open can precede the trigger's first draw.
            // In that case morph without a recorded-source handoff instead of hiding forever.
            source != null && !fadeOnlyPanel && !hostState.ownsDrawing(source.id) ->
                LiquidGlassMenuMorph.containerAlpha(progress.value)
            continuous -> 1f
            else -> LiquidGlassMenuMorph.containerAlpha(geometry.current().phase)
        }
    }
    val alignment = if (spec.matchAnchorCapsule) Alignment.BottomCenter
    else LiquidGlassMenuMorph.nearAlignment(sourceRect, targetRect)
    val reduceTransparency = LocalReduceTransparency.current
    val contentOptics = if (droplet && glassSurface) rememberMenuOptics() else null
    val panelContentBackdrop = rememberLayerBackdrop()
    val contentBlur = remember { com.huangder.lumibooks.ui.animation.QuantizedBlur() }
    val transparency = LocalLiquidGlassTransparency.current
    val currentGeometry by rememberUpdatedState(geometry)
    val currentSourceRect by rememberUpdatedState(sourceRect)
    val currentSpec by rememberUpdatedState(spec)

    val refractContent = Build.VERSION.SDK_INT >= 33 && motionEnabled && glassSurface
    val blurContent = Build.VERSION.SDK_INT >= 31 && animated && !reduceTransparency
    val densityScale = density.density
    // The squeezed trigger replaces the glass at both ends of the exchange.
    val surfaceAlpha = Modifier.graphicsLayer {
        alpha = if (spec.matchAnchorCapsule && ownsSource()) 1f else 1f - handoffAlpha(geometry.current())
    }
    val smearPx = with(density) { 5.dp.toPx() }
    // The extra frosting only clears up while opening. A closing droplet keeps a steady blur,
    // so the backdrop effect is not rebuilt with a new radius on every frame of the return.
    val surfaceBlurBoost = {
        if (animated && !reduceTransparency) {
            (LiquidGlassMenuMorph.blurBoostDp(geometry.current().phase) * (1f - (closeMix?.value ?: 0f))).dp
        } else 0.dp
    }

    MenuMorphLayout(geometry) {
    Box(
        Modifier.graphicsLayer {
                val retreatScale = CascadingMenuGeometry.parentScale(retreat.value)
                scaleX = retreatScale
                scaleY = retreatScale
                translationX = shiftX()
                alpha = containerAlpha() * geometry.current().alpha
                if ((normalMotion || isSubmenu) && motionEnabled && !fadeOnlyPanel) {
                    val scale = lerp(0.94f, 1f, fade.value)
                    scaleX *= scale
                    scaleY *= scale
                    transformOrigin = TransformOrigin.Center
                }
            }
            .testTag(if (isSubmenu) "menu-submenu" else "menu-primary")
            .pointerInput(spec.sourceId ?: spec.anchorBounds) {
                detectTapGestures { position ->
                    // Tapping the trigger while the menu is on its way out reopens it.
                    val inHost = position + currentGeometry.current().bounds.topLeft
                    val reopen = currentSpec.keepTriggerInteractive && hostState.activeMenu == null && currentSourceRect.contains(inHost)
                    if (reopen) hostState.show(currentSpec) else hostState.dismiss()
                }
            }
    ) {
        if (glassSurface && spec.matchAnchorCapsule) {
            NavigationLiquidMenuSurface(
                shape = { geometry.current().shape },
                menuSize = DpSize(menuWidth, with(density) { measuredHeightPx.coerceAtLeast(1f).toDp() }),
                backdrop = menuBackdrop,
                baseColor = color,
                isDark = isDark,
                transparency = transparency,
                modifier = Modifier.matchParentSize().then(surfaceAlpha)
            )
        } else if (glassSurface) {
            LiquidMenuSurface(
                // Animation style changes motion only; ordinary and unanchored
                // menus retain the same settled glass lens as the liquid morph.
                frame = { geometry.current().opticsFrame },
                shape = { geometry.current().shape },
                backdrop = menuBackdrop,
                baseColor = color,
                isDark = isDark,
                transparency = transparency,
                blurBoost = surfaceBlurBoost,
                modifier = Modifier.matchParentSize().then(surfaceAlpha)
            )
        } else {
            MenuFallbackSurface(
                shape = { geometry.current().shape },
                blurBoost = surfaceBlurBoost,
                color = color,
                backdrop = menuBackdrop,
                isDark = isDark,
                isLiquidGlass = isLiquidGlass,
                forceSolid = spec.forceSolid,
                matchAnchorCapsule = spec.matchAnchorCapsule,
                modifier = Modifier.matchParentSize()
                    .then(if (fadeOnlyPanel) Modifier.layerBackdrop(panelContentBackdrop) else Modifier)
                    .then(surfaceAlpha)
            )
        }
        if (source != null) {
            // Navigation records the tab content only, so it fades above a single glass surface.
            // Other triggers are squeezed into the droplet and smeared, so a wide
            // capsule visibly contracts instead of a corner of it sliding away.
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        val morph = geometry.current()
                        alpha = handoffAlpha(morph)
                        val blurPx = if (blurContent && (morph.staged || spec.matchAnchorCapsule)) morph.smear * smearPx else 0f
                        renderEffect = if (spec.matchAnchorCapsule) contentBlur.at(blurPx)
                        else if (blurPx > 0.5f) BlurEffect(blurPx, blurPx * 0.35f, TileMode.Decal) else null
                    }
                    .clearAndSetSemantics {}
                    .drawWithContent {
                        val morph = geometry.current()
                        // Keep drawing the recorded trigger even while it is fully transparent
                        // (the layer alpha hides it). A RenderNode that no drawn parent references
                        // loses its display list, and the return would then replay an empty layer.
                        if (!source.recorded) return@drawWithContent
                        val layer = source.handoffLayer
                        val layerSize = layer.size
                        if (layerSize.width <= 0 || layerSize.height <= 0) return@drawWithContent
                        if (morph.staged) {
                            scale(size.width / layerSize.width, size.height / layerSize.height, Offset.Zero) {
                                drawLayer(layer)
                            }
                            return@drawWithContent
                        }
                        val sourceScale = min(size.width / layerSize.width, size.height / layerSize.height).coerceAtMost(1f)
                        val x = if (LiquidGlassMenuMorph.nearEdgeBiasX(sourceRect, targetRect) > 0f) size.width - layerSize.width * sourceScale else 0f
                        val growsUp = spec.matchAnchorCapsule || LiquidGlassMenuMorph.nearEdgeBiasY(sourceRect, targetRect) > 0f
                        val y = if (growsUp) size.height - layerSize.height * sourceScale else 0f
                        translate(x, y) { scale(sourceScale, sourceScale, Offset.Zero) { drawLayer(layer) } }
                    }
            )
        }
        // The press wash: the trigger brightens as it is pushed into the droplet.
        Box(
            Modifier.matchParentSize()
                .clearAndSetSemantics {}
                .drawBehind {
                    val morph = geometry.current()
                    val wash = if (animated) morph.highlight else 0f
                    if (wash <= 0.001f) return@drawBehind
                    drawOutline(
                        morph.shape.createOutline(size, layoutDirection, this),
                        Color.White,
                        alpha = wash * if (isDark) 0.3f else 0.62f
                    )
                }
        )
        CompositionLocalProvider(
            LocalLiquidGlassBackdrop provides if (fadeOnlyPanel) panelContentBackdrop else LocalLiquidGlassBackdrop.current
        ) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                    shape = geometry.current().shape
                    clip = true
                }
                .graphicsLayer {
                    // Only the API 33+ glass droplet warps its content; settled frames return null.
                    val morph = geometry.current()
                    val warped = morph.droplet
                    // Invisible rows (a closing droplet) need no lens pass.
                    renderEffect = if (refractContent && warped != null && morph.reveal > 0.01f) {
                        contentOptics?.contentEffect(warped, densityScale)
                    } else null
                },
            contentAlignment = alignment
        ) {
            // Flat catalogs can contain thousands of tags. Keep the menu viewport
            // bounded and compose only visible rows; other menu types retain their layout.
            val lazyItems = spec.content == null && spec.items.size > 24 && spec.items.all {
                it.submenuItems.isEmpty() && !it.dividerBefore && it.groupTitle == null
            }
            val viewport = if (fadeOnlyPanel) {
                // Measured once at the settled size; only the clip around it follows the morph,
                // so the sheet never re-flows its text or lists while animating.
                Modifier.wrapContentSize(alignment, unbounded = true)
                    .requiredSize(with(density) { hostWidthPx.toDp() }, maxContentHeight)
            } else {
                Modifier.requiredWidth(menuWidth).wrapContentHeight(
                    align = if (spec.matchAnchorCapsule) Alignment.Bottom else Alignment.Top,
                    unbounded = true
                )
            }
            val menuScrollState = rememberScrollState()
            val lazyMenuState = rememberLazyListState()
            Column(
                viewport
                    .heightIn(max = maxContentHeight)
                    .onSizeChanged {
                        measuredHeightPx = it.height.toFloat()
                        if (!isSubmenu) hostState.measured = true
                    }
                    .onGloballyPositioned { contentCoordinates = it }
                    .testTag(if (isSubmenu) "menu-submenu-content" else "menu-primary-content")
                    .graphicsLayer {
                        val reveal = geometry.current().reveal
                        // Rows that have faded out are skipped instead of blurred every frame.
                        val blurPx = if (blurContent && spec.matchAnchorCapsule) {
                            (1f - LiquidGlassMenuMorph.capsuleRowsAlpha(geometry.current().phase)) * 5.dp.toPx()
                        } else if (blurContent && reveal > 0.01f) LiquidGlassMenuMorph.contentBlurDp(reveal).dp.toPx() else 0f
                        val blurring = blurPx > 0.1.dp.toPx()
                        renderEffect = if (blurring) contentBlur.at(blurPx) else null
                        // Bounded like Modifier.blur while the effect is active. Blur is linear,
                        // so fading in the same layer matches fading underneath it.
                        clip = blurring
                        alpha = reveal * CascadingMenuGeometry.parentContentAlpha(retreat.value)
                    }
                    .then(if (!enabled) Modifier.clearAndSetSemantics {} else Modifier)
                    .then(
                        if (fadeOnlyPanel || lazyItems) Modifier
                        else Modifier.scrollEdgeFade(menuScrollState).verticalScroll(menuScrollState)
                    )
                    .then(if (fadeOnlyPanel) Modifier else Modifier.padding(MenuContentPadding))
            ) {
                val customContent = spec.content
                if (lazyItems) {
                    val hasSelection = spec.items.any { it.selected || it.selectedState != null }
                    val hasIcons = spec.items.any { it.icon != null }
                    LazyColumn(
                        Modifier.heightIn(max = maxContentHeight).scrollEdgeFade(lazyMenuState),
                        state = lazyMenuState
                    ) {
                        items(spec.items, contentType = { "menu-row" }) { item ->
                            LiquidGlassMenuRow(
                                item = item, enabled = enabled, isLiquidGlass = isLiquidGlass,
                                hasSelection = hasSelection, hasIcons = hasIcons, expanded = false,
                                motionEnabled = motionEnabled, textColor = textColor,
                                onClick = { hostState.select(spec, item.onClick) }
                            )
                        }
                    }
                } else if (customContent != null) {
                    customContent(enabled) { action -> hostState.select(spec, action) }
                } else {
                    val hasSelection = spec.items.any {
                        it.selected || it.selectedState != null || it.submenuItems.any { child ->
                            child.selected || child.selectedState != null
                        }
                    }
                    val hasIcons = spec.items.any {
                        it.icon != null || it.submenuItems.any { child -> child.icon != null }
                    }
                    spec.items.forEachIndexed { index, item ->
                        if (index > 0 && (item.dividerBefore || item.groupTitle != null)) {
                            HorizontalDivider(
                                Modifier.padding(horizontal = 12.dp, vertical = 3.dp),
                                thickness = 0.5.dp, color = textColor.copy(alpha = 0.12f)
                            )
                        }
                        if (item.groupTitle != null) {
                            Text(item.groupTitle, color = textColor.copy(alpha = 0.55f), fontSize = AppType.Caption2, lineHeight = 14.sp,
                                modifier = Modifier.padding(start = 12.dp, top = 3.dp, bottom = 3.dp))
                        }
                        LiquidGlassMenuRow(
                            item = item, enabled = enabled, isLiquidGlass = isLiquidGlass,
                            hasSelection = hasSelection, hasIcons = hasIcons,
                            expanded = !isSubmenu && (displayedChild == index || spec.highlightedRow?.invoke() == index),
                            tabShortcut = spec.matchAnchorCapsule,
                            motionEnabled = motionEnabled, textColor = textColor,
                            modifier = Modifier.then(
                                if (spec.matchAnchorCapsule && animated) Modifier.graphicsLayer {
                                    val shown = LiquidGlassMenuMorph.capsuleRowReveal(geometry.current().phase, index, spec.items.size)
                                    alpha = shown
                                    translationY = (1f - shown) * 12.dp.toPx()
                                    // The row group shares one blur effect during the handoff.
                                } else Modifier
                            ).onGloballyPositioned { coordinates ->
                                spec.rowPositioned?.invoke(index, coordinates)
                                val viewportCoordinates = contentCoordinates
                                if (viewportCoordinates?.isAttached == true && coordinates.isAttached) {
                                    rowRects[index] = viewportCoordinates.localBoundingBoxOf(coordinates, clipBounds = false)
                                }
                            },
                            onClick = {
                                if (item.submenuItems.isEmpty()) hostState.select(spec, item.onClick)
                                else hostState.toggleSubmenu(spec, index)
                            }
                        )

                    }
                }
            }
        }
        }
    }
    }
    if (!isSubmenu && displayedChild >= 0) {
        val parentItem = spec.items.getOrNull(displayedChild)
        val row = rowRects[displayedChild]
        if (parentItem != null && row != null && parentItem.submenuItems.isNotEmpty()) {
            val parentBounds = remember(geometry, retreat, normalMotion, motionEnabled, fade, retreatShift, displayedChild) {
                {
                    val bounds = geometry.current().bounds
                    val ordinaryScale = if (normalMotion && motionEnabled) lerp(0.94f, 1f, fade.value) else 1f
                    CascadingMenuGeometry.scaleBounds(bounds, CascadingMenuGeometry.parentScale(retreat.value) * ordinaryScale)
                        .translate(Offset(shiftX(), 0f))
                }
            }
            val rowSource = remember(parentBounds, row, widthPx, measuredHeightPx) {
                { CascadingMenuGeometry.rowAnchor(parentBounds(), row, widthPx, measuredHeightPx.coerceAtLeast(1f)) }
            }
            val safeArea = Rect(margin, safeTop + margin, hostWidthPx - margin, hostHeightPx - safeBottom - margin)
            val placement = remember(parentBounds, rowSource, safeArea, gap, layoutDirection, protectedBounds) {
                { width: Float, height: Float -> CascadingMenuGeometry.targetRect(
                    parentBounds(), rowSource(), width, height, safeArea, gap,
                    layoutDirection == LayoutDirection.Rtl, protectedBounds)
                }
            }
            val childWidth = with(density) { childWidthPx.toDp() }
            val childSpec = remember(spec, parentItem, childWidth) { spec.copy(
                width = childWidth, items = parentItem.submenuItems, content = null,
                anchorCornerRadius = MenuItemCornerRadius, fadeOnlyPanel = false,
                keepTriggerInteractive = false, maxVisibleItems = 8
            ) }
            val initialSource = remember(displayedChild, row) { rowSource() }
            AnchoredLiquidGlassMenu(
                spec = childSpec, hostState = hostState, progress = childReturnProgress, fade = childFade,
                source = null, sourceRect = initialSource, hostWidthPx = hostWidthPx, hostHeightPx = hostHeightPx,
                safeTop = safeTop, safeBottom = safeBottom, motionEnabled = motionEnabled,
                menuStyle = menuStyle, backdrop = backdrop, protectedBounds = protectedBounds,
                isSubmenu = true, liveSource = rowSource, placeSubmenu = placement,
                acceptInput = !closing && !childReturning && displayedChild == requestedChild,
                returningWithParent = childReturning || (closing && motionEnabled && menuStyle == MenuAnimationStyle.LIQUID)
            )
        }
    }
}
