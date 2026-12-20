package com.huangder.lumibooks.ui.space

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.animation.BookCoverTitleColor
import com.huangder.lumibooks.ui.animation.BookCoverTitleStyle
import com.huangder.lumibooks.ui.animation.BookReaderTransitionPhase
import com.huangder.lumibooks.ui.animation.LocalBookReaderAnchorScope
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.animation.bookCoverTransitionAnchor
import com.huangder.lumibooks.ui.components.LiquidGlassMenuItem
import com.huangder.lumibooks.ui.components.LiquidGlassMenuSpec
import com.huangder.lumibooks.ui.components.LocalLiquidGlassMenuHost
import com.huangder.lumibooks.ui.components.LumiTextField
import com.huangder.lumibooks.ui.components.annotationMenuWidth
import com.huangder.lumibooks.ui.components.lumiCardSurface
import com.huangder.lumibooks.ui.components.rememberCoverColors
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.wall.ClipDecoration
import com.huangder.lumibooks.ui.space.wall.ProgressStamp
import com.huangder.lumibooks.ui.space.wall.WallInteraction
import com.huangder.lumibooks.ui.space.wall.WallPlacement
import com.huangder.lumibooks.ui.statistics.insightsDuration
import com.huangder.lumibooks.ui.statistics.shortDate
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One highlighted line of a book, with the note written on it (if any). */
data class MemoryLine(val key: String, val text: String, val note: String)

/** What the back of a cover shows; see [LumiSpaceViewModel.memoryCard]. */
data class MemoryCardData(
    val firstReadDate: LocalDate?,
    val lastReadDate: LocalDate?,
    /** When the reading journal saw the book finished; null if the journal was off. */
    val finishedAt: Long?,
    val totalMs: Long,
    val readDays: Int,
    val lines: List<MemoryLine>,
    val highlightCount: Int,
    val noteCount: Int,
    val words: List<SpaceReflectionEntity>
)

/** How the card moves: springs, short fades (reduce motion) or not at all (e-ink). */
internal enum class MemoryMotion { Full, Reduced, None }

internal enum class MemoryStage { Closed, Opening, Open, Closing, Removing, HandingOff, HandedOff }

/** Same lift as a sticker picked off the wall. */
private const val LIFT_SCALE = 0.22f
private val CarryEase = CubicBezierEasing(.33f, .02f, .22f, 1f)
private val TurnEase = CubicBezierEasing(.36f, .04f, .39f, 1f)

internal fun coverDepth(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return 4f * t * (1f - t)
}
private const val REDUCED_MS = 150
private const val HAND_OFF_TIMEOUT_MS = 1500L
private val CardMargin = 24.dp
private val CardMaxWidth = 360.dp
/** White die-cut edge and corners of a cover sticker, in wall units (see CoverSticker). */
private const val EDGE = 5f
private const val OUTER_CORNER = 9f
private const val INNER_CORNER = 4f

/**
 * The memory card: a cover taken off the wall and turned over. It owns the card's motion; the
 * wall keeps the item and hides it ([WallInteraction.hiddenId]) while the card stands in for it.
 * Every transition starts from the current values, so any of them can interrupt another.
 */
@Stable
internal class MemoryCardState(private val interaction: WallInteraction, private val scope: CoroutineScope) {
    var item by mutableStateOf<SpaceWallItemEntity?>(null)
        private set
    var stage by mutableStateOf(MemoryStage.Closed)
        private set
    var motion = MemoryMotion.Full

    /** 0 resting on the wall … 1 lifted; the wall's own lift spring, press included. */
    val lift = Animatable(0f)
    /** 0 at the sticker's spot … 1 centred at card size. */
    val fly = Animatable(0f)
    /** 0 front … 1 back, half a turn around the vertical axis. */
    val flip = Animatable(0f)
    /** 0 sticker … 1 bare cover, as the reader's open transition expects it. */
    val clean = Animatable(0f)
    /** Opacity of card and scrim; only fades in reduced motion and when taken down. */
    val appear = Animatable(1f)
    /** A glint across the cover as it comes off the paper. */
    val sheen = Animatable(1f)
    /** Shrinks the card away when it is taken off the wall. */
    val away = Animatable(0f)

    /** The bare cover's rectangle in the root, measured unrotated at its hand-off size. */
    var coverBounds: Rect? = null

    private var job: Job? = null

    val visible: Boolean get() = stage != MemoryStage.Closed
    val interactive: Boolean get() = stage == MemoryStage.Opening || stage == MemoryStage.Open

    /** How far the room behind has dimmed and blurred, 0..1. */
    fun dim(): Float = if (stage == MemoryStage.Closed) 0f else fly.value.coerceIn(0f, 1f) * appear.value.coerceIn(0f, 1f)

