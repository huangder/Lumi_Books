package com.huangder.lumibooks.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.animation.core.animateFloatAsState
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import androidx.compose.animation.core.FastOutLinearInEasing
import com.huangder.lumibooks.ui.animation.VisualMotion.delayMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.huangder.lumibooks.ui.theme.AppPresentation
import com.huangder.lumibooks.ui.theme.AppSurfaceRole
import com.huangder.lumibooks.ui.theme.AppType
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class LiquidGlassDialogSpec(
    val id: Any,
    val onDismissRequest: () -> Unit,
    val backdrop: Backdrop?,
    val shape: Shape,
    val modifier: Modifier,
    val alignment: Alignment,
    val contentScrimColor: Color,
    val backgroundScrimColor: Color,
    val fallbackBlurRadius: androidx.compose.ui.unit.Dp,
    val transparencyOverride: Float?,
    val properties: DialogProperties,
    val maxWidth: Dp,
    /** A bottom sheet presented as a centered card on tablets. */
    val cardSheet: Boolean = false,
    val quickEntrance: Boolean = false,
    val content: @Composable BoxScope.() -> Unit
)

class LiquidGlassDialogHostState internal constructor(
    private val scope: CoroutineScope
) {
    private var clearJob: Job? = null
    private var revealJob: Job? = null
    private var closingId: Any? = null
    internal var dialogs by mutableStateOf<List<LiquidGlassDialogSpec>>(emptyList())
        private set
    internal val spec: LiquidGlassDialogSpec?
        get() = dialogs.lastOrNull()
    internal var visible by mutableStateOf(false)
        private set

    internal fun show(dialogSpec: LiquidGlassDialogSpec) {
        clearJob?.cancel()
        closingId?.let(::removeClosedDialog)
        val wasEmpty = dialogs.isEmpty()
        val existingIndex = dialogs.indexOfFirst { it.id === dialogSpec.id }
        dialogs = if (existingIndex >= 0) {
            dialogs.toMutableList().also { it[existingIndex] = dialogSpec }
        } else {
            dialogs + dialogSpec
        }
        if (wasEmpty && !dialogSpec.quickEntrance) {
            visible = false
            revealJob?.cancel()
            revealJob = scope.launch {
                delay(16)
                if (dialogs.any { it.id === dialogSpec.id }) visible = true
            }
        } else {
            revealJob?.cancel()
            visible = true
        }
    }

    internal fun update(dialogSpec: LiquidGlassDialogSpec) {
        val index = dialogs.indexOfFirst { it.id === dialogSpec.id }
        if (index >= 0 && closingId !== dialogSpec.id && dialogs[index] != dialogSpec) {
            dialogs = dialogs.toMutableList().also { it[index] = dialogSpec }
        }
    }

    internal fun hide(id: Any) {
        val index = dialogs.indexOfFirst { it.id === id }
        if (index < 0) return
        if (index != dialogs.lastIndex) {
            dialogs = dialogs.filterNot { it.id === id }
            return
        }

        revealJob?.cancel()
        visible = false
        closingId = id
        clearJob?.cancel()
        clearJob = scope.launch {
            delay(delayMillis(260L))
            if (closingId === id) removeClosedDialog(id)
        }
    }

    internal fun finishInterruptedDismissal() {
        val id = closingId ?: return
        clearJob?.cancel()
        removeClosedDialog(id)
    }

    private fun removeClosedDialog(id: Any) {
        dialogs = dialogs.filterNot { it.id === id }
        closingId = null
        visible = dialogs.isNotEmpty()
    }
}

val LocalLiquidGlassDialogHost = staticCompositionLocalOf<LiquidGlassDialogHostState?> { null }

