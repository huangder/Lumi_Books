package com.huangder.lumibooks.ui.space.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.components.AppSheetGrabber
import com.huangder.lumibooks.ui.components.AppSheetHeader
import com.huangder.lumibooks.ui.components.ConfigurableBottomSheetBackHandler
import com.huangder.lumibooks.ui.components.LiquidGlassSheetContainer
import com.huangder.lumibooks.ui.components.adaptiveSheetFrame
import com.huangder.lumibooks.ui.components.animateBottomSheetIn
import com.huangder.lumibooks.ui.components.animateBottomSheetOut
import com.huangder.lumibooks.ui.components.materialBottomSheetMotion
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppPresentation
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled

/** How much of the sheet stays visible while something is dragged out of it over the wall. */
private val DragAwayPeek = 18.dp
/** A downward drag on the header past this share of the sheet height (or a fling) closes it. */
private const val DISMISS_FRACTION = 0.22f
private const val DISMISS_VELOCITY = 1400f

/**
 * Shared frame of the handbook's "add" sheets (stickers, text, notes, photos), built from the
 * app's own in-window sheet pieces so they look and move like every other sheet:
 * [LiquidGlassSheetContainer] (glass with its standard readable veil, or the opaque card sheet),
 * [adaptiveSheetFrame] (tablet card), [materialBottomSheetMotion] with
 * [animateBottomSheetIn]/[animateBottomSheetOut], [ConfigurableBottomSheetBackHandler],
 * [AppSheetGrabber] and [AppSheetHeader].
 *
 * Fills its parent. Back, scrim taps, the close button and dragging the header down call
 * [onDismiss]; the parent then sets [visible] to false and the sheet plays its exit. The sheet
 * wraps its content up to [maxHeightFraction] of the parent (grown by the keyboard height so the
 * input stays in view). [away] (0..1) slides it almost out of sight while the parent drags
 * something over the wall. [glass] is the wall's backdrop in the liquid glass theme.
 */
@Composable
internal fun SpaceSheetScaffold(
    visible: Boolean,
    title: String,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeightFraction: Float = 0.85f,
    away: () -> Float = { 0f },
    onHidden: () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    headerActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val eInk = colors.eInk || LocalEInkMode.current
    val motion = LocalMotionEnabled.current && !eInk
    // 1 = hidden below the screen, 0 = shown; same convention as the app's other sheets.
    val sheetOffset = remember { Animatable(1f) }
    var drag by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            drag = 0f
            if (eInk) sheetOffset.snapTo(0f) else sheetOffset.animateBottomSheetIn()
        } else {
            if (eInk) sheetOffset.snapTo(1f) else sheetOffset.animateBottomSheetOut()
            onHidden()
        }
    }
    val visibleState = rememberUpdatedState(visible)
    val dismissState = rememberUpdatedState(onDismiss)
    val present by remember { derivedStateOf { visibleState.value || sheetOffset.value < 1f } }
    val predictiveBackProgress = ConfigurableBottomSheetBackHandler(enabled = visible) { dismissState.value() }
    if (!present) return

    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val maxSheetHeight = (maxHeight * maxHeightFraction + imeBottom)
            .coerceAtMost(maxHeight - statusTop - AppSpace.sm)
        var sheetPx by remember { mutableFloatStateOf(0f) }

        // Scrim, as in the app's other in-window sheets.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (1f - away()).coerceIn(0f, 1f) }
                .background(AppColors.Scrim.copy(alpha = 0.20f * (1f - sheetOffset.value.coerceIn(0f, 1f))))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    if (visibleState.value) dismissState.value()
                }
        )

        LiquidGlassSheetContainer(
            modifier = adaptiveSheetFrame(maxHeight = maxSheetHeight)
                .onSizeChanged { sheetPx = it.height.toFloat() }
                .graphicsLayer {
                    val aside = away() * (size.height - navBottom.toPx() - DragAwayPeek.toPx()).coerceAtLeast(0f)
                    translationY = aside + drag
                }
                .materialBottomSheetMotion(sheetOffset.value, predictiveBackProgress),
            contentModifier = Modifier
                .imePadding()
                .navigationBarsPadding(),
            fallbackColor = AppColors.CardBg,
            shape = AppRoundedCornerShape(topStart = AppPresentation.SheetCorner, topEnd = AppPresentation.SheetCorner),
            backdrop = glass
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    // Swallow taps on the sheet so they never reach the scrim.
                    .pointerInput(Unit) { detectTapGestures { } }
            ) {
                val dragState = rememberDraggableState { delta -> drag = (drag + delta).coerceAtLeast(0f) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            dragState, Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (drag > sheetPx * DISMISS_FRACTION || velocity > DISMISS_VELOCITY) {
                                    dismissState.value()
                                } else if (motion) {
                                    animate(drag, 0f, velocity) { v, _ -> drag = v }
                                } else {
                                    drag = 0f
                                }
                            }
                        )
                        .padding(bottom = AppSpace.sm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AppSheetGrabber()
                    AppSheetHeader(
                        title = title,
                        onClose = onDismiss,
                        modifier = Modifier.padding(horizontal = ComposerSidePad),
                        actions = headerActions
                    )
                }
                Column(Modifier.fillMaxWidth().weight(1f, fill = false)) { content() }
                if (bottomBar != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = ComposerSidePad, end = ComposerSidePad, top = AppSpace.sm, bottom = AppSpace.md)
                    ) { bottomBar() }
                }
            }
        }
    }
}