    fun open(target: SpaceWallItemEntity) {
        val sameCard = item?.id == target.id
        // Only a card on its way back can be caught again; anything else is already busy.
        if (sameCard && stage != MemoryStage.Closing) return
        job?.cancel()
        val fresh = !sameCard
        item = target
        stage = MemoryStage.Opening
        job = scope.launch {
            if (fresh) {
                // Another cover while one was still on its way back: that one lands at once.
                lift.snapTo(0f); fly.snapTo(0f); flip.snapTo(0f); clean.snapTo(0f)
                away.snapTo(0f); appear.snapTo(1f); sheen.snapTo(1f)
            }
            if (fresh && motion == MemoryMotion.Full) {
                // The card first lies exactly over the sticker; hide the original once the card
                // (and its cover image) has been drawn, so the wall never shows a gap.
                interaction.hiddenId = null
                launch {
                    androidx.compose.runtime.withFrameNanos { }
                    androidx.compose.runtime.withFrameNanos { }
                    if (item?.id == target.id && stage != MemoryStage.Closed) interaction.hiddenId = target.id
                }
            } else {
                interaction.hiddenId = target.id
            }
            when (motion) {
                MemoryMotion.None -> {
                    lift.snapTo(1f); fly.snapTo(1f); flip.snapTo(1f); clean.snapTo(0f); appear.snapTo(1f)
                }
                MemoryMotion.Reduced -> {
                    if (fresh) appear.snapTo(0f)
                    lift.snapTo(1f); fly.snapTo(1f); flip.snapTo(1f); clean.snapTo(0f); away.snapTo(0f)
                    appear.animateTo(1f, tween(REDUCED_MS))
                }
                MemoryMotion.Full -> coroutineScope {
                    val flyDelay = if (fly.value < 0.05f) 95L else 0L
                    val flipDelay = if (fly.value < 0.5f && flip.value < 0.3f) 210L else 0L
                    appear.snapTo(1f)
                    away.snapTo(0f)
                    // ① off the paper — ② to the middle — ③ turned over, overlapping like one gesture.
                    launch { lift.animateTo(1f, tween(320, easing = CarryEase)) }
                    if (fresh) launch {
                        sheen.snapTo(0f)
                        sheen.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
                    }
                    launch { clean.animateTo(0f, spring(dampingRatio = 1f, stiffness = 500f)) }
                    launch {
                        delay(flyDelay)
                        fly.animateTo(1f, tween(690, easing = CarryEase))
                    }
                    launch {
                        delay(flipDelay)
                        flip.animateTo(1f, tween(670, easing = TurnEase))
                    }
                }
            }
            stage = MemoryStage.Open
        }
    }

    /** Turns the card back over and lays it down exactly where it came from. */
    fun close() {
        if (stage == MemoryStage.Closed || stage == MemoryStage.Closing || stage == MemoryStage.Removing) return
        stage = MemoryStage.Closing
        job?.cancel()
        job = scope.launch {
            when (motion) {
                MemoryMotion.None -> Unit
                MemoryMotion.Reduced -> appear.animateTo(0f, tween(REDUCED_MS))
                MemoryMotion.Full -> coroutineScope {
                    val flyDelay = if (flip.value > 0.5f) 120L else 0L
                    launch { flip.animateTo(0f, tween(560, easing = TurnEase)) }
                    launch { clean.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) }
                    launch { away.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f)) }
                    launch { appear.animateTo(1f, tween(120)) }
                    launch {
                        delay(flyDelay)
                        fly.animateTo(0f, tween(610, easing = CarryEase))
                    }
                    launch {
                        // Set down just before it arrives: the wall's 1.0 → 0.98 → 1.0 press.
                        snapshotFlow { fly.value }.first { it < 0.12f }
                        lift.animateTo(0f, spring(dampingRatio = 0.78f, stiffness = 300f))
                    }
                }
            }
            finish()
        }
    }

    /** Takes the cover off the wall: the card shrinks away, then [removed] deletes the row. */
    fun remove(removed: suspend (SpaceWallItemEntity) -> Unit) {
        val target = item ?: return
        if (!interactive) return
        stage = MemoryStage.Removing
        job?.cancel()
        job = scope.launch {
            when (motion) {
                MemoryMotion.None -> appear.snapTo(0f)
                MemoryMotion.Reduced -> appear.animateTo(0f, tween(REDUCED_MS))
                MemoryMotion.Full -> coroutineScope {
                    launch { away.animateTo(1f, spring(dampingRatio = 1f, stiffness = 380f)) }
                    launch { appear.animateTo(0f, tween(240, easing = FastOutSlowInEasing)) }
                }
            }
            // The wall keeps the spot empty until the row is really gone, so nothing flashes.
            removed(target)
            finish()
        }
    }

    /**
     * 继续阅读: the card turns back to the front while edge, clip and stamp fade off, leaving
     * the bare cover; [open] then starts the reader's own transition from [coverBounds].
     */
    fun handOff(open: suspend () -> Unit) {
        if (!interactive) return
        stage = MemoryStage.HandingOff
        job?.cancel()
        job = scope.launch {
            when (motion) {
                MemoryMotion.None -> {
                    fly.snapTo(1f); flip.snapTo(0f); clean.snapTo(1f); appear.snapTo(1f)
                }
                MemoryMotion.Reduced -> coroutineScope {
                    fly.snapTo(1f)
                    launch { appear.animateTo(1f, tween(REDUCED_MS)) }
                    launch { flip.animateTo(0f, tween(REDUCED_MS)) }
                    launch { clean.animateTo(1f, tween(REDUCED_MS)) }
                }
                MemoryMotion.Full -> coroutineScope {
                    launch { fly.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 300f)) }
                    launch { flip.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 260f)) }
                    launch { clean.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
                }
            }
            // Let the bare cover lay out once so its anchor reports the final rectangle.
            androidx.compose.runtime.withFrameNanos { }
            stage = MemoryStage.HandedOff
            open()
        }
    }

    private suspend fun finish() {
        stage = MemoryStage.Closed
        item = null
        interaction.hiddenId = null
        coverBounds = null
        lift.snapTo(0f); fly.snapTo(0f); flip.snapTo(0f); clean.snapTo(0f)
        appear.snapTo(1f); away.snapTo(0f); sheen.snapTo(1f)
    }
}

/** Blur for whatever sits behind the open card (wall, top bar, panel). */
internal fun GraphicsLayerScope.memoryBackdropBlur(state: MemoryCardState, canBlur: Boolean, extra: Float = 0f) {
    val q = maxOf(state.dim(), extra)
    renderEffect = if (canBlur && q > 0.02f) {
        val r = 14.dp.toPx() * q
        BlurEffect(r, r, TileMode.Clamp)
    } else null
}

