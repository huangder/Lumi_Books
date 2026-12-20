@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.huangder.lumibooks.ui.navigation

import com.huangder.lumibooks.ui.components.LiquidGlassFusionGroup
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.huangder.lumibooks.ui.components.TabMenuMotion
import com.huangder.lumibooks.ui.components.TabMenuState
import com.huangder.lumibooks.ui.components.smoothstep
import com.huangder.lumibooks.ui.components.tabMenuPanelHeight
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.huangder.lumibooks.ui.components.FloatingImportButton
import com.huangder.lumibooks.ui.components.FloatingImportButtonSize
import com.huangder.lumibooks.ui.components.FloatingTabBar
import com.huangder.lumibooks.ui.components.LiquidGlassMenuItem
import com.huangder.lumibooks.ui.components.FloatingBarMaterial
import com.huangder.lumibooks.ui.components.currentFloatingBarMaterial
import com.huangder.lumibooks.ui.components.floatingTabBarHeight
import com.huangder.lumibooks.ui.components.floatingTabBarImportReserve
import com.huangder.lumibooks.ui.components.floatingTabBarStartPadding
import com.huangder.lumibooks.ui.listening.ListeningMiniPlayer
import com.huangder.lumibooks.ui.listening.ListeningMiniPlayerHeight
import com.huangder.lumibooks.ui.listening.ListeningMiniPlayerUiState
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.kyant.backdrop.Backdrop
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

/** Gap between the listening capsule and the tab row when the bar is expanded. */
val HomeBarPlayerGap: Dp = 8.dp
private val HomeBarInlineGap = 8.dp
private val HomeBarImportEndPadding = 24.dp
private val GlassRowInset = 12.dp
private val GlassImportGap = 12.dp
private val GlassTabsWidth = 248.dp

// Keep the import button, menu and player in the same centered coordinate system.
internal fun glassHomeRowWidth(available: Dp): Dp =
    minOf(available, GlassTabsWidth + GlassImportGap + FloatingImportButtonSize + GlassRowInset * 2)

/** Bottom room the main tab pages reserve for the listening capsule above the tabs. */
val HomeBarPlayerReserve: Dp = ListeningMiniPlayerHeight + HomeBarPlayerGap

/**
 * Collapses the home bar while the user scrolls down a tab page and restores it on the way
 * back up, like the Apple Music tab bar with its now-playing accessory. Only vertical scrolling
 * counts; a short travel in one direction is required so small jitters do not toggle it.
 */
@Stable
class HomeBarCollapseState(private val thresholdPx: Float) {
    var collapsed by mutableStateOf(false)
        private set

    /** Collapsing only makes sense while there is a listening capsule to move inline. */
    var enabled: Boolean = false
        set(value) {
            field = value
            if (!value) expand()
        }

    private var travel = 0f

    /**
     * [consumedY] is the scroll a page actually performed (negative when its content moves up,
     * i.e. the user reads further down); [availableY] > 0 means a pull past the top edge.
     */
    fun onVerticalScroll(consumedY: Float, availableY: Float) {
        if (!enabled) return
        if (availableY > 0f && consumedY >= 0f) {
            expand()
            return
        }
        if (consumedY == 0f) return
        // Restart the measurement whenever the direction flips.
        if (travel != 0f && (travel < 0f) != (consumedY < 0f)) travel = 0f
        travel += consumedY
        if (travel <= -thresholdPx) {
            collapsed = true
            travel = 0f
        } else if (travel >= thresholdPx) {
            collapsed = false
            travel = 0f
        }
    }

    fun expand() {
        collapsed = false
        travel = 0f
    }

    val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            onVerticalScroll(consumed.y, available.y)
            return Offset.Zero
        }
    }
}

@Composable
fun rememberHomeBarCollapseState(): HomeBarCollapseState {
    val thresholdPx = with(LocalDensity.current) { 24.dp.toPx() }
    return remember(thresholdPx) { HomeBarCollapseState(thresholdPx) }
}

/**
 * Bottom navigation of the main tabs: the tab capsule, the import button and, while a book is
 * being read aloud, the listening capsule. Every theme uses this same layout and only swaps
 * the surface material.
 *
 * Expanded:  [ listening capsule ─────────────── ]
 *            [  Home  Bookshelf  Stats  ]  ( + )
 * Collapsed: (Home) [ cover  title   ▶ ]   ( + )
 */
