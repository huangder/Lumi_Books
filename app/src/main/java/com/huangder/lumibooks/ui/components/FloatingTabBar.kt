@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.huangder.lumibooks.ui.components

import com.huangder.lumibooks.ui.theme.LocalAnimateBottomBarIcons
import com.huangder.lumibooks.ui.theme.LocalShowBottomBarLabels
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.takeOrElse
import com.huangder.lumibooks.ui.theme.AppNavigationIndicator
import com.huangder.lumibooks.ui.theme.AppThemeControl
import com.huangder.lumibooks.ui.theme.themedControls

import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.theme.usesFlatLumiChrome
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.interaction.collectIsPressedAsState
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.LumiSymbols
import com.huangder.lumibooks.ui.icons.IconPair

/*
 * Portions of the liquid-glass tab implementation are adapted and modified
 * from AndroidLiquidGlass' LiquidBottomTabs sample.
 * Copyright 2025 Kyant. Licensed under Apache-2.0.
 * Lumi changes include layout, colors, sizing, navigation integration,
 * click motion, drag settling, backdrop composition, finger-tracking
 * highlight, whole-bar press scaling, and accessibility.
 * Source: https://github.com/Kyant0/AndroidLiquidGlass
 */

import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalLiquidGlassTransparency
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalSelectedLiquidGlassSamplingQuality
import com.huangder.lumibooks.ui.theme.LocalReduceMainTabGlassSampling
import com.huangder.lumibooks.domain.model.LiquidGlassSamplingQuality
import com.huangder.lumibooks.ui.theme.AppType
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.LocalBackdropSamplingScale
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class TabItem(
    val icons: IconPair,
    @StringRes val titleRes: Int,
    val testTag: String
)

private val LiquidTabBarHeight = 56.dp
private val LiquidTabHorizontalPadding = 36.dp
/** 24dp end margin + 56dp button + 12dp gap. */
private val LiquidImportButtonReserve = 92.dp
private val LiquidImportIconSize = 24.dp
/** Half of the label line plus its gap, so the lone icon sits centered once the label fades. */
private val CollapsedIconDrop = 7.dp

/** True while LUMI Space replaces the classic home; the first tab then reads "Space". */
val LocalSpaceHomeActive = androidx.compose.runtime.compositionLocalOf { false }

private const val SPACE_TAB_TITLE = "Space"

@Composable
private fun tabTitle(tab: TabItem): String =
    if (tab.testTag == "home_tab" && LocalSpaceHomeActive.current) SPACE_TAB_TITLE else stringResource(tab.titleRes)

val tabs = listOf(
    TabItem(AppIcons.HomeTab, R.string.home_title, "home_tab"),
    TabItem(AppIcons.BookshelfTab, R.string.bookshelf_title, "bookshelf_tab"),
    TabItem(AppIcons.StatisticsTab, R.string.statistics_title, "statistics_tab")
)

/**
 * The home bars share one floating layout in every app theme; each theme only swaps the
 * surface material (refractive glass, frosted flat surface, or Material 3 tonal surface).
 */
enum class FloatingBarMaterial { LiquidGlass, Flat, Material3 }

@Composable
fun currentFloatingBarMaterial(): FloatingBarMaterial = when {
    LocalUseMaterial3Theme.current -> FloatingBarMaterial.Material3
    LocalAppTheme.current == "liquid_glass" && !LocalEInkMode.current -> FloatingBarMaterial.LiquidGlass
    else -> FloatingBarMaterial.Flat
}

/** Height of the horizontal tab capsule, including room for large label fonts. */
@Composable
fun floatingTabBarHeight(): Dp {
    if (!LocalShowBottomBarLabels.current) return LiquidTabBarHeight
    val labelMeasurer = rememberTextMeasurer()
    val labelStyle = tabLabelStyle()
    val density = LocalDensity.current
    val labelHeightPx = tabs.maxOf { tab ->
        val layout = labelMeasurer.measure(tabTitle(tab), labelStyle, maxLines = 1, softWrap = false)
        maxOf(layout.size.height, kotlin.math.ceil(layout.getLineBottom(0)).toInt())
    }
    // 24dp icon + 2dp gap + 2x4dp item inset + 2x4dp content inset + 2dp slack, plus the label.
    return maxOf(LiquidTabBarHeight, with(density) { labelHeightPx.toDp() } + 44.dp)
}

/** Size of the round import button that sits beside the tab capsule. */
val FloatingImportButtonSize: Dp = LiquidTabBarHeight

/** Start inset of the horizontal tab capsule, and the end room it leaves for the import button. */
@Composable
internal fun floatingTabBarStartPadding(): Dp =
    if (LocalDensity.current.fontScale > 1.3f) 12.dp else LiquidTabHorizontalPadding

@Composable
internal fun floatingTabBarImportReserve(): Dp =
    if (LocalDensity.current.fontScale > 1.3f) 76.dp else LiquidImportButtonReserve

/**
 * Frosted (flat theme) or tonal (Material 3) surface shared by the tab capsule, the import
 * button and the listening mini player. The liquid glass material is drawn by the callers.
 */
@Composable
fun floatingBarPlainSurface(
    material: FloatingBarMaterial,
    shape: Shape,
    hazeState: HazeState?,
    softShadow: Boolean = false
): Modifier {
    val isDark = LocalIsDarkTheme.current
    if (material == FloatingBarMaterial.Material3) {
        val shadow = if (softShadow) {
            Modifier.softNavigationShadow({ shape }, isDark, elevation = 8.dp)
        } else {
            Modifier.shadow(3.dp, shape)
        }
        return shadow.clip(shape).background(MaterialTheme.colorScheme.surfaceContainer)
    }
    if (usesFlatLumiChrome()) {
        return Modifier.clip(shape).background(AppColors.CardBg).border(0.8.dp, AppColors.Divider, shape)
    }
    val reduceTransparency = LocalReduceTransparency.current
    val hazeModifier = hazeState?.takeIf { !reduceTransparency }?.let { state ->
        Modifier.hazeChild(state) {
            backgroundColor = if (isDark) Color(0xFF1C1C1E) else Color.White
            tints = listOf(HazeTint(if (isDark) Color(0x521C1C1E) else Color(0x5CFFFFFF)))
            blurRadius = 36.dp
            noiseFactor = 0.08f
            fallbackTint = HazeTint(if (isDark) Color(0xC81C1C1E) else Color(0xCCFFFFFF))
        }
    } ?: Modifier
    return Modifier
        .clip(shape)
        .then(hazeModifier)
        .background(if (isDark) Color(0xFF242426).copy(alpha = 0.76f) else Color.White.copy(alpha = 0.80f))
        .border(0.8.dp, if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f), shape)
}