/**
 * The memory card over everything in Space: scrim, the travelling cover sticker and, on its back,
 * the book's timeline, a highlighted line and the words written about it.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun MemoryCardOverlay(
    state: MemoryCardState,
    interaction: WallInteraction,
    book: Book?,
    data: MemoryCardData?,
    colors: SpaceColors,
    onWrite: (String) -> Unit,
    onDeleteWord: (SpaceReflectionEntity) -> Unit,
    onContinue: (Rect?) -> Unit,
    onAllNotes: () -> Unit,
    onRemove: () -> Unit
) {
    val item = state.item
    if (!state.visible || item == null) return
    if (book == null) {
        LaunchedEffect(Unit) { state.close() }
        return
    }
    androidx.activity.compose.BackHandler(enabled = state.interactive) { state.close() }
    val motion = state.motion
    val eInk = colors.eInk
    val canBlur = Build.VERSION.SDK_INT >= 31 && motion == MemoryMotion.Full
    val density = LocalDensity.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val ime = WindowInsets.ime

    // Back from the reader (or the open never started): lay the cover back on the wall.
    if (state.stage == MemoryStage.HandedOff) {
        val transition = LocalBookReaderAnchorScope.current?.transitionState
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(Unit) {
            val left = withTimeoutOrNull(HAND_OFF_TIMEOUT_MS) {
                merge(
                    lifecycle.currentStateFlow.filter { !it.isAtLeast(Lifecycle.State.RESUMED) }.map { },
                    snapshotFlow { transition != null && transition.phase != BookReaderTransitionPhase.Library }
                        .filter { it }.map { }
                ).first()
            }
            if (left != null) {
                lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
                if (transition != null) snapshotFlow { transition.phase == BookReaderTransitionPhase.Library }.first { it }
            }
            state.close()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val statusTop = with(density) { WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding().toPx() }
        val navBottom = with(density) { WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding().toPx() }
        val margin = with(density) { CardMargin.toPx() }
        val aspect = WallPlacement.COVER_WIDTH / WallPlacement.COVER_HEIGHT
        val cardW = min(
            min(width - margin * 2f, with(density) { CardMaxWidth.toPx() }),
            (height - statusTop - navBottom - margin * 2f) * aspect
        ).coerceAtLeast(1f)
        val cardH = cardW / aspect
        val center = Offset(width / 2f, statusTop + (height - statusTop - navBottom) / 2f)
        val cardTop = center.y - cardH / 2f
        // Card size in wall units: everything on its front is the wall sticker, magnified.
        val k = cardW / (WallPlacement.COVER_WIDTH * density.density)
        val edgePx = EDGE * k * density.density
        val cardWDp = with(density) { cardW.toDp() }
        val cardHDp = with(density) { cardH.toDp() }

        /** Where the sticker sits on the wall right now, or null when it is off screen state. */
        fun origin(): Triple<Offset, Float, Float>? {
            val t = interaction.transformOf(item)
            val c = interaction.toScreen(Offset(t.x, t.y))
            if (c == Offset.Unspecified) return null
            return Triple(c, WallPlacement.COVER_WIDTH * t.scale * interaction.pixelsPerUnit(), t.rotation)
        }

        /** Lifts the card above the keyboard while writing. */
        fun GraphicsLayerScope.imeShift(): Float {
            val bottom = ime.getBottom(this).toFloat()
            if (bottom <= 0f) return 0f
            val overlap = center.y + cardH / 2f + 12.dp.toPx() - (height - bottom)
            return overlap.coerceIn(0f, (cardTop - statusTop).coerceAtLeast(0f))
        }

        /** Applies the card's flight: from the sticker's spot, size and tilt to the middle. */
        fun GraphicsLayerScope.flight(): Float {
            val p = state.fly.value
            val o = origin()
            val startScale = o?.let { it.second / cardW } ?: 0.4f
            val start = o?.first ?: center
            val lift = state.lift.value
            val liftScale = 1f + LIFT_SCALE * lift * (1f - p.coerceIn(0f, 1f))
            val depth = if (motion == MemoryMotion.Full) coverDepth(p) else 0f
            val side = ((start.x - center.x) / center.x.coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val vertical = ((start.y - center.y) / (height * .5f).coerceAtLeast(1f)).coerceIn(-1f, 1f)
            val scale = (startScale + (1f - startScale) * p) * liftScale * (1f + .08f * depth) * (1f - 0.22f * state.away.value)
            scaleX = scale
            scaleY = scale
            translationX = (start.x - center.x) * (1f - p)
            translationY = (start.y - center.y) * (1f - p) - imeShift() * p.coerceIn(0f, 1f)
            // Pitch the near edge towards the reader, then level out at the centre.
            translationY -= min(cardH * .08f, 38.dp.toPx()) * depth
            rotationX = (5f + 15f * vertical) * depth
            rotationZ = (o?.third ?: 0f) * (1f - p) - 8f * side * depth
            cameraDistance = 18f * this.density
            return scale
        }

        // ── Scrim: the room behind dims (and blurs, see memoryBackdropBlur) ──
        val scrim = when {
            eInk -> Color.White.copy(alpha = 0.82f)
            colors.dark -> Color.Black.copy(alpha = 0.5f)
            else -> Color.Black.copy(alpha = 0.32f)
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = state.dim() }
                .background(scrim)
                .then(
                    if (state.interactive) Modifier.pointerInput(Unit) { detectTapGestures { state.close() } }
                    else Modifier
                )
        )

        Box(
            Modifier
                .offset { IntOffset((center.x - cardW / 2f).roundToInt(), cardTop.roundToInt()) }
                .size(cardWDp, cardHDp)
        ) {
            // ── The shadow it casts: drops away and softens as it comes up, as on the wall ──
            if (!eInk) {
                val grow = 80.dp
                Box(
                    Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val g = grow.roundToPx()
                            val p = measurable.measure(Constraints.fixed(constraints.maxWidth + g * 2, constraints.maxHeight + g * 2))
                            layout(constraints.maxWidth, constraints.maxHeight) { p.place(-g, -g) }
                        }
                        .graphicsLayer {
                            val scale = flight()
                            val p = state.fly.value.coerceIn(0f, 1f)
                            val e = state.lift.value.coerceIn(0f, 1.2f) * (1f - state.clean.value) * state.appear.value
                            // A turning card throws a narrowing shadow.
                            if (motion == MemoryMotion.Full) scaleX = scale * abs(cos(state.flip.value * PI.toFloat())).coerceAtLeast(0.02f)
                            translationY += (10.dp.toPx() + 14.dp.toPx() * p) * e
                            alpha = ((0.32f + 0.04f * p) * e).coerceIn(0f, 0.4f)
                            renderEffect = if (canBlur && e > 0.02f) {
                                val r = (18.dp.toPx() + 16.dp.toPx() * p) * e / scale.coerceAtLeast(0.05f)
                                BlurEffect(r, r, TileMode.Decal)
                            } else null
                        }
                        .padding(grow)
                        .clip(RoundedCornerShape((OUTER_CORNER * k).dp))
                        .background(Color.Black)
                )
            }

            // ── The card. Its anchor is the bare cover, unrotated, where the reader takes over ──
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(with(density) { edgePx.toDp() })
                    .onGloballyPositioned { state.coverBounds = it.boundsInRoot() }
                    .bookCoverTransitionAnchor(
                        bookId = book.id,
                        anchorId = "space-memory-${book.id}",
                        cornerRadiusDp = INNER_CORNER * k,
                        titleStyle = BookCoverTitleStyle(
                            fontSizeSp = 13f * k, maxLines = 4, paddingDp = 8f * k,
                            color = BookCoverTitleColor.Primary, useKaiTi = true, textAlignCenter = true
                        )
                    )
            ) {
                val backShown by remember { derivedStateOf { state.flip.value >= 0.5f } }
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val g = edgePx.roundToInt()
                            val p = measurable.measure(Constraints.fixed(constraints.maxWidth + g * 2, constraints.maxHeight + g * 2))
                            layout(constraints.maxWidth, constraints.maxHeight) { p.place(-g, -g) }
                        }
                        .graphicsLayer {
                            flight()
                            if (motion == MemoryMotion.Full) {
                                rotationY = 180f * state.flip.value
                                cameraDistance = 18f * this.density
                            }
                            alpha = state.appear.value.coerceIn(0f, 1f)
                        }
                ) {
                    // Front: the cover sticker.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = if (motion == MemoryMotion.Full) {
                                    if (state.flip.value < 0.5f) 1f else 0f
                                } else 1f - state.flip.value.coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        CardFront(item, book, colors, k, { state.clean.value }, { state.sheen.value })
                    }
                    // Back: what this book left behind.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (motion == MemoryMotion.Full) {
                                    rotationY = 180f
                                    alpha = if (state.flip.value >= 0.5f) 1f else 0f
                                } else {
                                    alpha = state.flip.value.coerceIn(0f, 1f)
                                }
                            }
                    ) {
                        androidx.compose.runtime.key(book.id) {
                        CardBack(
                            book = book,
                            data = data,
                            colors = colors,
                            corner = (OUTER_CORNER * k).dp,
                            motion = motion,
                            focus = focus,
                            onWrite = onWrite,
                            onDeleteWord = onDeleteWord,
                            onContinue = {
                                keyboard?.hide()
                                focus.clearFocus()
                                state.handOff {
                                    // The cover must sit where its anchor says before the reader takes it.
                                    withTimeoutOrNull(500) { snapshotFlow { ime.getBottom(density) }.first { it == 0 } }
                                    onContinue(state.coverBounds)
                                }
                            },
                            onAllNotes = onAllNotes,
                            onRemove = {
                                keyboard?.hide()
                                focus.clearFocus()
                                onRemove()
                            }
                        )
                        }
                    }
                    // Until the back faces the reader, the card itself is the only thing to touch.
                    if (!(backShown && state.interactive)) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures {
                                        if (state.stage == MemoryStage.Closing) state.open(item)
                                    }
                                }
                        )
                    }
                }
            }
        }
    }
}

