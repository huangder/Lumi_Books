package com.huangder.lumibooks.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.horizontalScrollAxisRange
import androidx.compose.ui.semantics.scrollToIndex
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import com.huangder.lumibooks.ui.animation.LocalMainTabItemMotion
import com.huangder.lumibooks.ui.animation.MainTabItemMotion
import com.huangder.lumibooks.ui.animation.MainTabMotion
import com.huangder.lumibooks.ui.animation.MAIN_TAB_SETTLE_LIMIT_MS
import com.huangder.lumibooks.ui.components.LocalSpaceHomeActive
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalPageVisible
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalLumiBackgroundPresent
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

internal val mainTabRoutes = listOf(Screen.Home.route, Screen.Bookshelf.route, Screen.Statistics.route)

internal class MainTabBackground(
    val backdrop: LayerBackdrop,
    val isTransitioning: () -> Boolean,
)

internal val LocalMainTabBackground = staticCompositionLocalOf<MainTabBackground?> { null }

@Composable
internal fun MainTabsPager(
    state: PagerState,
    userScrollEnabled: Boolean,
    modifier: Modifier = Modifier,
    selection: MainTabSelection? = null,
    precomposeInactivePages: Boolean = true,
    startupPagesToDraw: Set<Int> = emptySet(),
    background: (@Composable () -> Unit)? = null,
    content: @Composable (Int) -> Unit
) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val scope = rememberCoroutineScope()
    val flingBehavior = PagerDefaults.flingBehavior(state)
    val dragInteractions = remember { MutableInteractionSource() }
    val dragging = dragInteractions.collectIsDraggedAsState()
    val motion = remember { MainTabMotion() }
    val sharedBackground = if (background != null && !LocalLumiBackgroundPresent.current) {
        val backdrop = rememberLayerBackdrop()
        remember(backdrop, state, selection) {
            MainTabBackground(backdrop) {
                state.currentPageOffsetFraction != 0f || selection?.running == true
            }
        }
    } else null
    val motionEnabled = LocalMotionEnabled.current
    LaunchedEffect(state, motionEnabled, selection) {
        if (!motionEnabled) {
            motion.finish(state.currentPage.toFloat())
            return@LaunchedEffect
        }
        snapshotFlow { state.isScrollInProgress to (selection?.running == true) }
            .collectLatest { (scrolling, selecting) ->
                if (selecting) {
                    motion.finish(state.currentPage.toFloat())
                } else if (scrolling) {
                    motion.begin(state.settledPage, state.currentPage + state.currentPageOffsetFraction)
                    var sawDrag = dragging.value
                    while (true) {
                        val target = state.currentPage + state.currentPageOffsetFraction
                        val fingerDown = dragging.value
                        if (fingerDown) sawDrag = true else if (sawDrag) motion.release()
                        if (motion.isAtRest(target)) {
                            snapshotFlow {
                                (state.currentPage + state.currentPageOffsetFraction) to dragging.value
                            }.first { it.first != target || it.second != fingerDown }
                        }
                        withFrameNanos { time ->
                            if (dragging.value) sawDrag = true else if (sawDrag) motion.release()
                            motion.advance(time, state.currentPage + state.currentPageOffsetFraction)
                        }
                    }
                } else if (motion.running) {
                    motion.settle(state.currentPage + state.currentPageOffsetFraction)
                    var started = 0L
                    var finished = false
                    while (!finished) withFrameNanos { time ->
                        if (started == 0L) started = time
                        val target = state.currentPage + state.currentPageOffsetFraction
                        motion.advance(time, target)
                        finished = motion.isAtRest(target) ||
                            time - started >= MAIN_TAB_SETTLE_LIMIT_MS * 1_000_000L
                        if (finished) motion.finish(target)
                    }
                }
            }
    }
    val childScrollBoundary = remember {
        object : NestedScrollConnection {
            // Children own their entire horizontal gesture, including unused distance
            // and fling velocity at an edge. Direct page drags still reach scrollable.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                Offset(available.x, 0f)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
                Velocity(available.x, 0f)
        }
    }
    Box(
        modifier.fillMaxSize().clipToBounds()
            .scrollable(
                state = state,
                orientation = Orientation.Horizontal,
                enabled = userScrollEnabled && selection?.running != true,
                reverseDirection = isLtr,
                interactionSource = dragInteractions,
                flingBehavior = flingBehavior
            )
            .nestedScroll(childScrollBoundary)
            .semantics {
                horizontalScrollAxisRange = ScrollAxisRange(
                    value = { state.currentPage + state.currentPageOffsetFraction },
                    maxValue = { mainTabRoutes.lastIndex.toFloat() },
                    reverseScrolling = !isLtr
                )
                if (userScrollEnabled) scrollToIndex { index ->
                    if (index !in mainTabRoutes.indices) false else {
                        scope.launch {
                            if (selection != null) selection.select(state, index, motionEnabled)
                            else state.animateScrollToPage(index)
                        }
                        true
                    }
                }
            }
    ) {
        // The stationary layer also supplies the backdrop sampled by glass controls.
        if (sharedBackground != null && background != null) {
            Box(
                Modifier.matchParentSize()
                    .layerBackdrop(sharedBackground.backdrop)
                    .background(AppColors.PageBg)
            ) { background() }
        }

        // Foundation measures empty slots and owns snapping/restoration. Real pages stay
        // laid out at the origin: drawing their layers avoids global-position callbacks
        // invalidating every glass sampler, cover anchor and list on every drag frame.
        HorizontalPager(
            state = state,
            modifier = Modifier.matchParentSize().clearAndSetSemantics { },
            userScrollEnabled = false,
            key = { mainTabRoutes[it] }
        ) { Box(Modifier.fillMaxSize()) }
        CompositionLocalProvider(LocalMainTabBackground provides sharedBackground) {
            mainTabRoutes.indices.forEach { page ->
                key(mainTabRoutes[page]) {
                    MainTabPage(
                        state, page, isLtr,
                        // Selection resets the motion above. Keep the item modifier layers
                        // attached through the fade so retained pages keep their display lists.
                        motion.takeIf { motionEnabled }, selection, precomposeInactivePages,
                        drawForStartup = page in startupPagesToDraw,
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
private fun MainTabPage(
    state: PagerState,
    page: Int,
    isLtr: Boolean,
    motion: MainTabMotion?,
    selection: MainTabSelection?,
    precomposeInactivePages: Boolean,
    drawForStartup: Boolean,
    content: @Composable (Int) -> Unit
) {
    val parent = LocalLifecycleOwner.current
    val owner = remember { MainTabLifecycleOwner() }
    val itemMotion = remember(motion, page, isLtr) {
        motion?.let { MainTabItemMotion(it, page, if (isLtr) 1f else -1f) }
    }
    val active = state.settledPage == page
    val spaceEdge = page == 0 && LocalSpaceHomeActive.current && !drawForStartup
    fun spaceTravel(): Float = if (selection?.running == true) 0f
        else (state.currentPage + state.currentPageOffsetFraction).coerceIn(0f, 1f)
    val visible by remember(state, page, selection) {
        derivedStateOf {
            if (selection?.running == true) page == selection.fromPage || page == selection.toPage
            else abs(page - state.currentPage - state.currentPageOffsetFraction) < 1f
        }
    }
    var retained by remember { mutableStateOf(false) }
    if (!retained && !precomposeInactivePages && (active || visible)) {
        SideEffect { retained = true }
    }
    if (!precomposeInactivePages && !retained && !active && !visible && !drawForStartup) return

    DisposableEffect(parent, owner, active, visible, drawForStartup) {
        fun updateLifecycle() {
            val parentState = parent.lifecycle.currentState
            owner.registry.currentState = mainTabLifecycleState(parentState, active, visible || drawForStartup)
        }
        val observer = LifecycleEventObserver { _, _ -> updateLifecycle() }
        parent.lifecycle.addObserver(observer)
        updateLifecycle()
        onDispose { parent.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(owner) {
        onDispose { owner.registry.currentState = Lifecycle.State.DESTROYED }
    }
    // Retained neighbours must not intercept Back or resume work for the visible tab.
    CompositionLocalProvider(
        LocalLifecycleOwner provides owner,
        LocalPageVisible provides visible,
        LocalMainTabItemMotion provides itemMotion
    ) {
        Box(
            Modifier.fillMaxSize()
                .zIndex(if (active) 1f else 0f)
                .drawWithContent {
                    if (drawForStartup) {
                        // The opaque splash covers this pass. Record the page's display lists
                        // at their final size even if it is not the selected tab.
                        drawContent()
                    } else if (selection?.running == true) {
                        if (page == selection.fromPage || page == selection.toPage) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        val distance = page - state.currentPage - state.currentPageOffsetFraction
                        if (abs(distance) < 1f) {
                            translate(left = distance * size.width * if (isLtr) 1f else -1f) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    }
                }
                .graphicsLayer {
                    alpha = if (selection?.running == true) selection.alpha(page) else 1f
                    // Isolate the mask from the stationary artwork and the incoming shelf.
                    compositingStrategy = if (spaceEdge && spaceTravel() > 0f && spaceTravel() < 1f)
                        CompositingStrategy.Offscreen else CompositingStrategy.Auto
                }
                .then(if (spaceEdge) Modifier.spaceSwipeEdge(isLtr) { spaceTravel() } else Modifier)
                // Canvas translation leaves hit testing at the origin. The active page
                // stays on top and receives empty-area touches before retained siblings.
                .pointerInput(Unit) {
                    awaitPointerEventScope { while (true) awaitPointerEvent() }
                }
                .then(if (active) Modifier else Modifier.clearAndSetSemantics { })
        ) { content(page) }
    }
}

/** Fade the opaque wall and panel into the shared background inside the page gutter. */
private fun Modifier.spaceSwipeEdge(isLtr: Boolean, travel: () -> Float) = drawWithCache {
    val width = AppSpace.page.toPx().coerceAtMost(size.width)
    val edge = if (isLtr) size.width else 0f
    val start = if (isLtr) edge - width else width
    val mask = Brush.horizontalGradient(
        0f to Color.Transparent, .25f to Color.Black.copy(alpha = .15f),
        .75f to Color.Black.copy(alpha = .85f), 1f to Color.Black,
        startX = start, endX = edge
    )
    val origin = Offset(edge, 0f)
    val topLeft = Offset(minOf(start, edge), 0f)
    val band = Size(width, size.height)
    onDrawWithContent {
        drawContent()
        val progress = travel()
        if (progress > 0f && progress < 1f && width > 0f) {
            // Grow from zero as the shelf appears, so the first pixel of drag cannot
            // suddenly expose a full-width strip. Mirror the same edge on the way back.
            scale((progress * size.width / width).coerceAtMost(1f), 1f, pivot = origin) {
                drawRect(mask, topLeft, band, blendMode = BlendMode.DstOut)
            }
        }
    }
}

private class MainTabLifecycleOwner : LifecycleOwner {
    val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
}

internal fun mainTabLifecycleState(parent: Lifecycle.State, active: Boolean, visible: Boolean): Lifecycle.State =
    minOf(parent, when {
        !visible -> Lifecycle.State.CREATED
        active -> Lifecycle.State.RESUMED
        else -> Lifecycle.State.STARTED
    })