@Composable
fun HomeBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onImportClick: () -> Unit,
    collapseState: HomeBarCollapseState,
    player: ListeningMiniPlayerUiState?,
    onOpenPlayer: (String) -> Unit,
    onTogglePlay: () -> Unit,
    onClosePlayer: () -> Unit,
    hazeState: HazeState?,
    liquidGlassBackdrop: Backdrop?,
    modifier: Modifier = Modifier,
    statisticsShortcuts: List<LiquidGlassMenuItem> = emptyList(),
    statisticsMenu: TabMenuState? = null
) {
    val menu = statisticsMenu.takeIf { statisticsShortcuts.isNotEmpty() }
    val menuVisible = menu?.isVisible == true
    val panelHeight = tabMenuPanelHeight(statisticsShortcuts.size)
    val material = currentFloatingBarMaterial()
    val motionEnabled = LocalMotionEnabled.current && !LocalEInkMode.current
    // Keep showing the last state while the capsule animates away.
    val lastPlayer = remember { mutableStateOf<ListeningMiniPlayerUiState?>(null) }
    SideEffect { if (player != null) lastPlayer.value = player }
    val shownPlayer = player ?: lastPlayer.value

    val presence by animateFloatAsState(
        targetValue = if (player != null) 1f else 0f,
        animationSpec = if (motionEnabled) spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow) else snap(),
        label = "homeBarPlayerPresence",
        finishedListener = { if (it == 0f) lastPlayer.value = null }
    )
    val collapsedTarget = collapseState.collapsed && player != null
    // Two springs instead of one shared curve, so the pieces move like one fluid piece of glass:
    // collapsing, the tabs shrink first and the listening capsule drops in after them; expanding,
    // the capsule lifts away first and the tabs stretch back into the room it leaves. A little
    // under-damping gives the settle its soft bounce.
    val leadSpring = spring<Float>(dampingRatio = 0.74f, stiffness = 520f)
    val followSpring = spring<Float>(dampingRatio = 0.7f, stiffness = 300f)
    val tabCollapse by animateFloatAsState(
        targetValue = if (collapsedTarget) 1f else 0f,
        animationSpec = if (!motionEnabled) snap() else if (collapsedTarget) leadSpring else followSpring,
        label = "homeBarTabCollapse"
    )
    val playerCollapse by animateFloatAsState(
        targetValue = if (collapsedTarget) 1f else 0f,
        animationSpec = if (!motionEnabled) snap() else if (collapsedTarget) followSpring else leadSpring,
        label = "homeBarPlayerCollapse"
    )

    // The bar collapsing to a pill takes the menu's room away, so the menu closes first.
    LaunchedEffect(collapsedTarget, menu) { if (collapsedTarget) menu?.close() }
    // While the menu is open, a touch on the other capsules only closes it.
    val closeMenuOnTouch = if (menuVisible && menu != null) {
        Modifier.pointerInput(menu) {
            awaitEachGesture {
                awaitFirstDown(pass = PointerEventPass.Initial).consume()
                menu.close()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    } else {
        Modifier
    }

    val barHeight = floatingTabBarHeight()
    val glass = material == FloatingBarMaterial.LiquidGlass
    val startPadding = if (glass) GlassRowInset else floatingTabBarStartPadding()
    val endPadding = if (glass) GlassRowInset else HomeBarImportEndPadding
    val importReserve = if (glass) endPadding + GlassImportGap + FloatingImportButtonSize
        else floatingTabBarImportReserve()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            // Room above for the capsules' drop shadow, as the single tab bar had.
            .padding(top = 32.dp, bottom = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        BoxWithConstraints(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            val rowWidth = if (glass) glassHomeRowWidth(maxWidth) else maxWidth
            val expandedTabWidth = (rowWidth - startPadding - importReserve).coerceAtLeast(barHeight)
            val density = LocalDensity.current
            LiquidGlassFusionGroup(
                enabled = glass && !menuVisible && shownPlayer == null && tabCollapse == 0f,
                backdrop = liquidGlassBackdrop
            ) {
                Layout(
                    content = {
                        FloatingTabBar(
                            selectedIndex = selectedTab,
                            statisticsShortcuts = statisticsShortcuts,
                            statisticsMenu = menu,
                            onTabSelected = onTabSelected,
                            hazeState = hazeState,
                            liquidGlassBackdrop = liquidGlassBackdrop,
                            framed = false,
                            expandedWidth = expandedTabWidth,
                            collapseProgress = { tabCollapse },
                            onCollapsedClick = collapseState::expand
                        )
                        FloatingImportButton(
                            onClick = onImportClick,
                            liquidGlassBackdrop = liquidGlassBackdrop,
                            hazeState = hazeState,
                            modifier = closeMenuOnTouch
                        )
                        if (shownPlayer != null) {
                            ListeningMiniPlayer(
                                state = shownPlayer,
                                material = material,
                                liquidGlassBackdrop = liquidGlassBackdrop,
                                hazeState = hazeState,
                                compact = collapsedTarget,
                                onOpen = { onOpenPlayer(shownPlayer.bookId) },
                                onTogglePlay = onTogglePlay,
                                onClose = onClosePlayer,
                                modifier = closeMenuOnTouch.graphicsLayer {
                                    // The menu panel grows over the capsule, which steps back out of its way.
                                    val menuFade = 1f - smoothstep(0f, 0.5f, menu?.morph?.value ?: 0f)
                                    alpha = presence * menuFade
                                    val scale = (0.92f + 0.08f * presence) * (0.96f + 0.04f * menuFade)
                                    scaleX = scale
                                    scaleY = scale
                                }
                            )
                        }
                    }
                ) { measurables, constraints ->
                    with(density) {
                        val width = rowWidth.roundToPx().coerceIn(constraints.minWidth, constraints.maxWidth)
                        val bar = barHeight.roundToPx()
                        val start = startPadding.toPx()
                        val importSize = FloatingImportButtonSize.roundToPx()
                        val importEnd = endPadding.toPx()
                        val playerHeight = ListeningMiniPlayerHeight.roundToPx()
                        val gap = HomeBarPlayerGap.toPx()
                        val inlineGap = HomeBarInlineGap.toPx()
                        val t = tabCollapse
                        val c = playerCollapse
                        val stackedRoom = (playerHeight + gap) * presence * (1f - c).coerceIn(0f, 1f)
                        // The statistics menu grows the tab capsule upward from its bottom edge; a slight
                        // overshoot of the spring stretches it a touch past the panel before it settles.
                        val morph = menu?.morph?.value ?: 0f
                        val pinch = (menu?.pinch?.value ?: 0f).coerceIn(0f, TabMenuMotion.MaxPinch)
                        val tabHeight = (bar + (panelHeight.toPx() - bar) * morph).roundToInt().coerceAtLeast(bar)
                        // Children outside the layout's bounds would not receive touches, so it grows too.
                        val height = maxOf((maxOf(bar, importSize) + stackedRoom).roundToInt(), tabHeight)
                        val rowTop = height - bar

                        val baseTabWidth = lerp(expandedTabWidth.toPx(), bar.toFloat(), t)
                        val tabWidth = (baseTabWidth * (1f - pinch)).roundToInt().coerceAtLeast(bar)
                        val tabX = start + (baseTabWidth - tabWidth) / 2f
                        val tab = measurables[0].measure(Constraints.fixed(tabWidth, tabHeight))
                        val importButton = measurables[1].measure(Constraints.fixed(importSize, importSize))
                        val importX = width - importEnd - importSize

                        val expandedPlayerX = start
                        val expandedPlayerWidth = width - start - importEnd
                        val inlinePlayerX = start + bar + inlineGap
                        val inlinePlayerWidth = importX - inlineGap - inlinePlayerX
                        val playerX = lerp(expandedPlayerX, inlinePlayerX, c)
                        val playerWidth = lerp(expandedPlayerWidth, inlinePlayerWidth, c).roundToInt().coerceAtLeast(playerHeight)
                        val expandedPlayerY = rowTop - gap - playerHeight
                        val inlinePlayerY = rowTop + (bar - playerHeight) / 2f
                        val playerY = lerp(expandedPlayerY, inlinePlayerY, c)
                        val player = measurables.getOrNull(2)?.measure(Constraints.fixed(playerWidth, playerHeight))

                        layout(width, height) {
                            // Positions are computed left-to-right; mirror them for RTL layouts.
                            fun x(left: Float, itemWidth: Int) =
                                (if (isRtl) width - left - itemWidth else left).roundToInt()
                            importButton.place(x(importX, importButton.width), height - importSize)
                            player?.place(x(playerX, player.width), playerY.roundToInt())
                            // Above the listening capsule while the menu panel covers it.
                            tab.place(x(tabX, tab.width), height - tabHeight, zIndex = if (morph > 0f) 1f else 0f)
                        }
                    }
                }
            }
        }
    }
}