/** The wall's cover sticker at card size; edge, clip and stamp fade with [clean]. */
@Composable
private fun CardFront(
    item: SpaceWallItemEntity,
    book: Book,
    colors: SpaceColors,
    k: Float,
    clean: () -> Float,
    sheen: () -> Float
) {
    val outer = RoundedCornerShape(OUTER_CORNER.dp)
    val inner = RoundedCornerShape(INNER_CORNER.dp)
    val density = LocalDensity.current
    val decodeWidth = with(density) { (WallPlacement.COVER_WIDTH * k).dp.roundToPx() }
    Box(
        Modifier
            .requiredSize(WallPlacement.COVER_WIDTH.dp, WallPlacement.COVER_HEIGHT.dp)
            .graphicsLayer {
                scaleX = k
                scaleY = k
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (colors.eInk) Modifier else Modifier.sheen(sheen))
        ) {
            // The die-cut edge with the shadow it has on the wall.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - clean() }
                    .then(
                        if (colors.eInk) Modifier.border(1.dp, colors.ink, outer) else Modifier.shadow(
                            elevation = 5.dp, shape = outer,
                            ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.32f)
                        )
                    )
                    .clip(outer)
                    .background(colors.stickerEdge)
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(EDGE.dp)
                    .clip(inner)
                    .background(colors.grid)
                    .drawWithContent {
                        drawContent()
                        if (colors.artworkVeil.alpha > 0f) drawRect(colors.artworkVeil.copy(alpha = colors.artworkVeil.alpha * (1f - clean())))
                    },
                contentAlignment = Alignment.Center
            ) {
                if (book.coverPath != null) {
                    val key = bookCoverMemoryCacheKey(book.id, book.coverPath)
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(book.coverPath)
                            .memoryCacheKey(key)
                            .placeholderMemoryCacheKey(key)
                            .size(decodeWidth.coerceAtLeast(480))
                            .build(),
                        contentDescription = book.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        book.title, color = colors.ink, fontSize = 13.sp, fontFamily = resolveAppFontFamily(KaiTi),
                        textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
        ProgressStamp(book, colors, Modifier.align(Alignment.BottomEnd).graphicsLayer { alpha = 1f - clean() })
        item.clip?.let { clip ->
            ClipDecoration(clip, item.clipOffset, colors, Modifier.align(Alignment.TopCenter).graphicsLayer { alpha = 1f - clean() })
        }
    }
}