@Composable
fun LiquidGlassDialogHost(
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    /** Native editors cannot safely be recorded into a Compose layer. */
    snapshotContent: Boolean = false,
    content: @Composable () -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val motionEnabled = LocalMotionEnabled.current
    val inheritedBackdrop = LocalLiquidGlassBackdrop.current
    val scope = rememberCoroutineScope()
    val state = remember(scope) { LiquidGlassDialogHostState(scope) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, state) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) state.finishInterruptedDismissal()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val currentSpec = state.spec
    val providedBackdrop = backdrop ?: inheritedBackdrop
    val needsSnapshot = isLiquidGlass && (snapshotContent || providedBackdrop == null)
    val snapshot = rememberWindowGlassSnapshot(
        enabled = needsSnapshot && currentSpec != null,
        identity = state.dialogs.firstOrNull()?.id
    )
    val activeBackdrop = if (needsSnapshot) snapshot.backdrop else providedBackdrop
    val overlayReady = !needsSnapshot || snapshot.ready
    val scrimProgress by animateFloatAsState(
        targetValue = if (state.visible) 1f else 0f,
        animationSpec = tween(if (state.visible) 160 else 220),
        label = "liquidGlassDialogScrim"
    )

    CompositionLocalProvider(
        LocalLiquidGlassDialogHost provides state,
        LocalLiquidGlassBackdrop provides activeBackdrop.takeIf { isLiquidGlass }
    ) {
        Box(modifier = modifier) {
            Box(
                modifier = Modifier.fillMaxSize()
                    .then(if (currentSpec != null) Modifier.clearAndSetSemantics { } else Modifier)
            ) {
                content()
            }

            AnimatedVisibility(
                visible = currentSpec != null && overlayReady,
                enter = if (currentSpec?.quickEntrance == true) EnterTransition.None else fadeIn(tween(150)),
                exit = fadeOut(tween(190)),
                modifier = Modifier.fillMaxSize()
            ) {
                val spec = currentSpec ?: return@AnimatedVisibility
                BackHandler(enabled = state.visible) {
                    if (spec.properties.dismissOnBackPress) spec.onDismissRequest()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(spec.backgroundScrimColor.copy(
                                alpha = spec.backgroundScrimColor.alpha * scrimProgress
                            ))
                        }
                        .clickable(
                            enabled = state.visible,
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) {
                            if (spec.properties.dismissOnClickOutside) spec.onDismissRequest()
                        }
                ) {
                    // Restrained, Apple-like motion: the card settles in on a soft spring with a
                    // barely visible overshoot and leaves quickly, with no bounce, mostly by fading.
                    // Exits are tweens that end with the fade. A spring tail would keep the
                    // invisible glass card, blur included, rendering after it has faded out.
                    val containerEnter = if (spec.quickEntrance) {
                        // Only the sheet layer moves. The full-screen host stays in place.
                        EnterTransition.None
                    } else if (!motionEnabled) {
                        fadeIn(tween(140))
                    } else if (spec.alignment == Alignment.BottomCenter) {
                        scaleIn(
                            initialScale = 0.94f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 300f),
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        ) + slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 260f)
                        ) + fadeIn(tween(140))
                    } else {
                        scaleIn(
                            initialScale = 0.92f,
                            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f)
                        ) + slideInVertically(
                            initialOffsetY = { it / 28 },
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 360f)
                        ) + fadeIn(tween(140))
                    }
                    val containerExit = if (!motionEnabled) {
                        fadeOut(tween(160))
                    } else if (spec.alignment == Alignment.BottomCenter) {
                        scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(220, easing = FastOutLinearInEasing),
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        ) + slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(220, easing = FastOutLinearInEasing)
                        ) + fadeOut(tween(200))
                    } else {
                        scaleOut(
                            targetScale = 0.96f,
                            animationSpec = tween(150)
                        ) + slideOutVertically(
                            targetOffsetY = { it / 40 },
                            animationSpec = tween(150)
                        ) + fadeOut(tween(140))
                    }
                    val containerVisibility = remember { MutableTransitionState(false) }
                    containerVisibility.targetState = state.visible
                    AnimatedVisibility(
                        visibleState = containerVisibility,
                        enter = containerEnter,
                        exit = containerExit,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        AnimatedContent(
                            targetState = currentSpec,
                            contentKey = { it?.id },
                            transitionSpec = {
                                if (!motionEnabled) {
                                    fadeIn(tween(120)) togetherWith fadeOut(tween(140))
                                } else {
                                    (scaleIn(
                                        initialScale = 0.94f,
                                        animationSpec = spring(dampingRatio = 0.80f, stiffness = 340f)
                                    ) + fadeIn(tween(150))) togetherWith
                                        (scaleOut(
                                            targetScale = 0.97f,
                                            animationSpec = tween(150)
                                        ) + fadeOut(tween(140)))
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            label = "liquidGlassDialogStack"
                        ) { targetSpec ->
                            if (targetSpec != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .imePadding()
                                        // Cards sit mid-screen, so keep them clear of system bars.
                                        .then(
                                            if (targetSpec.alignment != Alignment.BottomCenter) {
                                                Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .padding(
                                            start = if (targetSpec.alignment == Alignment.BottomCenter) 14.dp else 32.dp,
                                            end = if (targetSpec.alignment == Alignment.BottomCenter) 14.dp else 32.dp,
                                            top = 24.dp,
                                            bottom = if (targetSpec.alignment == Alignment.BottomCenter) 12.dp else 24.dp
                                        ),
                                    contentAlignment = targetSpec.alignment
                                ) {
                                    LiquidGlassSurface(
                                        shape = targetSpec.shape,
                                        fallbackColor = AppColors.CardBg,
                                        backdrop = targetSpec.backdrop ?: activeBackdrop,
                                        contentScrimColor = targetSpec.contentScrimColor,
                                        transparencyOverride = targetSpec.transparencyOverride,
                                        interactive = false,
                                        provideSurfaceBackdrop = true,
                                        role = AppSurfaceRole.Overlay,
                                        fallbackBlurRadius = targetSpec.fallbackBlurRadius,
                                        forceFallback = targetSpec.backdrop == null && activeBackdrop == null,
                                        modifier = Modifier
                                            .then(
                                                if (targetSpec.quickEntrance) Modifier.quickSheetEntrance(targetSpec.cardSheet)
                                                else Modifier
                                            )
                                            .then(
                                                if (targetSpec.cardSheet) {
                                                    Modifier
                                                        .widthIn(max = minOf(CardSheetMaxWidth, targetSpec.maxWidth))
                                                        .heightIn(max = CardSheetMaxHeight)
                                                } else {
                                                    Modifier.widthIn(max = targetSpec.maxWidth)
                                                }
                                            )
                                            .then(targetSpec.modifier)
                                            .fillMaxWidth()
                                            .clickable(
                                                indication = null,
                                                interactionSource = remember { MutableInteractionSource() }
                                            ) { },
                                        contentAlignment = Alignment.TopStart,
                                        content = targetSpec.content
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LiquidGlassDialog(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    shape: Shape = AppRoundedCornerShape(AppPresentation.DialogCorner),
    alignment: Alignment = Alignment.Center,
    contentScrimColor: Color = AppColors.CardBg.copy(alpha = 0.56f),
    backgroundScrimColor: Color = Color.Black.copy(alpha = 0.20f),
    fallbackBlurRadius: androidx.compose.ui.unit.Dp = AppPresentation.OverlayFallbackBlur,
    transparencyOverride: Float? = null,
    properties: DialogProperties = DialogProperties(),
    maxWidth: Dp = AppPresentation.SheetMaxWidth,
    /** Use the in-window transition for this dialog in every edition theme. */
    animateInHost: Boolean = false,
    quickEntrance: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val host = LocalLiquidGlassDialogHost.current
    // Hosted dialogs belong to the host's overlay layer, whose backdrop captures the
    // completed page below it. Falling back to a control-local backdrop here can sample
    // only the flat window background and, when nested, create a recursive RenderNode tree.
    val sourceBackdrop = backdrop ?: if (host == null || !isLiquidGlass) {
        LocalLiquidGlassBackdrop.current
    } else {
        null
    }
    val id = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestContent by rememberUpdatedState(content)
    // Tablets center bottom sheets as cards (see AdaptiveSheet.kt).
    val cardSheet = alignment == Alignment.BottomCenter && usesCardSheets()
    val effectiveAlignment = if (cardSheet) Alignment.Center else alignment
    val windowSnapshot = rememberWindowGlassSnapshot(
        enabled = host == null && isLiquidGlass, identity = id
    )

    if (host != null && (isLiquidGlass || animateInHost)) {
        val dismiss = remember(id) { { latestDismiss() } }
        val dialogContent: @Composable BoxScope.() -> Unit = remember(id) { { latestContent() } }
        val spec = LiquidGlassDialogSpec(
            id = id,
            onDismissRequest = dismiss,
            backdrop = sourceBackdrop,
            shape = shape,
            modifier = modifier,
            alignment = effectiveAlignment,
            contentScrimColor = contentScrimColor,
            backgroundScrimColor = backgroundScrimColor,
            fallbackBlurRadius = fallbackBlurRadius,
            transparencyOverride = transparencyOverride,
            properties = properties,
            maxWidth = maxWidth,
            cardSheet = cardSheet,
            quickEntrance = quickEntrance,
            content = dialogContent
        )
        DisposableEffect(host, id) {
            host.show(spec)
            onDispose { host.hide(id) }
        }
        SideEffect { host.update(spec) }
    } else if (isLiquidGlass) {
        // Without a host, record pixels before opening the independent Dialog window.
        // Passing a live LayerBackdrop across windows can build a cyclic native graph.
        if (!windowSnapshot.ready) return
        Dialog(onDismissRequest = onDismissRequest, properties = properties) {
            LiquidGlassSurface(
                modifier = Modifier.widthIn(max = maxWidth).then(modifier).fillMaxWidth(),
                shape = shape,
                fallbackColor = AppColors.CardBg,
                backdrop = windowSnapshot.backdrop,
                contentScrimColor = contentScrimColor,
                transparencyOverride = transparencyOverride,
                provideSurfaceBackdrop = true,
                role = AppSurfaceRole.Overlay,
                fallbackBlurRadius = fallbackBlurRadius,
                forceFallback = windowSnapshot.backdrop == null,
                contentAlignment = Alignment.TopStart,
                content = content
            )
        }
    } else if (cardSheet) {
        CardSheetDialog(
            onDismissRequest = onDismissRequest,
            shape = shape,
            modifier = modifier,
            properties = properties,
            content = content
        )
    } else {
        Dialog(onDismissRequest = onDismissRequest, properties = properties) {
            Surface(
                modifier = Modifier.widthIn(max = maxWidth).then(modifier).fillMaxWidth(),
                shape = shape,
                color = AppColors.CardBg,
                contentColor = AppColors.TextPrimary
            ) {
                Box(contentAlignment = Alignment.TopStart, content = content)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiquidGlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    contentScrimColor: Color = AppColors.CardBg.copy(alpha = 0.60f),
    backgroundScrimColor: Color = Color.Black.copy(alpha = 0.20f),
    fallbackBlurRadius: androidx.compose.ui.unit.Dp = AppPresentation.OverlayFallbackBlur,
    transparencyOverride: Float? = null,
    actions: List<AppDialogAction>? = null,
    titleText: String? = null
) {
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass"
    val resolvedTitle: (@Composable () -> Unit)? = titleText?.let { value -> { Text(value) } } ?: title

    if (!isLiquidGlass) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            confirmButton = {
                if (actions != null) actions.filter { it.role != AppDialogActionRole.Cancel }.forEach {
                    AppDialogActionButton(it, glass = false)
                } else confirmButton()
            },
            modifier = modifier,
            dismissButton = if (actions != null) {
                { actions.filter { it.role == AppDialogActionRole.Cancel }.forEach { AppDialogActionButton(it, glass = false) } }
            } else dismissButton,
            title = resolvedTitle,
            text = text,
            properties = properties
        )
        return
    }

    LiquidGlassDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        maxWidth = AppPresentation.AlertMaxWidth,
        backdrop = backdrop,
        shape = AppRoundedCornerShape(AppPresentation.DialogCorner),
        properties = properties,
        contentScrimColor = contentScrimColor,
        backgroundScrimColor = backgroundScrimColor,
        fallbackBlurRadius = fallbackBlurRadius,
        transparencyOverride = transparencyOverride
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.Start
        ) {
            resolvedTitle?.let {
                ProvideTextStyle(MaterialTheme.typography.titleLarge.copy(
                    fontSize = AppType.Section, fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary, textAlign = TextAlign.Start
                )) { Box(Modifier.fillMaxWidth()) { it() } }
            }
            text?.let {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (resolvedTitle != null) 12.dp else 0.dp, bottom = 20.dp)
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(
                        fontSize = AppType.BodySmall, color = AppColors.TextSecondary,
                        textAlign = TextAlign.Start
                    )) { it() }
                }
            }
            if (text == null) Box(Modifier.padding(top = 20.dp))
            if (actions != null) AppDialogActions(actions) else FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}