@Composable
fun FloatingTabBar(
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    liquidGlassBackdrop: Backdrop? = null,
    reserveImportButtonSpace: Boolean = false,
    /** Landscape windows: a vertical capsule docked to the start edge (positioned by the caller). */
    vertical: Boolean = false,
    /** False when a parent (the home bottom bar) sizes and positions the capsule itself. */
    framed: Boolean = true,
    /** Width the tabs are laid out at; the capsule may be narrower while it collapses. */
    expandedWidth: Dp? = null,
    /** 0 = full tab capsule, 1 = a round pill that shows only the selected tab. */
    collapseProgress: () -> Float = { 0f },
    /** Tapping the collapsed pill asks the parent to expand the bar again. */
    onCollapsedClick: () -> Unit = {},
    statisticsShortcuts: List<LiquidGlassMenuItem> = emptyList(),
    /** Expands the statistics tab into [statisticsShortcuts]; horizontal home bar only. */
    statisticsMenu: TabMenuState? = null
) {
    val isDark = LocalIsDarkTheme.current
    val material = currentFloatingBarMaterial()
    val isLiquidGlass = material == FloatingBarMaterial.LiquidGlass
    val isMaterial3 = material == FloatingBarMaterial.Material3
    val flatChrome = usesFlatLumiChrome()
    val colorScheme = MaterialTheme.colorScheme
    val transparency = LocalLiquidGlassTransparency.current
    val reduceTransparency = LocalReduceTransparency.current
    val motionEnabled = LocalMotionEnabled.current
    val density = LocalDensity.current
    val railThickness = floatingTabRailThickness()
    // CJK glyph metrics can exceed the requested line height at accessibility sizes.
    val barHeight = floatingTabBarHeight()
    val accent = AppColors.Accent
    // Automatic backdrop sampling is intentionally disabled. PixelCopy and draw
    // observation both add work to every animated frame on affected devices.
    val adaptiveBackgroundIsDark = isDark
    val toneProgress by animateFloatAsState(
        targetValue = if (adaptiveBackgroundIsDark) 1f else 0f,
        animationSpec = if (motionEnabled) tween(245) else snap(),
        label = "adaptiveTabBarTone"
    )
    val glassShape: Shape = if (vertical) CircleShape else RoundedCornerShape(barHeight / 2)
    val customization = themedControls()
    val customBar = customization?.controlDecoration(AppThemeControl.NavigationBar, glassShape)
    val customSelection = customization?.controlDecoration(AppThemeControl.NavigationSelection, CircleShape)
    val selectionIndicator = customization?.navigationIndicator() ?: AppNavigationIndicator.Default
    val drawGlassIndicator = selectionIndicator == AppNavigationIndicator.Default &&
        (customSelection == null || customSelection.surface == Modifier)
    val tabContentColor = customBar?.ink?.takeUnless { it == Color.Unspecified } ?: when (material) {
        FloatingBarMaterial.LiquidGlass -> lerp(Color(0xFF17171A), Color.White.copy(alpha = 0.92f), toneProgress)
        FloatingBarMaterial.Flat -> AppColors.TextSecondary
        FloatingBarMaterial.Material3 -> colorScheme.onSurfaceVariant
    }
    val tabMaskColor = lerp(Color.White, Color.Black, toneProgress)
    val selectedTabContentColor = customSelection?.ink?.takeOrElse { tabContentColor }
        ?: customBar?.ink?.takeUnless { it == Color.Unspecified } ?: when (material) {
        FloatingBarMaterial.LiquidGlass -> tabContentColor
        FloatingBarMaterial.Flat -> AppColors.TextPrimary
        FloatingBarMaterial.Material3 -> colorScheme.onPrimaryContainer
    }
    val plainIndicatorColor = when (material) {
        FloatingBarMaterial.Material3 -> colorScheme.primaryContainer
        FloatingBarMaterial.Flat -> accent.copy(alpha = if (flatChrome) 0.11f else 0.16f)
        FloatingBarMaterial.LiquidGlass -> Color.Black.copy(alpha = if (isDark) 0.46f else 0.075f)
    }
    // Half the bar height is the capsule's own radius, so growing it into the menu panel keeps one shape.
    val indicatorWash = remember(plainIndicatorColor) {
        Brush.verticalGradient(listOf(
            plainIndicatorColor.copy(alpha = plainIndicatorColor.alpha * 1.12f),
            plainIndicatorColor.copy(alpha = plainIndicatorColor.alpha * 0.88f)
        ))
    }
    val plainSurfaceModifier = if (isLiquidGlass) Modifier else {
        floatingBarPlainSurface(material, glassShape, hazeState, softShadow = true)
    }
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val animationScope = rememberCoroutineScope()
    val horizontalPadding = floatingTabBarStartPadding()
    val endPadding = if (reserveImportButtonSpace) floatingTabBarImportReserve() else horizontalPadding
    val glassBrush = if (isLiquidGlass && isDark) {
        val alpha = 0.42f - transparency * 0.24f
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF2C2C2E).copy(alpha = alpha + 0.10f),
                Color(0xFF111113).copy(alpha = alpha)
            )
        )
    } else if (isLiquidGlass) {
        val alpha = 0.42f - transparency * 0.24f
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = alpha + 0.12f),
                Color(0xFFEAF6FF).copy(alpha = alpha)
            )
        )
    } else if (isDark) {
        // The default bar uses a uniform translucent surface; the liquid glass
        // theme above owns the directional shading and refraction effects.
        SolidColor(Color(0xFF242426).copy(alpha = 0.76f))
    } else {
        SolidColor(Color.White.copy(alpha = 0.80f))
    }
    val fallbackBorderBrush = if (isDark) {
        SolidColor(Color.White.copy(alpha = 0.10f))
    } else {
        SolidColor(Color.Black.copy(alpha = 0.08f))
    }
    val hazeModifier = hazeState?.takeIf { !reduceTransparency }?.let { state ->
        Modifier.hazeChild(state) {
            backgroundColor = if (isDark) Color(0xFF1C1C1E) else Color.White
            tints = listOf(
                HazeTint(
                    if (isLiquidGlass) {
                        if (isDark) Color(0x441C1C1E) else Color.White.copy(alpha = 0.12f)
                    } else if (isDark) Color(0x521C1C1E) else Color(0x5CFFFFFF)
                )
            )
            blurRadius = if (isLiquidGlass) {
                10.dp * (1f - transparency)
            } else {
                36.dp
            }
            noiseFactor = 0.08f
            fallbackTint = HazeTint(
                if (isDark) Color(0xC81C1C1E) else Color(0xCCFFFFFF)
            )
        }
    } ?: Modifier
    val liquidSurfaceColor = (if (isDark) Color(0xFF121214) else Color.White)
        .copy(alpha = navigationGlassScrimAlpha(transparency, isDark))
    val navigation = FloatingGlass.Navigation
    val (fusionRegistration, fused) = fusionMember(navigation.takeIf { isLiquidGlass && liquidGlassBackdrop != null })
    val wash = remember(transparency, isDark, reduceTransparency, liquidSurfaceColor) {
        if (reduceTransparency) SolidColor(liquidSurfaceColor) else navigation.wash(transparency, isDark)
    }
    val tabsBackdrop = rememberLayerBackdrop()
    val combinedTabsBackdrop = if (isLiquidGlass && liquidGlassBackdrop != null) {
        rememberCombinedBackdrop(liquidGlassBackdrop, tabsBackdrop)
    } else {
        null
    }
    val outerGlassModifier = if (isLiquidGlass && liquidGlassBackdrop != null) {
        Modifier.drawBackdrop(
            backdrop = liquidGlassBackdrop,
            shape = { glassShape },
            effects = {
                vibrancy()
                if (reduceTransparency) {
                    if (transparency < 1f) blur((13.dp * (1f - transparency)).toPx())
                } else {
                    blur(navigation.blurRadius(transparency).toPx())
                }
                if (!reduceTransparency) {
                    lens(navigation.lensHeight.toPx(), navigation.lensAmount.toPx())
                }
            },
            highlight = if (LocalLiquidGlassControlEdgeEnabled.current) null else { { liquidGlassHighlight() } },
            shadow = { navigation.shadow },
            onDrawSurface = { drawRect(wash) }
        )
    } else {
        Modifier
            .then(hazeModifier)
            .background(glassBrush)
    }
    val outerOutlineModifier = when {
        isLiquidGlass && LocalLiquidGlassControlEdgeEnabled.current -> Modifier.liquidGlassControlEdge(
            glassShape,
            if (isDark) Color(0xFF121214) else Color.White,
            isDark,
            LocalLiquidGlassControlEdgeForceCanvas.current,
            soft = !reduceTransparency
        )
        isLiquidGlass && liquidGlassBackdrop != null -> Modifier
        isLiquidGlass -> Modifier.border(
            LiquidGlassOutlineWidth,
            liquidGlassFallbackOutlineBrush(),
            glassShape
        )
        else -> Modifier.border(0.8.dp, fallbackBorderBrush, glassShape)
    }

    // The vertical rail is sized here and positioned (with shadow room) by the caller;
    // the horizontal capsule keeps its own centered, inset wrapper.
    val barFrame: @Composable (content: @Composable () -> Unit) -> Unit = if (vertical || !framed) {
        { content -> Box(modifier = modifier) { content() } }
    } else {
        { content ->
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                    .padding(
                        // Leave enough room for the 28dp drop shadow; otherwise the outer
                        // layout bounds clip it and create a hard horizontal seam.
                        top = 32.dp,
                        bottom = 10.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 480.dp)
                        .padding(
                            start = horizontalPadding,
                            end = endPadding
                        )
                ) { content() }
            }
        }
    }

    val tabBarModifier = if (vertical) {
        // One bar-height cell per tab along the rail, as the bottom bar's row is one cell tall.
        Modifier
            .width(railThickness)
            .height(barHeight * tabs.size + 8.dp)
    } else if (!framed) {
        // The home bar sizes the capsule, and the panel it grows into, itself.
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .height(barHeight)
    }
    val menuState = statisticsMenu.takeIf { !vertical && expandedWidth != null && statisticsShortcuts.isNotEmpty() }
    val currentShortcuts by rememberUpdatedState(statisticsShortcuts)
    val shortcutLabel = stringResource(R.string.insights_expand_shortcuts)
    val menuOpen = menuState?.isOpen == true
    val menuVisible = menuState?.isVisible == true
    val menuMorph: () -> Float = { menuState?.morph?.value ?: 0f }
    val menuContentColor = when (material) {
        FloatingBarMaterial.LiquidGlass -> tabContentColor
        FloatingBarMaterial.Flat -> AppColors.TextPrimary
        FloatingBarMaterial.Material3 -> colorScheme.onSurface
    }
    val haptics = LocalHapticFeedback.current
    val menuGeometry = remember(statisticsShortcuts.size, density) {
        with(density) { TabMenuGeometry(statisticsShortcuts.size, TabMenuRowHeight.toPx(), TabMenuPadding.toPx()) }
    }
    val selectShortcut by rememberUpdatedState<(Int) -> Unit> { row ->
        val item = currentShortcuts.getOrNull(row)
        if (item != null && item.enabled) {
            menuState?.close()
            item.onClick()
        }
    }
    if (menuState != null) {
        SideEffect { menuState.rowCount = statisticsShortcuts.size }
        LaunchedEffect(menuState, haptics) {
            snapshotFlow { menuState.highlightedRow }.collect { row ->
                if (row >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
    val barHeightPx = with(density) { barHeight.toPx() }
    val tabBarBody: @Composable BoxScope.(axisLength: Dp) -> Unit = { axisLength ->
            // Keep the original three-column rhythm, with only a subtle inset.
            // "Width" values below run along the tab axis, which is vertical for the rail.
            val contentPadding = 4.dp
            val contentPaddingPx = with(density) { contentPadding.toPx() }
            val collapsible = !vertical && expandedWidth != null
            val layoutWidth = axisLength
            val layoutWidthPx = with(density) { layoutWidth.toPx() }
            val contentWidth = layoutWidth - contentPadding * 2
            val contentWidthPx = with(density) { contentWidth.toPx() }
            val indicatorWidth = contentWidth / tabs.size
            val indicatorWidthPx = with(density) { indicatorWidth.toPx() }
            val indicatorExtraWidth = contentPadding * 2
            val indicatorExtraWidthPx = with(density) { indicatorExtraWidth.toPx() }
            // Tabs always run top to bottom on the rail; only the horizontal bar mirrors for RTL.
            val isLtr = vertical || LocalLayoutDirection.current == LayoutDirection.Ltr
            var currentIndex by remember { mutableIntStateOf(selectedIndex) }
            val currentCollapseProgress by rememberUpdatedState(collapseProgress)
            val itemCollapse: () -> Float = {
                if (collapsible) currentCollapseProgress().coerceIn(0f, 1f) else 0f
            }
            // While collapsing, the full-width tab row slides so the selected tab lands in the
            // middle of the shrinking pill; the other tabs fade out and are clipped by the capsule.
            val collapseShiftPx: () -> Float = {
                val progress = itemCollapse()
                // The home bar narrows the glass around its centre during the menu's brief pinch.
                val pinchShift = -layoutWidthPx * (menuState?.pinch?.value ?: 0f).coerceIn(0f, TabMenuMotion.MaxPinch) / 2f
                pinchShift + if (progress <= 0f) {
                    0f
                } else {
                    val center = contentPaddingPx + (currentIndex + 0.5f) * indicatorWidthPx
                    val selectedCenter = if (isLtr) center else layoutWidthPx - center
                    // The parent narrows the capsule from the expanded width to a circle.
                    val visibleWidthPx = layoutWidthPx + (barHeightPx - layoutWidthPx) * progress
                    progress * (visibleWidthPx / 2f - selectedCenter)
                }
            }
            val collapsed by remember(collapsible) {
                derivedStateOf { collapsible && currentCollapseProgress() > 0.5f }
            }
            val collapsedTrack = if (collapsible) {
                Modifier
                    .wrapContentWidth(AbsoluteAlignment.Left, unbounded = true)
                    .requiredWidth(layoutWidth)
                    .graphicsLayer { translationX = collapseShiftPx() }
            } else {
                Modifier
            }
            val dragState = remember(animationScope, indicatorWidthPx, motionEnabled, isMaterial3) {
                LiquidGlassTabMotionState(
                    animationScope = animationScope,
                    initialValue = selectedIndex.toFloat(),
                    valueRange = 0f..tabs.lastIndex.toFloat(),
                    motionEnabled = motionEnabled,
                    expressive = isMaterial3
                )
            }
            val iconMotions = if (motionEnabled && !vertical && LocalAnimateBottomBarIcons.current) {
                rememberTabIconMotions(currentIndex, dragState)
            } else null
            var panelTravel by remember { mutableFloatStateOf(0f) }
            var panelReturn by remember { mutableStateOf<Job?>(null) }
            val panelOffsetPx by remember(density, contentWidthPx) {
                derivedStateOf {
                    dampedTabPanelOffset(
                        dragDistancePx = panelTravel,
                        panelWidthPx = contentWidthPx,
                        maxOffsetPx = with(density) { 4.dp.toPx() }
                    )
                }
            }
            val interactiveHighlight = remember(
                animationScope,
                dragState,
                indicatorWidthPx,
                isLtr,
                vertical,
                motionEnabled
            ) {
                LiquidGlassTabInteractiveHighlight(
                    animationScope = animationScope,
                    motionEnabled = motionEnabled
                ) { size, _ ->
                    if (vertical) {
                        Offset(
                            x = size.width / 2f,
                            y = (dragState.value + 0.5f) * indicatorWidthPx + panelOffsetPx
                        )
                    } else {
                        Offset(
                            x = if (isLtr) {
                                (dragState.value + 0.5f) * indicatorWidthPx + panelOffsetPx + collapseShiftPx()
                            } else {
                                layoutWidthPx - (dragState.value + 0.5f) * indicatorWidthPx +
                                    panelOffsetPx + collapseShiftPx()
                            },
                            y = size.height / 2f
                        )
                    }
                }
            }

            LaunchedEffect(selectedIndex, dragState) {
                if (selectedIndex != currentIndex) {
                    currentIndex = selectedIndex
                    if (abs(dragState.targetValue - selectedIndex.toFloat()) > 0.001f) {
                        dragState.animateToValue(selectedIndex.toFloat())
                    }
                }
            }

            val direction = if (isLtr) 1f else -1f
            val moveIndicator: (Float) -> Unit = { delta ->
                panelReturn?.cancel()
                panelTravel += delta
                dragState.updateValue(dragState.targetValue + delta / indicatorWidthPx * direction)
            }
            val settleTabDrag: (Boolean) -> Unit = { commit ->
                // Once the menu has opened, the indicator belongs to it until it closes again.
                val menuTookOver = menuState?.isOpen == true
                val target = if (commit && !menuTookOver) {
                    dragState.targetValue.roundToInt().coerceIn(0, tabs.lastIndex)
                } else {
                    currentIndex
                }
                if (!menuTookOver) dragState.animateToValue(target.toFloat())
                panelReturn?.cancel()
                if (motionEnabled && panelTravel != 0f) {
                    panelReturn = animationScope.launch {
                        animate(panelTravel, 0f, animationSpec = spring(1f, 300f, 0.5f)) { value, _ ->
                            panelTravel = value
                        }
                    }
                } else panelTravel = 0f
                if (target != currentIndex) {
                    currentIndex = target
                    currentOnTabSelected(target)
                }
            }
            val updatedMoveIndicator by rememberUpdatedState(moveIndicator)
            val updatedSettleTabDrag by rememberUpdatedState(settleTabDrag)
            val slotAt by rememberUpdatedState<(Offset) -> Int> { point ->
                if (point.y < 0f || point.y >= barHeightPx || point.x < 0f || point.x >= layoutWidthPx) -1
                else {
                    val x = if (isLtr) point.x else layoutWidthPx - point.x
                    ((x - contentPaddingPx) / indicatorWidthPx).toInt().coerceIn(tabs.indices)
                }
            }
            if (menuState != null) SideEffect {
                menuState.onOpened = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    // The indicator stays where the finger left it and rises from there into the list.
                    panelReturn?.cancel()
                    if (motionEnabled && panelTravel != 0f) {
                        panelReturn = animationScope.launch {
                            animate(panelTravel, 0f, animationSpec = spring(1f, 300f, 0.5f)) { value, _ ->
                                panelTravel = value
                            }
                        }
                    } else {
                        panelTravel = 0f
                    }
                }
                menuState.onClosed = { dragState.animateToValue(currentIndex.toFloat()) }
            }
            val canTapStatistics = rememberUpdatedState(
                menuState != null && currentIndex == tabs.lastIndex && !collapsed && !menuVisible
            )
            val slideOnTap = isLiquidGlass && !vertical
            val deferPrismPress by rememberUpdatedState(slideOnTap || canTapStatistics.value)
            val menuGestureModifier = if (menuState != null) {
                Modifier.tabMenuGestures(
                    state = menuState,
                    canOpen = { itemCollapse() <= 0f && menuMorph() < 0.01f && currentShortcuts.isNotEmpty() },
                    inTriggerSlot = { slotAt(it) == tabs.lastIndex },
                    tapOpensMenu = { canTapStatistics.value },
                    geometry = { menuGeometry },
                    onSelect = { selectShortcut(it) }
                )
            } else {
                Modifier
            }
            // 0 = indicator on its tab, 1 = indicator on a menu row.
            val menuBlend: () -> Float = { if (menuState == null) 0f else smoothstep(0f, 0.75f, menuMorph()) }

            val prismTrack = Modifier
                .then(
                    if (vertical) Modifier.height(indicatorWidth + indicatorExtraWidth).fillMaxWidth()
                    else Modifier.width(indicatorWidth + indicatorExtraWidth).fillMaxHeight()
                )
            val prismPosition = { panelOffset: Float ->
                val leadingEdge = if (isLtr) {
                    contentPaddingPx - indicatorExtraWidthPx / 2f + dragState.value * indicatorWidthPx
                } else {
                    contentPaddingPx + contentWidthPx - (dragState.value + 1f) * indicatorWidthPx -
                        indicatorExtraWidthPx / 2f
                }
                val position = (leadingEdge + panelOffset + collapseShiftPx()).roundToInt()
                if (vertical) IntOffset(0, position) else IntOffset(position, 0)
            }
            // On its tab the indicator is opaque; on the menu it only shows over a targeted row.
            val prismFade = Modifier.graphicsLayer {
                val blend = menuBlend()
                val menuAlpha = if (menuState == null || blend <= 0f) 1f
                    else 1f + (menuState.rowVisibility.value - 1f) * blend
                alpha = (1f - itemCollapse()) * menuAlpha
            }
            // Sizes and places the indicator from animated values, so moving it only re-lays out
            // this node. With the menu it morphs from its tab cell into the highlighted row.
            val prismPlacement: (panelOffset: () -> Float) -> Modifier = { panelOffset ->
                if (vertical || menuState == null) {
                    prismTrack.offset { prismPosition(panelOffset()) }
                } else {
                    Modifier.layout { measurable, constraints ->
                        val boxWidth = constraints.maxWidth.toFloat()
                        val boxHeight = constraints.maxHeight.toFloat()
                        var x = prismPosition(panelOffset()).x.toFloat()
                        var y = boxHeight - barHeightPx
                        var width = indicatorWidthPx + indicatorExtraWidthPx
                        var height = barHeightPx
                        val blend = menuBlend()
                        if (blend > 0f) {
                            // The indicator's own 4dp padding finishes the highlight's inset.
                            val edge = (TabMenuHighlightInset - 4.dp).toPx()
                            val rowHeight = TabMenuRowHeight.toPx()
                            val rowY = boxHeight - menuGeometry.panelHeight + TabMenuPadding.toPx() +
                                menuState.rowIndicator.value * rowHeight
                            x += (edge - x) * blend
                            y += (rowY - y) * blend
                            width += (boxWidth - edge * 2f - width) * blend
                            height += (rowHeight - height) * blend
                        }
                        val placeable = measurable.measure(
                            Constraints.fixed(width.roundToInt().coerceAtLeast(0), height.roundToInt().coerceAtLeast(0))
                        )
                        layout(placeable.width, placeable.height) {
                            placeable.place(x.roundToInt(), y.roundToInt())
                        }
                    }
                }
            }
            // Tabs give way to the rows as the capsule grows.
            val tabsMenuFade = if (menuState != null) {
                Modifier.graphicsLayer {
                    val visible = tabMenuTabsAlpha(menuMorph())
                    alpha = visible
                    val scale = 0.94f + 0.06f * visible
                    scaleX = scale
                    scaleY = scale
                }
            } else {
                Modifier
            }
            val menuRows: @Composable BoxScope.(accessible: Boolean) -> Unit = { accessible ->
                if (menuState != null && menuVisible) {
                    Box(Modifier.matchParentSize().clip(glassShape)) {
                        TabMenuRows(
                            items = statisticsShortcuts,
                            contentColor = menuContentColor,
                            morph = menuMorph,
                            accessible = accessible,
                            onSelect = { selectShortcut(it) },
                            // Anchored to the bottom edge so rows hold still while the glass grows.
                            modifier = Modifier
                                .fillMaxWidth()
                                .wrapContentHeight(Alignment.Bottom, unbounded = true)
                                .requiredHeight(tabMenuPanelHeight(statisticsShortcuts.size))
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxSize().then(menuGestureModifier)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(fusionRegistration)
                    .graphicsLayer {
                        val barLength = if (vertical) size.height else size.width
                        if (vertical) translationY = panelOffsetPx else translationX = panelOffsetPx
                        val scale = if (motionEnabled && barLength > 0f) {
                            1f + 16.dp.toPx() / barLength * dragState.pressProgress
                        } else {
                            1f
                        }
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(
                        when {
                            fused -> Modifier.clip(glassShape)
                            !isLiquidGlass -> plainSurfaceModifier
                            liquidGlassBackdrop != null -> outerGlassModifier.then(outerOutlineModifier)
                            else -> Modifier.clip(glassShape).then(outerGlassModifier).then(outerOutlineModifier)
                        }
                    )
                    .then(if (isLiquidGlass && !fused) interactiveHighlight.modifier else Modifier)
            ) {
            if (material == FloatingBarMaterial.Flat && !flatChrome) Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(glassShape)
                    .background(
                        tabMaskColor.copy(
                            alpha = (
                                0.20f * (1f - toneProgress) + 0.16f * toneProgress
                                )
                        )
                    )
            )

            if (customBar != null) Box(Modifier.matchParentSize().then(customBar.surface))

            if (combinedTabsBackdrop == null || !drawGlassIndicator) {
                val indicatorSurface = if (selectionIndicator == AppNavigationIndicator.Dot) {
                    Modifier.drawBehind {
                        val radius = 2.dp.toPx()
                        val center = if (vertical) Offset(size.width - radius, size.height / 2)
                            else Offset(size.width / 2, size.height - radius)
                        drawCircle(customSelection?.fill?.takeOrElse { selectedTabContentColor } ?: selectedTabContentColor, radius, center)
                    }
                } else if (isMaterial3 && selectionIndicator == AppNavigationIndicator.Default) {
                    Modifier.drawBehind {
                        val press = if (motionEnabled) dragState.pressProgress.coerceIn(0f, 1f) else 0f
                        val radius = size.minDimension * (0.5f - 0.23f * press)
                        drawRoundRect(
                            color = lerp(plainIndicatorColor, colorScheme.secondaryContainer, press * 0.6f),
                            cornerRadius = CornerRadius(radius)
                        )
                    }
                } else Modifier.clip(CircleShape).background(plainIndicatorColor)
                Box(prismPlacement { 0f }.then(prismFade).padding(4.dp).then(indicatorSurface)
                    .then(if (selectionIndicator == AppNavigationIndicator.Dot) Modifier else customSelection?.surface ?: Modifier))
            }
            // The tab row keeps its height at the bottom edge while the capsule grows upward.
            val tabStrip = if (vertical) Modifier else {
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(barHeight)
            }
            FixedTabItems(
                currentIndex = currentIndex,
                iconMotions = iconMotions,
                contentPadding = contentPadding,
                contentColor = tabContentColor,
                selectedContentColor = selectedTabContentColor,
                onTabSelected = { index ->
                    if (index != currentIndex) {
                        currentIndex = index
                        if (slideOnTap) dragState.slideToValue(index.toFloat())
                        else dragState.animateToValue(index.toFloat())
                        currentOnTabSelected(index)
                    } else if (canTapStatistics.value) {
                        menuState?.open()
                    }
                },
                liquidGlass = true,
                interactive = !collapsed && !menuVisible,
                vertical = vertical,
                shortcutAction = if (menuState != null && !collapsed) ({
                    menuState.open()
                    true
                }) else null,
                shortcutLabel = shortcutLabel,
                collapse = itemCollapse,
                modifier = tabStrip.then(tabsMenuFade).then(collapsedTrack)
            )
            menuRows(true)
            }

            if (isLiquidGlass && liquidGlassBackdrop != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .then(
                            if (vertical) {
                                Modifier.fillMaxHeight().width(railThickness - 8.dp)
                            } else if (menuState != null) {
                                // Covers the whole panel so menu rows also read through the lens.
                                Modifier.fillMaxSize()
                            } else {
                                Modifier.fillMaxWidth().height(barHeight - 8.dp)
                            }
                        )
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer {
                            if (vertical) translationY = panelOffsetPx else translationX = panelOffsetPx
                        }
                        .drawBackdrop(
                            backdrop = liquidGlassBackdrop,
                            shape = { glassShape },
                            effects = {
                                val progress = dragState.pressProgress
                                vibrancy()
                                if (transparency < 1f) {
                                    blur((6.dp * (1f - transparency)).toPx())
                                }
                                if (!reduceTransparency) {
                                    lens(
                                        16.dp.toPx() * progress,
                                        20.dp.toPx() * progress
                                    )
                                }
                            },
                            highlight = null,
                            shadow = null,
                            onDrawSurface = { drawRect(wash) }
                        )
                        .then(interactiveHighlight.modifier)
                ) {
                    if (customBar != null) Box(Modifier.matchParentSize().then(customBar.surface))
                    FixedTabItems(
                        currentIndex = currentIndex,
                        iconMotions = iconMotions,
                        contentPadding = contentPadding,
                        contentColor = tabContentColor,
                        selectedContentColor = selectedTabContentColor,
                        onTabSelected = {},
                        liquidGlass = true,
                        interactive = false,
                        vertical = vertical,
                        collapse = itemCollapse,
                        modifier = (if (menuState != null) {
                            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(barHeight)
                        } else {
                            Modifier
                        }).then(tabsMenuFade).then(collapsedTrack),
                        itemScale = {
                            if (motionEnabled) {
                                1f + 0.2f * dragState.pressProgress
                            } else {
                                1f
                            }
                        }
                    )
                    menuRows(false)
                }
            }

            run {
                val prismGestureModifier = prismPlacement { panelOffsetPx }
                    .then(prismFade)
                    .padding(4.dp)
                    .then(interactiveHighlight.gestureModifier { deferPrismPress })
                    .then(
                        if (menuOpen) Modifier else Modifier.liquidGlassTabDrag(
                            state = dragState,
                            deferPress = { deferPrismPress },
                            onDrag = { _, dragAmount -> moveIndicator(if (vertical) dragAmount.y else dragAmount.x) },
                            onDragEnd = { settleTabDrag(true) },
                            onDragCancel = { settleTabDrag(true) }
                        )
                    )
                val prismVisualModifier = if (combinedTabsBackdrop != null && drawGlassIndicator) {
                    Modifier.drawBackdrop(
                        backdrop = combinedTabsBackdrop,
                        shape = { CircleShape },
                        effects = {
                            val opticalProgress =
                                if (motionEnabled) dragState.pressProgress else 0f
                            if (!reduceTransparency) {
                                lens(
                                    14.dp.toPx() * opticalProgress,
                                    18.dp.toPx() * opticalProgress,
                                    chromaticAberration = opticalProgress > 0.05f
                                )
                            }
                        },
                        highlight = null,
                        shadow = {
                            Shadow(alpha = dragState.pressProgress)
                        },
                        innerShadow = {
                            val progress = dragState.pressProgress
                            InnerShadow(radius = 8.dp * progress, alpha = progress)
                        },
                        layerBlock = {
                            scaleX = dragState.scaleX
                            scaleY = dragState.scaleY
                            val gap = if (vertical || !motionEnabled) 0f else dragState.edgeGap
                            translationX = gap * indicatorWidthPx * (if (isLtr) -.5f else .5f)
                            scaleX *= 1f + abs(gap) * indicatorWidthPx / size.width.coerceAtLeast(1f)
                            val velocity = abs(dragState.velocity) / 10f
                            // Stretch along the direction of travel, squash across it.
                            if (vertical) {
                                scaleY /= 1f - (velocity * 0.75f).coerceIn(-0.2f, 0.2f)
                                scaleX *= 1f - (velocity * 0.25f).coerceIn(-0.2f, 0.2f)
                            } else {
                                scaleX /= 1f - (velocity * 0.75f).coerceIn(-0.2f, 0.2f)
                                scaleY *= 1f - (velocity * 0.25f).coerceIn(-0.2f, 0.2f)
                            }
                        },
                        onDrawSurface = {
                            val progress = dragState.pressProgress
                            drawRect(
                                brush = indicatorWash,
                                alpha = 1f - progress
                            )
                            drawRect(Color.Black, alpha = 0.03f * progress)
                        }
                    )
                } else Modifier
                val movingPrism by remember(dragState) {
                    derivedStateOf { dragState.pressProgress > .01f || abs(dragState.edgeGap) > .002f }
                }
                val prismSamplingScale = tabPrismSamplingScale(
                    vertical, LocalSelectedLiquidGlassSamplingQuality.current,
                    vertical && (LocalReduceMainTabGlassSampling.current ||
                        (movingPrism && motionEnabled && !reduceTransparency))
                )
                CompositionLocalProvider(LocalBackdropSamplingScale provides prismSamplingScale) {
                    Box(modifier = prismGestureModifier.then(prismVisualModifier))
                }
            }

            if (menuState != null) {
                // A small, faint chevron beside the selected statistics tab hints that it expands.
                val chevronShown = currentIndex == tabs.lastIndex && !collapsed && !menuOpen
                val chevronAlpha = animateFloatAsState(
                    targetValue = if (chevronShown) 1f else 0f,
                    animationSpec = if (motionEnabled) tween(if (chevronShown) 310 else 205) else snap(),
                    label = "statisticsChevron"
                )
                val chevronColor = tabContentColor.copy(alpha = 0.3f)
                // Pointer input on the capsule covers the whole selected statistics slot.
                val chevronWidthPx = indicatorWidthPx * 0.5f + contentPaddingPx
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset {
                            val left = if (isLtr) layoutWidthPx - chevronWidthPx else 0f
                            IntOffset((left + collapseShiftPx() + panelOffsetPx).roundToInt(), 0)
                        }
                        .layout { measurable, _ ->
                            val width = chevronWidthPx.roundToInt()
                            val height = barHeightPx.roundToInt()
                            val placeable = measurable.measure(Constraints.fixed(width, height))
                            layout(width, height) { placeable.place(0, 0) }
                        }
                        .then(
                            if (chevronShown) Modifier.semantics {
                                contentDescription = shortcutLabel
                                role = Role.Button
                                onClick {
                                    menuState.open()
                                    true
                                }
                            } else Modifier
                        )
                        .graphicsLayer {
                            val shown = chevronAlpha.value
                            alpha = shown * tabMenuTabsAlpha(menuMorph())
                            translationY = (1f - shown) * 3.dp.toPx()
                        }
                        .drawBehind {
                            // A short, rounded chevron: a sturdy stroke, but quiet in colour.
                            val stroke = 2.dp.toPx()
                            val halfWidth = 4.dp.toPx()
                            val rise = 2.5.dp.toPx()
                            // The inner edge of this box is the statistics icon's centerline.
                            val centerFromIcon = 24.dp.toPx().coerceAtMost((size.width - 8.dp.toPx()).coerceAtLeast(0f))
                            val centerX = if (isLtr) centerFromIcon else size.width - centerFromIcon
                            val centerY = size.height / 2f
                            drawLine(chevronColor, Offset(centerX - halfWidth, centerY + rise), Offset(centerX, centerY - rise), stroke, StrokeCap.Round)
                            drawLine(chevronColor, Offset(centerX, centerY - rise), Offset(centerX + halfWidth, centerY + rise), stroke, StrokeCap.Round)
                        }
                )
            }

            if (collapsed) {
                // The collapsed pill is one button: it expands the bar instead of switching tabs.
                val expandLabel = stringResource(R.string.home_bar_expand)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(glassShape)
                        .semantics { contentDescription = expandLabel }
                        .clickable(onClick = onCollapsedClick)
                )
            }

            }
    }
    barFrame {
        if (!vertical && expandedWidth != null) {
            Box(tabBarModifier) { tabBarBody(expandedWidth) }
        } else {
            BoxWithConstraints(tabBarModifier) { tabBarBody(if (vertical) maxHeight else maxWidth) }
        }
    }
}


@Composable
private fun tabLabelStyle() =
    LocalTextStyle.current.copy(fontSize = TabLabelFontSize, lineHeight = TabLabelLineHeight, fontWeight = FontWeight.Medium)

private val TabLabelFontSize = 10.sp
private val TabLabelLineHeight = 12.sp

/** Cross-axis size of the vertical tab rail: the widest tab label must fit without ellipsis. */
@Composable
internal fun floatingTabRailThickness(): Dp {
    val labelMeasurer = rememberTextMeasurer()
    val labelStyle = tabLabelStyle()
    val density = LocalDensity.current
    val widestLabelPx = tabs.maxOf { tab ->
        labelMeasurer.measure(tabTitle(tab), labelStyle, maxLines = 1, softWrap = false).size.width
    }
    // 4dp content inset + 5dp item inset on each side, plus room for the pressed prism.
    return maxOf(LiquidTabBarHeight, with(density) { widestLabelPx.toDp() } + 26.dp)
}

/** Space the vertical rail claims from the start edge of the window, including its margin. */
@Composable
internal fun verticalTabRailReserve(): Dp =
    VERTICAL_TAB_RAIL_START_PADDING + maxOf(floatingTabRailThickness(), LiquidTabBarHeight) +
        VERTICAL_TAB_RAIL_CONTENT_GAP

/** Gap between the window's start edge and the floating vertical rail. */
internal val VERTICAL_TAB_RAIL_START_PADDING = 16.dp
private val VERTICAL_TAB_RAIL_CONTENT_GAP = 8.dp

/**
 * Where the main tab pages must leave room for navigation chrome. The bottom bar keeps the
 * pages' own bottom spacing; the side rail asks for start padding instead.
 */
data class MainNavigationInsets(
    val start: Dp = 0.dp,
    val bottomBar: Boolean = true,
    /** Extra bottom room for the listening mini player while it is shown above the tabs. */
    val bottomAccessory: Dp = 0.dp
)

val LocalMainNavigationInsets = staticCompositionLocalOf { MainNavigationInsets() }

/** Import button beside the tab capsule, with an expressive press shape in Material 3. */
@Composable
fun FloatingImportButton(
    onClick: () -> Unit,
    liquidGlassBackdrop: Backdrop?,
    hazeState: HazeState?,
    modifier: Modifier = Modifier
) {
    val material = currentFloatingBarMaterial()
    if (material == FloatingBarMaterial.LiquidGlass && liquidGlassBackdrop != null) {
        LiquidGlassImportButton(onClick = onClick, liquidGlassBackdrop = liquidGlassBackdrop, modifier = modifier)
        return
    }
    val expressive = material == FloatingBarMaterial.Material3
    val scheme = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motionEnabled = LocalMotionEnabled.current
    val press by animateFloatAsState(
        targetValue = if (expressive && pressed) 1f else 0f,
        animationSpec = if (expressive && motionEnabled) spring(dampingRatio = 0.76f, stiffness = if (pressed) 680f else 390f) else snap(),
        label = "importButtonShape"
    )
    val pressFraction = press.coerceIn(0f, 1f)
    val shape = RoundedCornerShape((50f - 26f * pressFraction).roundToInt())
    val surface = if (expressive) {
        Modifier.softNavigationShadow({ shape }, LocalIsDarkTheme.current, elevation = 8.dp)
            .clip(shape)
            .background(lerp(scheme.primaryContainer, scheme.secondaryContainer, pressFraction * 0.65f))
    } else {
        floatingBarPlainSurface(material, CircleShape, hazeState, softShadow = true)
    }
    val decoration = themedControls()?.controlDecoration(AppThemeControl.Import, shape)
    val outline = if (decoration?.outline == true) Modifier.border(1.dp, AppColors.Divider, shape) else Modifier
    val defaultInk = if (expressive) scheme.onPrimaryContainer else AppColors.TextPrimary
    val contentColor = decoration?.ink?.takeOrElse { defaultInk } ?: defaultInk
    val label = stringResource(R.string.import_books)
    Box(
        modifier = modifier
            .size(LiquidTabBarHeight)
            .then(surface)
            .then(decoration?.surface ?: Modifier)
            .then(outline)
            .clickable(
                interactionSource = interactions,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClickLabel = label,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = LumiSymbols.add,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(LiquidImportIconSize)
        )
    }
}

internal fun dampedTabPanelOffset(
    dragDistancePx: Float,
    panelWidthPx: Float,
    maxOffsetPx: Float
): Float {
    if (panelWidthPx <= 0f || maxOffsetPx <= 0f) return 0f
    val fraction = (dragDistancePx / panelWidthPx).coerceIn(-1f, 1f)
    return maxOffsetPx * fraction.sign * EaseOut.transform(abs(fraction))
}

@Composable
fun LiquidGlassImportButton(
    onClick: () -> Unit,
    liquidGlassBackdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val transparency = LocalLiquidGlassTransparency.current
    val surfaceColor = (if (isDark) Color.Black else Color.White)
        .copy(alpha = navigationGlassScrimAlpha(transparency, isDark))
    val decoration = themedControls()?.controlDecoration(AppThemeControl.Import, CircleShape)
    val defaultInk = if (isDark) Color.White.copy(alpha = 0.92f) else Color(0xFF17171A)
    val contentColor = decoration?.ink?.takeOrElse { defaultInk } ?: defaultInk

    LiquidGlassSurface(
        controlEdge = decoration?.outline != false,
        shape = CircleShape,
        fallbackColor = if (isDark) Color(0xFF121214) else Color.White,
        backdrop = liquidGlassBackdrop,
        contentScrimColor = surfaceColor,
        floatingGlass = FloatingGlass.Navigation,
        modifier = modifier.size(LiquidTabBarHeight),
        onClick = onClick,
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = if (decoration == null) Modifier else Modifier.size(LiquidTabBarHeight).then(decoration.surface),
            contentAlignment = Alignment.Center
        ) {
            ControlIcon(LumiSymbols.add, stringResource(R.string.import_books), tint = contentColor,
                modifier = Modifier.size(LiquidImportIconSize))
        }
    }
}