/** One diagonal glint across the cover as it is picked up, as on the wall. */
private fun Modifier.sheen(progress: () -> Float): Modifier =
    // Offscreen only while the glint runs: at rest it would clip the sticker's own shadow.
    graphicsLayer { compositingStrategy = if (progress() < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
        .drawWithContent {
            drawContent()
            val p = progress()
            if (p >= 1f) return@drawWithContent
            val d = size.width + size.height
            val c = -0.3f * d + p * 1.6f * d
            val band = d * 0.18f
            drawRect(
                Brush.linearGradient(
                    0f to Color.Transparent,
                    0.5f to Color.White.copy(alpha = 0.55f * (1f - p * 0.4f)),
                    1f to Color.Transparent,
                    start = Offset(c - band, c - band - size.height * 0.2f),
                    end = Offset(c + band, c + band - size.height * 0.2f)
                ),
                blendMode = BlendMode.SrcAtop
            )
        }

// ── Back: three layered colour tabs ──────────────────────────────────────────────────────────────

private enum class MemoryTab { Timeline, Lines, Words }

/** Visible height of a tab tucked behind the front one. */
private val TabStrip = 40.dp
/** How far each tab tucks under the one in front of it (covers that tab's rounded corners). */
private val TabTuck = 12.dp
private val TabCorner = 16.dp
private const val TAB_TILT = 2f
/** Tabs further back are a little smaller, so the stack reads as staggered. */
private const val TAB_RECEDE = 0.04f
private val InkDark = Color(0xFF1C1C1E)

/** Fills and ink for one tab: [fill] is the tab, [sheet] the lighter page its content sits on. */
@Immutable
private class TabPalette(
    val fill: Color,
    val sheet: Color,
    val ink: Color,
    val sheetInk: Color,
    val sheetInkSoft: Color,
    /** Small boxes on the sheet (figures, the highlighted line). */
    val chip: Color,
    /** A mark that stands out on the sheet (the timeline's current dot). */
    val accent: Color
)

/** Black or white, whichever reads better on [bg]. */
private fun inkOn(bg: Color): Color = if (bg.luminance() > 0.2f) InkDark else Color.White

private fun softInk(ink: Color): Color = ink.copy(alpha = if (ink == Color.White) 0.74f else 0.62f)

/** Keeps a cover colour lively: no near-black or washed-out tabs. */
private fun tabTone(c: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(c.toArgb(), hsl)
    if (hsl[1] > 0.08f) hsl[1] = hsl[1].coerceAtLeast(0.38f)
    hsl[2] = hsl[2].coerceIn(0.5f, 0.8f)
    return Color(ColorUtils.HSLToColor(hsl))
}

/** Turns the hue (or, for greys, the lightness) so neighbouring tabs never look the same. */
private fun Color.nudged(step: Int): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    if (hsl[1] < 0.08f) {
        hsl[2] = (hsl[2] + if (step % 2 == 0) 0.16f else -0.16f).coerceIn(0.4f, 0.86f)
    } else {
        hsl[0] = (hsl[0] + (if (step % 2 == 0) 36f else -36f) + 360f) % 360f
    }
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.distanceTo(o: Color): Float {
    val r = red - o.red
    val g = green - o.green
    val b = blue - o.blue
    return kotlin.math.sqrt(r * r + g * g + b * b)
}

private fun Color.darkened(f: Float): Color = Color(red * f, green * f, blue * f, alpha)

private fun mix(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t)

/** One palette per tab from the cover's three colours; e-ink gets plain white tabs. */
private fun tabPalettes(cover: List<Color>, dark: Boolean, eInk: Boolean): List<TabPalette> {
    if (eInk) {
        val p = TabPalette(
            fill = Color.White, sheet = Color.White, ink = Color.Black, sheetInk = Color.Black,
            sheetInkSoft = Color(0xFF444444), chip = Color(0xFFF2F2F2), accent = Color.Black
        )
        return List(3) { p }
    }
    val tones = ArrayList<Color>(3)
    for (i in 0 until 3) {
        var c = tabTone(cover.getOrElse(i) { cover.firstOrNull() ?: Color.Gray })
        var step = 0
        while (step < 4 && tones.any { it.distanceTo(c) < 0.14f }) c = c.nudged(i + step++)
        tones += c
    }
    return tones.map { base ->
        // Night: the same colours, about a third darker, on a dark page.
        val fill = if (dark) base.darkened(0.65f) else base
        val sheet = if (dark) mix(fill, Color(0xFF151517), 0.5f) else mix(fill, Color.White, 0.8f)
        val sheetInk = inkOn(sheet)
        TabPalette(
            fill = fill,
            sheet = sheet,
            ink = inkOn(fill),
            sheetInk = sheetInk,
            sheetInkSoft = softInk(sheetInk),
            chip = if (sheetInk == Color.White) Color.White.copy(alpha = 0.09f) else InkDark.copy(alpha = 0.06f),
            accent = if (dark) base else mix(fill, InkDark, 0.15f)
        )
    }
}

/** Where tab [tab] sits when [front] is in front: 0 front, then the others in their usual order. */
private fun slotOf(tab: Int, front: Int): Int =
    if (tab == front) 0 else 1 + (0 until 3).filter { it != front }.indexOf(tab)

private class TabMotion(initial: Float) {
    /** Continuous slot: 0 front … 2 furthest back. */
    val slot = Animatable(initial)
    /** Slot the current move started from and heads to; plain fields, read with [slot]. */
    var from = initial
    var to = initial
}

@Composable
private fun CardBack(
    book: Book,
    data: MemoryCardData?,
    colors: SpaceColors,
    corner: Dp,
    motion: MemoryMotion,
    focus: FocusManager,
    onWrite: (String) -> Unit,
    onDeleteWord: (SpaceReflectionEntity) -> Unit,
    onContinue: () -> Unit,
    onAllNotes: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(corner)
    val eInk = colors.eInk
    val cover = rememberCoverColors(book.coverPath)
    val palettes = remember(cover, colors.dark, eInk) { tabPalettes(cover, colors.dark, eInk) }
    val keyboard = LocalSoftwareKeyboardController.current
    var front by remember { mutableIntStateOf(MemoryTab.Timeline.ordinal) }
    // Kept out here so a tab's content survives moving to the front (and the reduced-motion fade).
    var lineIndex by remember { mutableIntStateOf(-1) }
    var draft by remember { mutableStateOf("") }
    val select: (Int) -> Unit = { tab ->
        if (tab != front) {
            keyboard?.hide()
            focus.clearFocus()
            front = tab
        }
    }
    val titleInk = if (eInk) Color.Black else AppColors.TextPrimary
    val titleInkSoft = if (eInk) Color(0xFF444444) else AppColors.TextSecondary

    Column(
        Modifier
            .fillMaxSize()
            .then(if (eInk) Modifier.border(1.dp, colors.ink, shape) else Modifier)
            .clip(shape)
            // Taps on the card stay on the card.
            .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }
            .lumiCardSurface(shape = shape)
            .padding(top = 20.dp, bottom = AppSpace.md)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text(
                book.title, color = titleInk, fontSize = AppType.Headline, fontWeight = FontWeight.SemiBold,
                fontFamily = resolveAppFontFamily(KaiTi), maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (book.author.isNotBlank()) {
                Text(
                    book.author, color = titleInkSoft, fontSize = AppType.Footnote,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        val labels = listOf(
            stringResource(R.string.space_memory_timeline),
            stringResource(R.string.space_memory_tab_lines),
            stringResource(R.string.space_drawer_words)
        )
        val counts = listOf(null, data?.highlightCount ?: 0, data?.words?.size ?: 0)
        val body: @Composable (Int, TabPalette) -> Unit = { tab, palette ->
            when (MemoryTab.entries[tab]) {
                MemoryTab.Timeline -> Timeline(book, data, palette)
                MemoryTab.Lines -> HighlightSection(data, palette, motion, lineIndex) { lineIndex = it }
                MemoryTab.Words -> WordsSection(data, palette, draft, { draft = it }, onWrite, onDeleteWord)
            }
        }
        val stackModifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp)
        when (motion) {
            MemoryMotion.Full -> TabStack(front, true, palettes, labels, counts, eInk, select, body, stackModifier)
            MemoryMotion.None -> TabStack(front, false, palettes, labels, counts, eInk, select, body, stackModifier)
            MemoryMotion.Reduced -> Crossfade(front, stackModifier, tween(REDUCED_MS), label = "memoryTabs") { shown ->
                TabStack(shown, false, palettes, labels, counts, eInk, select, body, Modifier.fillMaxSize())
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AppSpace.md),
            horizontalArrangement = Arrangement.spacedBy(AppSpace.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val fill = if (eInk) Color.Black else palettes[0].fill
            val ink = if (eInk) Color.White else inkOn(fill)
            Row(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(50))
                    .background(fill)
                    .clickable(role = Role.Button, onClick = onContinue)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.space_continue_reading), color = ink, fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Icon(AppIcons.ArrowRight, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
            }
            CircleAction(AppIcons.FileText, stringResource(R.string.space_memory_all_notes), titleInk, eInk, onAllNotes)
            CircleAction(
                AppIcons.Trash, stringResource(R.string.space_memory_take_down),
                if (eInk) Color.Black else AppColors.Destructive, eInk, onRemove
            )
        }
    }
}

@Composable
private fun CircleAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    eInk: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(48.dp)
            .then(if (eInk) Modifier.border(1.dp, Color.Black, CircleShape) else Modifier)
            .clip(CircleShape)
            .background(if (eInk) Color.White else AppColors.BgGray)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

/**
 * Three tab cards on top of each other. The front one is open; the two behind it only show their
 * header strip below it, each a little smaller. Choosing a strip springs that tab up to the front
 * while the old front tucks down into a strip, each with a slight tilt that settles to level.
 *
 * Positions are a continuous slot per tab (0 front … 2 back). Each card is measured once at the
 * front size; only its reported height (the visible part), offset and layer follow the slot, so
 * the content is never re-measured while the cards move.
 */
@Composable
private fun TabStack(
    front: Int,
    animate: Boolean,
    palettes: List<TabPalette>,
    labels: List<String>,
    counts: List<Int?>,
    eInk: Boolean,
    onSelect: (Int) -> Unit,
    body: @Composable (Int, TabPalette) -> Unit,
    modifier: Modifier
) {
    val motions = remember { List(3) { TabMotion(slotOf(it, front).toFloat()) } }
    LaunchedEffect(front, animate) {
        motions.forEachIndexed { i, m ->
            val target = slotOf(i, front).toFloat()
            if (m.to != target) {
                m.from = m.slot.value
                m.to = target
            }
            // Re-launched for every tab: restarting this effect cancels moves still under way.
            if (animate) launch {
                m.slot.animateTo(target, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow))
            } else m.slot.snapTo(target)
        }
    }
    val cardShape = RoundedCornerShape(TabCorner)
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val strip = with(density) { TabStrip.toPx() }
        val tuck = with(density) { TabTuck.toPx() }
        val frontH = (h - 2f * strip).coerceAtLeast(strip + tuck)
        // Per slot: top edge and visible height.
        val tops = floatArrayOf(0f, frontH - tuck, frontH + strip - tuck)
        val heights = floatArrayOf(frontH, strip + tuck, strip + tuck)
        fun at(values: FloatArray, p: Float): Float {
            val q = p.coerceIn(0f, 2f)
            val i = min(q.toInt(), 1)
            val t = q - i
            return values[i] + (values[i + 1] - values[i]) * t
        }
        val frontPx = frontH.roundToInt()
        val shadow = with(density) { 3.dp.toPx() }

        for (tab in 0 until 3) androidx.compose.runtime.key(tab) {
            val m = motions[tab]
            val palette = palettes[tab]
            val isFront = tab == front
            Box(
                Modifier
                    .zIndex((2 - slotOf(tab, front)).toFloat())
                    .offset { IntOffset(0, at(tops, m.slot.value).roundToInt()) }
                    .graphicsLayer {
                        val p = m.slot.value
                        val scale = 1f - TAB_RECEDE * p.coerceIn(0f, 2f)
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        // A little tilt on the way that settles level (and swings back on overshoot).
                        val span = m.to - m.from
                        rotationZ = if (abs(span) < 0.01f) 0f
                        else TAB_TILT * sin(PI.toFloat() * (p - m.from) / span) * (-span).sign
                        shape = cardShape
                        clip = true
                        if (!eInk) shadowElevation = shadow
                    }
                    .then(if (eInk) Modifier.border(1.dp, Color.Black, cardShape) else Modifier)
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints.fixed(w, frontPx))
                        val visible = at(heights, m.slot.value).roundToInt().coerceIn(1, frontPx)
                        layout(w, visible) { placeable.place(0, 0) }
                    }
                    .background(palette.fill)
            ) {
                Column(Modifier.fillMaxSize()) {
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = isFront,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(tab) }
                            )
                            .padding(top = TabTuck)
                            .height(TabStrip)
                            .padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            labels[tab], color = palette.ink, fontSize = AppType.Subhead, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                        )
                        counts[tab]?.let { n ->
                            Text(
                                n.toString(), color = palette.ink, fontSize = AppType.Caption, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (eInk) Color(0xFFEDEDED) else palette.ink.copy(alpha = 0.14f))
                                    .padding(horizontal = 9.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.sheet)
                            // Only the front tab's content is there to read.
                            .then(if (isFront) Modifier else Modifier.clearAndSetSemantics { })
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            body(tab, palette)
                        }
                    }
                }
            }
        }
    }
}

/** Joined, started, finished — then how long and on how many days. */
@Composable
private fun Timeline(book: Book, data: MemoryCardData?, palette: TabPalette) {
    val zone = ZoneId.systemDefault()
    val added = Instant.ofEpochMilli(book.createdAt).atZone(zone).toLocalDate()
    val finished = if (book.isReadingFinished) {
        data?.finishedAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() } ?: data?.lastReadDate
    } else null
    val rows = buildList {
        add(stringResource(R.string.space_memory_added) to shortDate(added))
        data?.firstReadDate?.let { add(stringResource(R.string.space_memory_started) to shortDate(it)) }
        finished?.let { add(stringResource(R.string.space_memory_finished) to shortDate(it)) }
    }
    val dot = palette.accent
    val rail = palette.sheetInk.copy(alpha = 0.25f)
    Column {
        rows.forEachIndexed { i, (label, value) ->
            Row(Modifier.fillMaxWidth().height(28.dp), verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.width(14.dp).fillMaxSize()) {
                    val x = size.width / 2f - 3.dp.toPx()
                    if (i > 0) drawLine(rail, Offset(x, 0f), Offset(x, size.height / 2f), 1.5.dp.toPx())
                    if (i < rows.lastIndex) drawLine(rail, Offset(x, size.height / 2f), Offset(x, size.height), 1.5.dp.toPx())
                    drawCircle(if (i == rows.lastIndex) dot else rail.copy(alpha = 0.6f), 3.5.dp.toPx(), Offset(x, size.height / 2f))
                }
                Text(label, color = palette.sheetInkSoft, fontSize = AppType.BodySmall, modifier = Modifier.weight(1f))
                Text(value, color = palette.sheetInk, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(AppSpace.sm))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
            Figure(stringResource(R.string.space_memory_total), insightsDuration(data?.totalMs ?: 0L), palette, Modifier.weight(1f))
            Figure(
                stringResource(R.string.space_memory_days),
                stringResource(R.string.space_memory_days_value, data?.readDays ?: 0),
                palette,
                Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun Figure(label: String, value: String, palette: TabPalette, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.chip)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, color = palette.sheetInkSoft, fontSize = AppType.Caption)
        Text(
            value, color = palette.sheetInk, fontSize = AppType.Headline, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** A random highlighted line, with 换一句 to draw another. */
@Composable
private fun HighlightSection(
    data: MemoryCardData?,
    palette: TabPalette,
    motion: MemoryMotion,
    index: Int,
    onIndex: (Int) -> Unit
) {
    val lines = data?.lines.orEmpty()
    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty() && index !in lines.indices) onIndex(lines.indices.random())
    }
    val line = lines.getOrNull(index)
    Crossfade(
        targetState = line,
        animationSpec = if (motion == MemoryMotion.None) snap() else tween(if (motion == MemoryMotion.Full) 220 else REDUCED_MS),
        label = "memoryLine"
    ) { shown ->
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.chip)
                .padding(14.dp)
        ) {
            if (shown == null) {
                Text(stringResource(R.string.space_memory_no_line), color = palette.sheetInkSoft, fontSize = AppType.BodySmall)
            } else {
                Text(
                    shown.text, color = palette.sheetInk, fontSize = AppType.Subhead, lineHeight = 24.sp,
                    fontFamily = resolveAppFontFamily(KaiTi), maxLines = 6, overflow = TextOverflow.Ellipsis
                )
                if (shown.note.isNotBlank()) {
                    Text(
                        stringResource(R.string.space_reunion_your_note, shown.note), color = palette.sheetInkSoft,
                        fontSize = AppType.Footnote, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = AppSpace.sm)
                    )
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = AppSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            if (data != null && (data.highlightCount > 0 || data.noteCount > 0)) {
                Text(
                    stringResource(R.string.space_memory_counts, data.highlightCount, data.noteCount),
                    color = palette.sheetInkSoft, fontSize = AppType.Caption
                )
            }
        }
        if (lines.size > 1) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.chip)
                    .clickable(role = Role.Button) { onIndex((lines.indices - index).random()) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.ArrowsClockwise, contentDescription = null, tint = palette.sheetInk, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(AppSpace.xs))
                Text(
                    stringResource(R.string.space_memory_next_line), color = palette.sheetInk,
                    fontSize = AppType.Caption, fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/** 写下的话: what was written about this book in Space, and room for one more line. */
@Composable
private fun WordsSection(
    data: MemoryCardData?,
    palette: TabPalette,
    draft: String,
    onDraft: (String) -> Unit,
    onWrite: (String) -> Unit,
    onDeleteWord: (SpaceReflectionEntity) -> Unit
) {
    val words = data?.words.orEmpty()
    val zone = ZoneId.systemDefault()
    val deleteLabel = stringResource(R.string.space_delete)
    val menuWidth = annotationMenuWidth(listOf(deleteLabel), extraWidth = 66.dp, fontSize = AppType.BodySmall)
    words.forEach { word ->
        key(word.id) {
            MemoryWordRow(
                text = word.text,
                date = shortDate(Instant.ofEpochMilli(word.createdAt).atZone(zone).toLocalDate()),
                ink = palette.sheetInk,
                softInk = palette.sheetInkSoft,
                deleteLabel = deleteLabel,
                menuWidth = menuWidth,
                onDelete = { onDeleteWord(word) }
            )
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val latestDraft = rememberUpdatedState(draft)
    val submit = {
        val text = latestDraft.value.trim()
        if (text.isNotEmpty()) {
            onWrite(text)
            onDraft("")
            keyboard?.hide()
        }
    }
    LumiTextField(
        value = draft,
        onValueChange = { onDraft(it.take(LumiSpaceViewModel.MAX_REFLECTION_LENGTH)) },
        placeholder = { Text(stringResource(R.string.space_memory_words_hint)) },
        maxLines = 4,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        trailingIcon = if (draft.isNotBlank()) {
            {
                Icon(
                    AppIcons.CheckCircle,
                    contentDescription = stringResource(R.string.space_reunion_reply_save),
                    tint = AppColors.Accent,
                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(50)).clickable { submit() }
                )
            }
        } else null,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun MemoryWordRow(
    text: String,
    date: String,
    ink: Color,
    softInk: Color,
    deleteLabel: String,
    menuWidth: Dp,
    onDelete: () -> Unit
) {
    val host = LocalLiquidGlassMenuHost.current
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val radius = with(LocalDensity.current) { 12.dp.toPx() }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    fun showMenu(press: Offset?): Boolean {
        val row = coordinates?.takeIf { it.isAttached } ?: return false
        if (host == null) return false
        // A long entry can extend beyond the scroll viewport. Anchor to the actual touch.
        val center = press?.let { row.localToRoot(it) } ?: row.boundsInRoot().center
        focus.clearFocus()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        host.show(
            LiquidGlassMenuSpec(
                anchorBounds = Rect(center, radius),
                width = menuWidth,
                keepTriggerInteractive = false,
                preferAbove = true,
                items = listOf(LiquidGlassMenuItem(deleteLabel, AppIcons.Trash, destructive = true, onClick = onDelete))
            )
        )
        return true
    }
    val openMenu by rememberUpdatedState(::showMenu)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp)
            .onGloballyPositioned { coordinates = it }
            .semantics(mergeDescendants = true) { onLongClick(deleteLabel) { openMenu(null) } }
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { openMenu(it) }, onTap = { focus.clearFocus() })
            }
            .padding(vertical = AppSpace.sm),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text, color = ink, fontSize = AppType.BodySmall, lineHeight = 21.sp,
            fontFamily = resolveAppFontFamily(KaiTi), modifier = Modifier.weight(1f)
        )
        Text(
            date, color = softInk, fontSize = AppType.Caption,
            modifier = Modifier.padding(start = AppSpace.sm, top = 2.dp)
        )
    }
}