@Composable
private fun FixedTabItems(
    currentIndex: Int,
    iconMotions: List<TabIconMotion>?,
    contentPadding: androidx.compose.ui.unit.Dp,
    contentColor: Color,
    selectedContentColor: Color,
    onTabSelected: (Int) -> Unit,
    liquidGlass: Boolean = true,
    interactive: Boolean = true,
    vertical: Boolean = false,
    itemScale: () -> Float = { 1f },
    shortcutAction: (() -> Boolean)? = null,
    shortcutLabel: String = "",
    collapse: () -> Float = { 0f },
    modifier: Modifier = Modifier
) {
    val item: @Composable (index: Int, tab: TabItem, itemModifier: Modifier) -> Unit = { index, tab, itemModifier ->
        TabItemView(
            tab = tab,
            iconMotion = iconMotions?.get(index),
            isSelected = index == currentIndex,
            liquidGlass = liquidGlass,
            contentColor = contentColor,
            selectedContentColor = selectedContentColor,
            interactive = interactive,
            vertical = vertical,
            itemScale = itemScale,
            onShortcut = shortcutAction.takeIf { index == tabs.lastIndex },
            shortcutLabel = shortcutLabel,
            collapse = collapse,
            onClick = { onTabSelected(index) },
            modifier = itemModifier
        )
    }
    if (vertical) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(vertical = contentPadding),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tabs.forEachIndexed { index, tab -> item(index, tab, Modifier.weight(1f)) }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = contentPadding),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab -> item(index, tab, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TabItemView(
    tab: TabItem,
    iconMotion: TabIconMotion?,
    isSelected: Boolean,
    liquidGlass: Boolean,
    contentColor: Color,
    selectedContentColor: Color,
    interactive: Boolean = true,
    vertical: Boolean = false,
    itemScale: () -> Float = { 1f },
    collapse: () -> Float = { 0f },
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onShortcut: (() -> Boolean)? = null,
    shortcutLabel: String = ""
) {
    if (liquidGlass) {
        val showLabel = vertical || LocalShowBottomBarLabels.current
        Column(
            modifier = modifier
                .fillMaxSize()
                // Inset across the bar, matching the prism's 4dp gutter on either axis.
                .then(if (vertical) Modifier.padding(horizontal = 4.dp) else Modifier.padding(vertical = 4.dp))
                .clip(CircleShape)
                .semantics {
                    role = Role.Tab
                    if (onShortcut != null) onLongClick(label = shortcutLabel, action = onShortcut)
                    selected = isSelected
                    if (interactive) testTagsAsResourceId = true
                    onClick {
                        onClick()
                        true
                    }
                }
                .then(if (interactive) Modifier.testTag(tab.testTag) else Modifier)
                .then(
                    if (interactive) {
                        Modifier.clickable(
                            indication = null,
                            interactionSource = iconMotion?.interaction ?: remember { MutableInteractionSource() }
                        ) { onClick() }
                    } else {
                        Modifier
                    }
                )
                .graphicsLayer {
                    val scale = itemScale()
                    scaleX = scale
                    scaleY = scale
                    // Collapsed: only the selected tab's icon remains in the round pill.
                    if (!isSelected) alpha = 1f - collapse()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NavigationTabIcon(
                tab = tab,
                motion = iconMotion,
                selected = isSelected,
                contentDescription = tabTitle(tab),
                tint = if (isSelected) selectedContentColor else contentColor,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer { translationY = if (showLabel) collapse() * CollapsedIconDrop.toPx() else 0f }
            )
            if (showLabel) {
                Spacer(Modifier.height(2.dp))
                androidx.compose.material3.Text(
                    modifier = Modifier.graphicsLayer { alpha = 1f - collapse() },
                    text = tabTitle(tab),
                    color = if (isSelected) selectedContentColor else contentColor,
                    fontSize = TabLabelFontSize,
                    fontWeight = FontWeight.Medium,
                    lineHeight = TabLabelLineHeight,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1
                )
            }
        }
        return
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(AppRoundedCornerShape(16.dp))
            .semantics { testTagsAsResourceId = true }
            .testTag(tab.testTag)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(AppRoundedCornerShape(12.dp))
                .background(
                    if (isSelected) AppColors.Accent.copy(alpha = 0.16f)
                    else Color.Transparent
                ),
            contentAlignment = Alignment.Center
        ) {
            NavigationTabIcon(
                tab = tab,
                selected = isSelected,
                contentDescription = null,
                tint = if (isSelected) selectedContentColor else contentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun NavigationTabIcon(
    tab: TabItem, selected: Boolean, contentDescription: String?, tint: Color, modifier: Modifier,
    motion: TabIconMotion? = null
) {
    val custom = themedControls()?.navigationIcon(tabs.indexOf(tab), selected)
    val image = custom?.image
    if (image != null) {
        Image(image, contentDescription, modifier)
    } else {
        val icon = custom?.vector ?: tab.icons.resolve(selected)
        val animated = if (motion != null && custom == null) modifier.animateTabIcon(tab, motion, tint) else modifier
        ControlIcon(icon, contentDescription, tint = tint, modifier = animated)
    }
}

/** Keep refraction of the bottom tab icons sharp independently of the frosted tray. */
internal fun tabPrismSamplingScale(
    vertical: Boolean,
    quality: LiquidGlassSamplingQuality?,
    reduceSampling: Boolean
): Float = when {
    !vertical -> LiquidGlassSamplingQuality.ORIGINAL.scale
    reduceSampling -> com.huangder.lumibooks.ui.animation.VisualMotion.MovingGlassScale
    else -> quality?.tabPrismScale ?: 1f
}
