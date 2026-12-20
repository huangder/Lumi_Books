package com.huangder.lumibooks.ui.space.wall

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import com.huangder.lumibooks.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.animation.bookCoverMemoryCacheKey
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.spaceWaveItem
import com.huangder.lumibooks.ui.space.stickers.drawerLiftScale
import com.huangder.lumibooks.ui.space.stickers.DieCutSticker
import com.huangder.lumibooks.ui.space.stickers.DefaultPeelDirection
import com.huangder.lumibooks.ui.space.stickers.peelDirection
import com.huangder.lumibooks.ui.space.stickers.PEEL_UP_MS
import com.huangder.lumibooks.ui.space.stickers.PEEL_DOWN_MS
import com.huangder.lumibooks.ui.space.stickers.stickerAssetModel
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

const val WALL_MIN_SCALE = 0.25f
const val WALL_MAX_SCALE = 3f
private const val LIFT_SCALE = 0.22f
private const val MAX_TILT = 8f
private val TrashSize = 64.dp
/** Selection frame margin around an item, in wall units. */
private const val FRAME_PAD = 7f

/**
 * Where the reader is looking on the unbounded wall: [offset] is the screen position of the
 * wall origin and [scale] the zoom. Both are read only in layer and draw lambdas, so panning
 * and pinching never recompose the stickers.
 */
@Stable
class WallCamera {
    var offset by mutableStateOf(Offset.Unspecified)
    var scale by mutableFloatStateOf(1f)

    fun zoomAround(pivot: Offset, newScale: Float) {
        val s = newScale.coerceIn(WALL_MIN_SCALE, WALL_MAX_SCALE)
        offset = (offset - pivot) * (s / scale) + pivot
        scale = s
    }
}

/** Where an item sits while a hand is on it, before the database has caught up. */
data class WallTransform(val x: Float, val y: Float, val rotation: Float, val scale: Float)

private fun SpaceWallItemEntity.transform() = WallTransform(x, y, rotation, scale)

/**
 * Everything that is mid-gesture on the wall. Values are read in layer and draw lambdas, so a
 * drag never recomposes the stickers; only lifting and dropping do, once each.
 */
@Stable
class WallInteraction {
    var editMode by mutableStateOf(false)
    var selectedId by mutableStateOf<String?>(null)
    var liftedId by mutableStateOf<String?>(null)
        internal set
    internal var contactDirection by mutableStateOf(DefaultPeelDirection)
    internal val lift = Animatable(0f)
    internal val sheen = Animatable(1f)
    internal val trash = Animatable(0f)
    internal var live by mutableStateOf<WallTransform?>(null)
    internal var tiltX by mutableFloatStateOf(0f)
    internal var tiltY by mutableFloatStateOf(0f)
    var overTrash by mutableStateOf(false)
        internal set
    /** Dropped transforms waiting for the database row to match. */
    internal val pending = mutableStateMapOf<String, WallTransform>()
    internal var wobbleId by mutableStateOf<String?>(null)
    internal val wobble = Animatable(1f)
    internal var poppedId by mutableStateOf<String?>(null)
    private var pendingImage: CompletableDeferred<Unit>? = null

    internal fun stickerReady(id: String) {
        if (poppedId == id) pendingImage?.complete(Unit)
    }

    internal var initialBend by mutableFloatStateOf(1f)
    internal var popFromLift by mutableStateOf(false)
    internal val pop = Animatable(1f)
    internal var trashVisible by mutableStateOf(false)

    /**
     * Holds [id] at its "just arriving" pose until [shown] returns, then lets it land: dropped
     * from the finger it settles from lifted size with a small press; added from a menu it
     * bounces in.
     */
    suspend fun land(id: String, fromLift: Boolean, motion: Boolean, bend: Float, shown: suspend () -> Unit) {
        poppedId = id
        pendingImage?.cancel()
        val ready = if (fromLift || id.startsWith("sticker-")) CompletableDeferred<Unit>() else null
        pendingImage = ready
        initialBend = bend
        popFromLift = fromLift
        pop.snapTo(0f)
        try {
            // Room can emit a new row several frames before its image is ready.
            if (ready != null) kotlinx.coroutines.withTimeoutOrNull(2000L) { ready.await() }
            shown()
            if (poppedId != id) return
            when {
                !motion -> pop.snapTo(1f)
                fromLift || id.startsWith("sticker-") || id.startsWith("cover-") || id.startsWith("note-") -> pop.animateTo(1f, tween(PEEL_DOWN_MS))
                else -> pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 380f))
            }
        } finally {
            if (poppedId == id) {
                pendingImage = null
                poppedId = null
            }
        }
    }

    val dragging: Boolean get() = liftedId != null

    /** Screen pixels (wall canvas space) to wall units, exactly as the wall is drawn right now. */
    var toWall: (Offset) -> Offset = { Offset.Zero }
        internal set

    /** Pixels per wall unit on screen right now (zoom × density). */
    var pixelsPerUnit: () -> Float = { 1f }
        internal set

    /** Wall units to screen pixels (wall canvas space), exactly as the wall is drawn right now. */
    var toScreen: (Offset) -> Offset = { Offset.Unspecified }
        internal set

    /** An item drawn elsewhere for now (the memory card holds it); the wall leaves its spot empty. */
    var hiddenId by mutableStateOf<String?>(null)

    internal fun transformOf(item: SpaceWallItemEntity): WallTransform =
        (if (item.id == liftedId) live else null) ?: pending[item.id] ?: item.transform()
}

/** Wall callbacks, grouped so the canvas signature stays readable. */
class WallActions(
    val onBlankTap: () -> Unit,
    val onItemTap: (SpaceWallItemEntity) -> Unit,
    val onBlankLongPress: (wall: Offset) -> Unit,
    val onCommit: (id: String, transform: WallTransform) -> Unit,
    val onTrash: (SpaceWallItemEntity) -> Unit,
)

/**
 * The handbook wall. Paper and grid are drawn in screen space; everything pinned to it lives
 * in wall space under one transformed layer. One gesture detector decides what a touch means:
 * a tap, a pan of the wall (with glide), a long-press that lifts an item off the paper, or —
 * in edit mode — grabbing the item under the finger straight away.
 */
@Composable
fun WallCanvas(
    items: List<SpaceWallItemEntity>,
    booksById: Map<String, Book>,
    colors: SpaceColors,
    camera: WallCamera,
    interaction: WallInteraction,
    entrance: () -> Float,
    actions: WallActions,
    modifier: Modifier = Modifier,
    /** Screen-space lift applied on top of the camera while the panel moves (px). */
    viewShiftY: () -> Float = { 0f },
    /** Extra zoom around the screen centre while the panel moves. */
    viewZoom: () -> Float = { 1f },
    trashBottomPadding: Dp = 0.dp,
    viewShiftX: () -> Float = { 0f },
) {
    val density = LocalDensity.current
    val visible = remember(items, booksById) {
        items.filter { !it.deleted && (it.type != SpaceWallItemEntity.TYPE_BOOK || it.refId in booksById) }
    }
    val latestItems by rememberUpdatedState(visible)
    val latestActions by rememberUpdatedState(actions)
    val haptic = LocalHapticFeedback.current
    val motion = LocalMotionEnabled.current && !colors.eInk
    val view = remember(camera) { WallView(camera) }
    view.shiftX = viewShiftX
    view.shiftY = viewShiftY
    view.zoom = viewZoom
    interaction.toWall = { view.toWall(it, density.density) }
    interaction.pixelsPerUnit = { view.screenScale() * density.density }
    interaction.toScreen = { wall ->
        val o = view.screenOffset()
        val s = view.screenScale() * density.density
        if (o == Offset.Unspecified) o else Offset(o.x + wall.x * s, o.y + wall.y * s)
    }
    val trashBottomPx = with(density) { (trashBottomPadding + 36.dp + TrashSize / 2).toPx() }
    val trashRadiusPx = with(density) { 64.dp.toPx() }

    // A drop is persisted asynchronously; forget the override once the row agrees with it.
    LaunchedEffect(items) {
        for ((id, t) in interaction.pending.toMap()) {
            val row = items.firstOrNull { it.id == id }
            if (row == null || (abs(row.x - t.x) < 0.01f && abs(row.y - t.y) < 0.01f &&
                    abs(row.rotation - t.rotation) < 0.01f && abs(row.scale - t.scale) < 0.001f)
            ) interaction.pending.remove(id)
        }
    }

    // A new paper fades in over the old one.
    val surface = colors.surface
    var shownSurface by remember { mutableStateOf(surface) }
    var leavingSurface by remember { mutableStateOf<WallSurface?>(null) }
    val paperFade = remember { Animatable(1f) }
    LaunchedEffect(surface) {
        if (surface == shownSurface) return@LaunchedEffect
        leavingSurface = shownSurface
        shownSurface = surface
        if (motion) {
            paperFade.snapTo(0f)
            paperFade.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
        } else {
            paperFade.snapTo(1f)
        }
        leavingSurface = null
    }
    val texture by rememberWallTexture(shownSurface)
    val leavingTexture = leavingSurface?.let { rememberWallTexture(it).value }

    // Keep a band of off-screen items warm. Recompose only when membership changes,
    // never for each pixel of the pan. Hit testing and exports still see the whole wall.
    val entries = remember(visible) {
        visible.mapIndexed { index, row ->
            val (w, h) = WallPlacement.footprint(row.type, row.styleJson)
            WallEntry(index, row, hypot(w, h) / 2f + 32f)
        }
    }
    val window by remember(view, density) {
        derivedStateOf(structuralEqualityPolicy()) {
            val size = view.size
            val origin = view.screenOffset()
            if (size == IntSize.Zero || origin == Offset.Unspecified) null
            else wallWindow(origin, size, view.screenScale() * density.density)
        }
    }
    val inView by remember(entries, view, density, interaction) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (entries.size <= 40) return@derivedStateOf entries
            val bounds = window ?: return@derivedStateOf emptyList()
            val lifted = interaction.liftedId
            val popped = interaction.poppedId
            val pending = interaction.pending.toMap()
            entries.filter { entry ->
                val row = entry.row
                if (row.id == lifted || row.id == popped) true
                else {
                    val t = pending[row.id]
                    val padding = entry.radius * (t?.scale ?: row.scale) * 1.15f
                    val x = t?.x ?: row.x
                    val y = t?.y ?: row.y
                    x >= bounds.left - padding && x <= bounds.right + padding &&
                        y >= bounds.top - padding && y <= bounds.bottom + padding
                }
            }
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { view.size = it }
            .drawBehind {
                val o = view.screenOffset().takeIf { it != Offset.Unspecified } ?: Offset(size.width / 2, size.height / 2)
                val unit = view.screenScale() * density.density
                val fade = paperFade.value
                val leaving = leavingSurface
                if (leaving != null && fade < 1f) drawWallSurface(leaving, leavingTexture, o, unit)
                drawWallSurface(shownSurface, texture, o, unit, alpha = if (leaving != null) fade else 1f)
            }
            .pointerInput(camera, interaction, motion) {
                val env = GestureEnv(
                    view = view,
                    interaction = interaction,
                    items = { latestItems },
                    actions = { latestActions },
                    haptic = { haptic.performHapticFeedback(it) },
                    trashCenter = { Offset(size.width / 2f, size.height - trashBottomPx) },
                    trashRadius = trashRadiusPx,
                    motion = motion
                )
                detectWallGestures(env)
            }
    ) {
        val drawn = inView
        Layout(
            content = {
                drawn.forEach { (index, item) ->
                    key(item.id) {
                        WallItem(item, item.refId?.let(booksById::get), colors, index, entrance, interaction) {
                            latestActions.onItemTap(item)
                        }
                    }
                }
            },
            modifier = Modifier.graphicsLayer {
                val o = view.screenOffset()
                if (o != Offset.Unspecified) {
                    translationX = o.x
                    translationY = o.y
                }
                val s = view.screenScale()
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0f, 0f)
            }
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(Constraints()) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                val lifted = interaction.liftedId
                placeables.forEachIndexed { i, p ->
                    val item = drawn[i].row
                    p.place(
                        (item.x * density.density - p.width / 2f).roundToInt(),
                        (item.y * density.density - p.height / 2f).roundToInt(),
                        zIndex = if (item.id == lifted) 1f else 0f
                    )
                }
            }
        }
        TrashCan(interaction, colors, Modifier.align(Alignment.BottomCenter).padding(bottom = trashBottomPadding + 36.dp))
    }
}

@Composable
private fun TrashCan(interaction: WallInteraction, colors: SpaceColors, modifier: Modifier) {
    AnimatedVisibility(
        visible = interaction.trashVisible,
        enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.6f),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.6f),
        modifier = modifier
    ) {
        val over = interaction.overTrash
        val s by animateFloatAsState(if (over) 1.18f else 1f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "trash")
        Box(
            Modifier
                .size(TrashSize)
                .graphicsLayer { scaleX = s; scaleY = s }
                .then(if (colors.eInk) Modifier else Modifier.shadow(10.dp, CircleShape, spotColor = Color.Black.copy(alpha = 0.25f)))
                .clip(CircleShape)
                .background(if (over) Color(0xFFE5484D) else colors.panel),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.Trash, contentDescription = null, tint = if (over) Color.White else colors.ink, modifier = Modifier.size(26.dp))
        }
    }
}

// Round outwards in wall units. Small moves reuse the same set of preloaded items
// while the actual layer transform and hit testing stay pixel-precise.
internal fun wallWindow(origin: Offset, size: IntSize, pixelsPerUnit: Float): IntRect {
    val step = 128
    val preload = 96
    fun lower(px: Float) = floor(px / pixelsPerUnit / step).toInt() * step - preload
    fun upper(px: Float) = ceil(px / pixelsPerUnit / step).toInt() * step + preload
    return IntRect(lower(-origin.x), lower(-origin.y), upper(size.width - origin.x), upper(size.height - origin.y))
}

private data class WallEntry(val index: Int, val row: SpaceWallItemEntity, val radius: Float)

/**
 * The camera as seen on screen. While the panel moves, the wall eases and zooms around the
 * screen centre; doing that here instead of transforming the whole layer keeps the paper
 * covering every pixel.
 */
private class WallView(val camera: WallCamera) {
    var size by mutableStateOf(IntSize.Zero)
    var shiftY: () -> Float = { 0f }
    var shiftX: () -> Float = { 0f }
    var zoom: () -> Float = { 1f }
    var fling: Job? = null
    private var stoppedFling = false

    private val pivot get() = Offset(size.width / 2f, size.height / 2f)

    fun screenOffset(): Offset {
        val o = camera.offset
        if (o == Offset.Unspecified) return o
        return (o - pivot) * zoom() + pivot + Offset(shiftX(), shiftY())
    }

    fun screenScale(): Float = camera.scale * zoom()

    /** Screen point to the camera's own (unshifted) screen space. */
    fun toCamera(screen: Offset): Offset = (screen - Offset(shiftX(), shiftY()) - pivot) / zoom() + pivot

    /** Screen point to wall units. */
    fun toWall(screen: Offset, density: Float): Offset {
        val o = screenOffset().takeIf { it != Offset.Unspecified } ?: return Offset.Zero
        val s = screenScale()
        return Offset((screen.x - o.x) / s / density, (screen.y - o.y) / s / density)
    }

    fun stopFling(): Boolean {
        val was = fling?.isActive == true
        fling?.cancel()
        return was
    }
}

/** Wall point in screen pixels, for things drawn over the wall (menus, ghosts). */
fun WallCamera.wallToScreen(wall: Offset, density: Float): Offset =
    if (offset == Offset.Unspecified) Offset.Zero else Offset(offset.x + wall.x * density * scale, offset.y + wall.y * density * scale)

/** Topmost item under a wall point, respecting each item's rotation, scale and any live drag. */
internal fun hitTest(items: List<SpaceWallItemEntity>, interaction: WallInteraction, wall: Offset): SpaceWallItemEntity? {
    val lifted = interaction.liftedId
    val pending = interaction.pending.toMap()
    for (i in items.indices.reversed()) {
        val item = items[i]
        val t = (if (item.id == lifted) interaction.live else null) ?: pending[item.id]
        val dx = wall.x - (t?.x ?: item.x)
        val dy = wall.y - (t?.y ?: item.y)
        val (w, h) = WallPlacement.footprint(item.type, item.styleJson)
        val scale = t?.scale ?: item.scale
        val hw = w * scale / 2f
        val hh = h * scale / 2f
        if (dx * dx + dy * dy > hw * hw + hh * hh + 0.01f) continue
        val a = Math.toRadians(-(t?.rotation ?: item.rotation).toDouble())
        val c = cos(a)
        val s = sin(a)
        if (abs((dx * c - dy * s).toFloat()) <= hw && abs((dx * s + dy * c).toFloat()) <= hh) return item
    }
    return null
}

private class GestureEnv(
    val view: WallView,
    val interaction: WallInteraction,
    val items: () -> List<SpaceWallItemEntity>,
    val actions: () -> WallActions,
    val haptic: (HapticFeedbackType) -> Unit,
    val trashCenter: () -> Offset,
    val trashRadius: Float,
    val motion: Boolean,
)

private enum class Intent { Tap, Pan, Hold, Cancel }

private suspend fun PointerInputScope.detectWallGestures(env: GestureEnv) = coroutineScope {
    val view = env.view
    val interaction = env.interaction
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val stoppedFling = view.stopFling()
        val wallDown = view.toWall(down.position, density)
        val items = env.items()
        val hit = hitTest(items, interaction, wallDown)
        val edit = interaction.editMode
        val selected = if (edit) interaction.selectedId?.let { id -> items.firstOrNull { it.id == id } } else null

        // A corner handle of the selection frame scales the item.
        if (selected != null && !selected.locked && handleHit(env, selected, down.position, density)) {
            scaleByHandle(env, selected, down.position, this@coroutineScope)
            return@awaitEachGesture
        }

        // Decide what this touch is: let it move past slop, lift, or end.
        var intent = Intent.Cancel
        var multi = false
        val decided = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            var travel = Offset.Zero
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.count { it.pressed }
                if (pressed == 0) {
                    intent = if (event.changes.any { it.isConsumed }) Intent.Cancel else Intent.Tap
                    event.changes.forEach { it.consume() }
                    return@withTimeoutOrNull true
                }
                if (pressed > 1) {
                    multi = true
                    intent = Intent.Pan
                    return@withTimeoutOrNull true
                }
                travel += event.calculatePan()
                if (travel.getDistance() > viewConfiguration.touchSlop) {
                    intent = Intent.Pan
                    return@withTimeoutOrNull true
                }
            }
            @Suppress("UNREACHABLE_CODE")
            true
        }
        if (decided == null) intent = Intent.Hold

        when (intent) {
            Intent.Tap -> {
                if (stoppedFling) return@awaitEachGesture
                when {
                    hit == null && edit -> interaction.selectedId = null
                    hit == null -> env.actions().onBlankTap()
                    edit -> interaction.selectedId = hit.id
                    else -> {
                        if (hit.type == SpaceWallItemEntity.TYPE_STICKER || hit.type == SpaceWallItemEntity.TYPE_TEXT) {
                            launch { wobble(interaction, hit.id, env.motion) }
                        }
                        env.actions().onItemTap(hit)
                    }
                }
            }
            Intent.Hold -> {
                if (hit != null && hit.locked) {
                    // Locked items stay put; a long press only selects them.
                    if (edit) interaction.selectedId = hit.id
                    env.haptic(HapticFeedbackType.LongPress)
                    consumeUntilUp()
                } else if (hit != null) {
                    if (edit) interaction.selectedId = hit.id
                    env.haptic(HapticFeedbackType.SegmentTick)
                    dragItem(env, hit, this@coroutineScope, wallDown, lift = true)
                } else {
                    env.haptic(HapticFeedbackType.LongPress)
                    env.actions().onBlankLongPress(wallDown)
                    consumeUntilUp()
                }
            }
            Intent.Pan -> when {
                // With something selected, two fingers anywhere work that item.
                edit && selected != null && !selected.locked && multi -> dragItem(env, selected, this@coroutineScope, wallDown, lift = false)
                // In edit mode a single finger that starts on an item moves that item.
                edit && !multi && hit != null && !hit.locked -> {
                    interaction.selectedId = hit.id
                    dragItem(env, hit, this@coroutineScope, wallDown, lift = false, pinchTarget = selected)
                }
                else -> {
                    val handOver = panWall(env, this@coroutineScope, multi, handOverOnSecondFinger = edit && selected != null && !selected.locked)
                    if (handOver && selected != null) dragItem(env, selected, this@coroutineScope, wallDown, lift = false)
                }
            }
            Intent.Cancel -> Unit
        }
    }
}

/** Screen corners of the selection frame around [item], as drawn. */
private fun frameCorners(env: GestureEnv, item: SpaceWallItemEntity, density: Float): List<Offset> {
    val t = env.interaction.transformOf(item)
    val o = env.view.screenOffset().takeIf { it != Offset.Unspecified } ?: return emptyList()
    val ppu = env.view.screenScale() * density
    val center = Offset(o.x + t.x * ppu, o.y + t.y * ppu)
    val (w, h) = WallPlacement.footprint(item.type, item.styleJson)
    val hw = (w / 2f + FRAME_PAD) * t.scale * ppu
    val hh = (h / 2f + FRAME_PAD) * t.scale * ppu
    val a = Math.toRadians(t.rotation.toDouble())
    val c = cos(a).toFloat()
    val sn = sin(a).toFloat()
    return listOf(Offset(-hw, -hh), Offset(hw, -hh), Offset(-hw, hh), Offset(hw, hh)).map {
        Offset(center.x + it.x * c - it.y * sn, center.y + it.x * sn + it.y * c)
    }
}

private fun handleHit(env: GestureEnv, item: SpaceWallItemEntity, screen: Offset, density: Float): Boolean =
    frameCorners(env, item, density).any { (it - screen).getDistance() < 26f * density }

/** Dragging a corner handle scales the item around its centre. */
private suspend fun AwaitPointerEventScope.scaleByHandle(env: GestureEnv, item: SpaceWallItemEntity, start: Offset, scope: kotlinx.coroutines.CoroutineScope) {
    val interaction = env.interaction
    val t0 = interaction.transformOf(item)
    val o = env.view.screenOffset()
    val ppu = env.view.screenScale() * density
    val center = Offset(o.x + t0.x * ppu, o.y + t0.y * ppu)
    val startDist = (start - center).getDistance().coerceAtLeast(1f)
    interaction.live = t0
    interaction.liftedId = item.id
    var t = t0
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } >= 2) {
            interaction.live = null
            interaction.liftedId = null
            dragItem(env, item, scope, env.view.toWall(start, density), lift = false)
            return
        }
        val change = event.changes.firstOrNull { it.pressed } ?: break
        t = t0.copy(scale = (t0.scale * (change.position - center).getDistance() / startDist).coerceIn(0.3f, 4f))
        interaction.live = t
        event.changes.forEach { it.consume() }
    }
    interaction.pending[item.id] = t
    env.actions().onCommit(item.id, t)
    env.haptic(HapticFeedbackType.TextHandleMove)
    scope.launch {
        interaction.liftedId = null
        interaction.live = null
    }
}

private suspend fun AwaitPointerEventScope.consumeUntilUp() {
    while (true) {
        val event = awaitPointerEvent()
        event.changes.forEach { it.consume() }
        if (event.changes.none { it.pressed }) return
    }
}

private suspend fun wobble(interaction: WallInteraction, id: String, motion: Boolean) {
    if (!motion) return
    interaction.wobbleId = id
    interaction.wobble.snapTo(0f)
    interaction.wobble.animateTo(1f, tween(520, easing = LinearEasing))
}

/** Pan and pinch the wall, then let a pan glide on after release. */
/** Returns true when it stopped because a second finger asked to work the selected item. */
private suspend fun AwaitPointerEventScope.panWall(
    env: GestureEnv,
    scope: kotlinx.coroutines.CoroutineScope,
    startedMulti: Boolean,
    handOverOnSecondFinger: Boolean = false
): Boolean {
    val view = env.view
    val camera = view.camera
    if (camera.offset == Offset.Unspecified) {
        consumeUntilUp()
        return false
    }
    val tracker = VelocityTracker()
    var pressedCount = if (startedMulti) 2 else 1
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.count { it.pressed }
        if (pressed == 0) break
        if (handOverOnSecondFinger && pressed >= 2) return true
        if (pressed != pressedCount) {
            pressedCount = pressed
            tracker.resetTracking()
        }
        val zoom = event.calculateZoom()
        val pan = event.calculatePan()
        val centroid = event.calculateCentroid(useCurrent = true)
        if (centroid != Offset.Unspecified) tracker.addPosition(event.changes.first { it.pressed }.uptimeMillis, centroid)
        val z = view.zoom()
        if (zoom != 1f) camera.zoomAround(view.toCamera(event.calculateCentroid(useCurrent = false)), camera.scale * zoom)
        camera.offset += pan / z
        event.changes.forEach { if (it.positionChanged()) it.consume() }
    }
    val raw = tracker.calculateVelocity()
    val v = Offset(raw.x, raw.y) / view.zoom()
    val max = 9000f
    val clamped = Offset(v.x.coerceIn(-max, max), v.y.coerceIn(-max, max))
    if (env.motion && clamped.getDistance() > 120f) {
        view.fling = scope.launch {
            AnimationState(Offset.VectorConverter, camera.offset, clamped)
                .animateDecay(exponentialDecay(frictionMultiplier = 1.6f)) { camera.offset = value }
        }
    }
    return false
}

/**
 * The sticker comes off the paper: it springs up, its shadow drops away and softens, a glint
 * runs across it, and it leans into the direction it is dragged. A second finger scales and
 * turns it. Released over the bin it is thrown away; anywhere else it settles back down with
 * a small press and a tick.
 */
private suspend fun AwaitPointerEventScope.dragItem(
    env: GestureEnv,
    item: SpaceWallItemEntity,
    scope: kotlinx.coroutines.CoroutineScope,
    wallDown: Offset,
    lift: Boolean,
    pinchTarget: SpaceWallItemEntity? = item
) {
    val interaction = env.interaction
    val view = env.view
    val camera = view.camera
    var t = interaction.transformOf(item)
    val sticker = item.type == SpaceWallItemEntity.TYPE_STICKER ||
        item.type == SpaceWallItemEntity.TYPE_BOOK || item.type == SpaceWallItemEntity.TYPE_NOTE
    if (sticker) interaction.contactDirection = peelDirection(wallDown - Offset(t.x, t.y), t.rotation)
    val continuing = interaction.liftedId == item.id
    interaction.live = t
    interaction.liftedId = item.id
    interaction.overTrash = false
    interaction.trashVisible = true
    val lifting = scope.launch {
        if (!continuing) interaction.lift.snapTo(0f)
        val target = if (lift || sticker) 1f else 0.45f
        if (env.motion && sticker) interaction.lift.animateTo(target, tween(PEEL_UP_MS))
        else if (env.motion) interaction.lift.animateTo(target, spring(dampingRatio = 0.55f, stiffness = 520f))
        else interaction.lift.snapTo(target)
    }
    if (env.motion && lift && !sticker) scope.launch {
        interaction.sheen.snapTo(0f)
        interaction.sheen.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
    }
    // The first two fingers hold the item; any further finger slides the wall underneath it.
    val order = mutableListOf<androidx.compose.ui.input.pointer.PointerId>()
    var lastTime = 0L
    var lastPos = Offset.Unspecified
    while (true) {
        val event = awaitPointerEvent()
        val changes = event.changes
        changes.forEach { if (it.pressed && it.id !in order) order += it.id }
        order.removeAll { id -> changes.none { it.id == id && it.pressed } }
        if (order.isEmpty()) break
        // The first finger may cross slop before the second arrives. Undo that
        // provisional move and keep the selection from the start of the gesture.
        if (order.size >= 2 && pinchTarget?.id != item.id) {
            lifting.cancel()
            interaction.live = null
            interaction.liftedId = null
            interaction.overTrash = false
            interaction.trashVisible = false
            interaction.tiltX = 0f
            interaction.tiltY = 0f
            interaction.selectedId = pinchTarget?.id
            changes.forEach { it.consume() }
            if (pinchTarget != null && !pinchTarget.locked) {
                dragItem(env, pinchTarget, scope, wallDown, lift = false)
            } else {
                panWall(env, scope, startedMulti = true)
            }
            return
        }
        // Resolve at most two holders directly. No per-event map, sublists or filtered copies.
        val first = changes.first { it.id == order[0] }
        val second = if (order.size > 1) changes.first { it.id == order[1] } else null
        val p = first.takeIf { it.previousPressed }
        val q = second?.takeIf { it.previousPressed }
        val holder = p ?: q
        val ppu = view.screenScale() * density
        if (p != null && q != null) {
            val prevC = (p.previousPosition + q.previousPosition) / 2f
            val curC = (p.position + q.position) / 2f
            val prevV = q.previousPosition - p.previousPosition
            val curV = q.position - p.position
            val zoom = if (prevV.getDistance() > 1f) curV.getDistance() / prevV.getDistance() else 1f
            val rot = Math.toDegrees(
                (kotlin.math.atan2(curV.y, curV.x) - kotlin.math.atan2(prevV.y, prevV.x)).toDouble()
            ).toFloat().let { if (it > 180f) it - 360f else if (it < -180f) it + 360f else it }
            val pan = curC - prevC
            t = t.copy(x = t.x + pan.x / ppu, y = t.y + pan.y / ppu, rotation = t.rotation + rot, scale = (t.scale * zoom).coerceIn(0.3f, 4f))
        } else if (holder != null) {
            val pan = holder.position - holder.previousPosition
            t = t.copy(x = t.x + pan.x / ppu, y = t.y + pan.y / ppu)
        }
        if (order.size > 2 && camera.offset != Offset.Unspecified) {
            var d = Offset.Zero
            var count = 0
            for (change in changes) {
                if (change.pressed && change.previousPressed && change !== first && change !== second) {
                    d += change.position - change.previousPosition
                    count++
                }
            }
            if (count > 0) d /= count.toFloat()
            camera.offset += d / view.zoom()
            // Keep the held item under the fingers while the wall slides.
            t = t.copy(x = t.x - d.x / ppu, y = t.y - d.y / ppu)
        }
        interaction.live = t
        // Lean into the motion, like a sheet held at one corner.
        val now = changes.first().uptimeMillis
        val pos = holder?.position ?: lastPos
        if (lastPos != Offset.Unspecified && pos != Offset.Unspecified && now > lastTime) {
            val dt = (now - lastTime).coerceAtLeast(1L).toFloat()
            val vx = (pos.x - lastPos.x) / dt
            val vy = (pos.y - lastPos.y) / dt
            interaction.tiltY += ((vx * 6f).coerceIn(-MAX_TILT, MAX_TILT) - interaction.tiltY) * 0.35f
            interaction.tiltX += ((-vy * 6f).coerceIn(-MAX_TILT, MAX_TILT) - interaction.tiltX) * 0.35f
        }
        lastPos = pos
        lastTime = now
        val over = order.size == 1 && (first.position - env.trashCenter()).getDistance() < env.trashRadius
        if (over != interaction.overTrash) {
            interaction.overTrash = over
            if (over) env.haptic(HapticFeedbackType.TextHandleMove)
            scope.launch { interaction.trash.animateTo(if (over) 1f else 0f, spring(dampingRatio = 0.7f, stiffness = 600f)) }
        }
        changes.forEach { it.consume() }
    }
    val trashed = interaction.overTrash
    // Turned near level: settle it square, with a small tick.
    val turned = abs(t.rotation - item.rotation) > 0.5f
    val off = ((t.rotation % 360f) + 540f) % 360f - 180f
    val snapFrom = t.rotation
    val snapped = !trashed && turned && abs(off) < ROTATION_SNAP && abs(off) > 0.01f
    if (snapped) t = t.copy(rotation = t.rotation - off)
    if (trashed) {
        env.actions().onTrash(item)
    } else {
        interaction.pending[item.id] = t
        env.actions().onCommit(item.id, t)
    }
    env.haptic(HapticFeedbackType.TextHandleMove)
    if (snapped) {
        val target = t
        if (env.motion) scope.launch {
            androidx.compose.animation.core.animate(snapFrom, target.rotation, animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f)) { r, _ ->
                if (interaction.liftedId == item.id) interaction.live = target.copy(rotation = r)
            }
        } else interaction.live = target
    }
    interaction.trashVisible = false
    scope.launch {
        if (trashed) {
            interaction.lift.snapTo(0f)
        } else if (env.motion && sticker) {
            interaction.lift.animateTo(0f, tween(PEEL_DOWN_MS))
        } else if (env.motion) {
            // An underdamped spring dips a little below rest: the 1.0 → 0.98 → 1.0 press.
            interaction.lift.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = 650f))
        } else {
            interaction.lift.snapTo(0f)
        }
        interaction.tiltX = 0f
        interaction.tiltY = 0f
        if (interaction.liftedId == item.id) {
            interaction.liftedId = null
            interaction.live = null
        }
        interaction.overTrash = false
        interaction.trashVisible = false
        interaction.trash.snapTo(0f)
    }
}

/** Sheets fall onto the wall one after another, tilt, bounce and settle. */
private const val ROTATION_SNAP = 4f

// Leave all items the full 520 ms to land before the 1200 ms entrance ends.
internal fun entranceLocal(progress: Float, index: Int): Float =
    ((progress * 1200f - (index * 60f).coerceAtMost(680f)) / 520f).coerceIn(0f, 1f)

private fun overshoot(t: Float): Float {
    val s = 1.9f
    val u = t - 1f
    return u * u * ((s + 1f) * u + s) + 1f
}

@Composable
private fun WallItem(
    item: SpaceWallItemEntity,
    book: Book?,
    colors: SpaceColors,
    index: Int,
    entrance: () -> Float,
    interaction: WallInteraction,
    onOpen: () -> Unit
) {
    val (wDp, hDp) = WallPlacement.footprint(item.type, item.styleJson)
    val dropSide = if (index % 2 == 0) 1f else -1f
    // A grab should invalidate only the two items changing state on a dense wall.
    val lifted by remember(interaction, item.id) { derivedStateOf { interaction.liftedId == item.id } }
    val popping by remember(interaction, item.id) { derivedStateOf { interaction.poppedId == item.id } }
    val selected by remember(interaction, item.id) {
        derivedStateOf { interaction.editMode && interaction.selectedId == item.id }
    }
    val sticker = item.type == SpaceWallItemEntity.TYPE_STICKER ||
        item.type == SpaceWallItemEntity.TYPE_BOOK || item.type == SpaceWallItemEntity.TYPE_NOTE
    val motion = LocalMotionEnabled.current && !colors.eInk
    val peel: (() -> Float)? = when {
        !motion || !sticker -> null
        lifted -> { { interaction.lift.value } }
        popping -> { { interaction.initialBend * (1f - interaction.pop.value) } }
        else -> null
    }
    val description = when (item.type) {
        SpaceWallItemEntity.TYPE_BOOK -> listOfNotNull(book?.title, book?.author?.takeIf { it.isNotBlank() }).joinToString(", ")
        SpaceWallItemEntity.TYPE_TEXT -> stringResource(R.string.space_text) + ", " + item.text.orEmpty()
        SpaceWallItemEntity.TYPE_NOTE -> stringResource(R.string.space_note) + ", " + item.text.orEmpty()
        else -> stringResource(R.string.space_wall_entry,
            stringResource(if (item.styleJson.contains("\"file\"")) R.string.space_photo else R.string.space_sticker), index + 1)
    }
    val locked = stringResource(R.string.space_locked_state)
    Box(
        Modifier
            .size(wDp.dp, hDp.dp)
            .spaceWaveItem(weight = if (item.type == SpaceWallItemEntity.TYPE_BOOK) .88f else 1.08f)
            .clearAndSetSemantics {
                contentDescription = description
                if (item.locked) stateDescription = locked
                if (interaction.editMode) {
                    this.selected = selected
                    onClick { interaction.selectedId = item.id; true }
                } else if (item.type == SpaceWallItemEntity.TYPE_BOOK || item.type == SpaceWallItemEntity.TYPE_NOTE) {
                    onClick { onOpen(); true }
                }
            }
            .graphicsLayer {
                val t = if (lifted) interaction.transformOf(item) else interaction.pending[item.id] ?: item.transform()
                translationX = (t.x - item.x) * density
                translationY = (t.y - item.y) * density
                val local = entranceLocal(entrance(), index)
                val e = overshoot(local)
                val lift = if (lifted) interaction.lift.value else 0f
                val trash = if (lifted) interaction.trash.value else 0f
                val pop = if (popping) interaction.pop.value else 1f
                val wob = if (item.id == interaction.wobbleId) {
                    val p = interaction.wobble.value
                    sin(p * PI.toFloat() * 5f) * (1f - p) * 7f
                } else 0f
                val fromLift = popping && interaction.popFromLift
                // Dropped straight off the finger, it turns into its own tilt as it settles.
                val landTurn = if (fromLift) -(1f - pop) * t.rotation else 0f
                rotationZ = t.rotation + (1f - local) * 14f * dropSide + wob + landTurn
                translationY += (1f - e) * -140.dp.toPx()
                alpha = FastOutSlowInEasing.transform((local * 2.2f).coerceAtMost(1f)) * (1f - trash * 0.35f) *
                    (if (fromLift) 1f else pop.coerceIn(0f, 1f).let { 0.3f + 0.7f * it }) *
                    (if (item.id == interaction.hiddenId) 0f else 1f)
                val entranceScale = 1.12f - 0.12f * e
                val growth = if (fromLift) drawerLiftScale(interaction.initialBend) - 1f else .3f
                val s = t.scale * (1f + LIFT_SCALE * lift) * entranceScale * (1f - 0.45f * trash) * (1f + growth * (1f - pop))
                scaleX = s
                scaleY = s
                if (lift > 0.001f) {
                    rotationX = interaction.tiltX * lift
                    rotationY = interaction.tiltY * lift
                    cameraDistance = 14f * density
                }
            }
    ) {
        if (lifted && motion && !sticker) LiftShadow(interaction)
        Box(
            Modifier
                .fillMaxSize()
                .then(if (lifted && motion && !sticker) Modifier.sheen(interaction) else Modifier)
        ) {
            WallItemContent(item, book, colors, peelAmount = peel,
                onImageReady = if (item.type == SpaceWallItemEntity.TYPE_STICKER && popping) {
                    { _ -> interaction.stickerReady(item.id) }
                } else null,
                direction = if (lifted) interaction.contactDirection else DefaultPeelDirection)
        }
        if (selected) SelectionFrame(colors, item)
    }
}

@Composable
internal fun WallItemContent(
    item: SpaceWallItemEntity, book: Book?, colors: SpaceColors,
    onImageReady: ((Boolean) -> Unit)? = null,
    onClipReady: ((Boolean) -> Unit)? = null,
    peelAmount: (() -> Float)? = null,
    direction: Offset = DefaultPeelDirection
) {
    when (item.type) {
        SpaceWallItemEntity.TYPE_BOOK -> if (book != null) CoverSticker(item, book, colors, onImageReady, onClipReady, peelAmount, direction)
        SpaceWallItemEntity.TYPE_STICKER -> ImageSticker(item, colors, onImageReady, peelAmount, direction)
        SpaceWallItemEntity.TYPE_TEXT -> WallTextSticker(item, colors, Modifier.fillMaxSize())
        SpaceWallItemEntity.TYPE_NOTE -> {
            val paper = if (peelAmount == null) Modifier else
                paperPeelModifier(item, null, colors, direction, peelAmount)
            WallNoteSticker(item, colors, Modifier.fillMaxSize().then(paper))
        }
    }
}

/** A soft shadow that drops away and blurs as the item comes up. Drawn larger than the item. */
@Composable
private fun LiftShadow(interaction: WallInteraction) {
    val canBlur = Build.VERSION.SDK_INT >= 31
    Box(
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val grow = 28.dp.roundToPx()
                val p = measurable.measure(Constraints.fixed(constraints.maxWidth + grow * 2, constraints.maxHeight + grow * 2))
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(-grow, -grow) }
            }
            .graphicsLayer {
                val lift = interaction.lift.value.coerceIn(0f, 1.2f)
                translationY = 10.dp.toPx() * lift
                alpha = (0.32f * lift).coerceIn(0f, 0.4f)
                renderEffect = if (canBlur && lift > 0.02f) {
                    val r = 18.dp.toPx() * lift
                    BlurEffect(r, r, TileMode.Decal)
                } else null
            }
            .padding(28.dp)
    ) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp)).background(Color.Black))
    }
}

/** One diagonal glint across the item as it is picked up; painted only on its own pixels. */
private fun Modifier.sheen(interaction: WallInteraction): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val p = interaction.sheen.value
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

@Composable
private fun SelectionFrame(colors: SpaceColors, item: SpaceWallItemEntity) {
    val locked = item.locked
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val pad = FRAME_PAD.dp.toPx()
                val scale = item.scale.coerceAtLeast(0.3f)
                val w = 1.6.dp.toPx() / scale
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(-pad, -pad),
                    size = Size(size.width + pad * 2, size.height + pad * 2),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                    style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx() / scale, 5.dp.toPx() / scale)))
                )
                val r = 4.dp.toPx() / scale
                if (!locked) listOf(Offset(-pad, -pad), Offset(size.width + pad, -pad), Offset(-pad, size.height + pad), Offset(size.width + pad, size.height + pad)).forEach {
                    drawCircle(Color.White, r * 1.4f, it)
                    drawCircle(colors.accent, r, it)
                }
            }
    )
}

/** Coil model for a sticker row: bundled art by asset path, or an imported photo by file. */
@Composable
internal fun stickerModel(item: SpaceWallItemEntity): Any? {
    val context = LocalContext.current
    return remember(item.styleJson) {
        runCatching {
            val o = org.json.JSONObject(item.styleJson)
            when {
                o.has("src") -> stickerAssetModel(o.getString("src"))
                o.has("file") -> java.io.File(context.filesDir, o.getString("file"))
                else -> null
            }
        }.getOrNull()
    }
}

@Composable
private fun ImageSticker(item: SpaceWallItemEntity, colors: SpaceColors, onReady: ((Boolean) -> Unit)?,
    peelAmount: (() -> Float)?, direction: Offset) {
    val model = stickerModel(item)
    if (model == null) {
        LaunchedEffect(Unit) { onReady?.invoke(false) }
        return
    }
    val imported = item.refId?.startsWith(IMPORTED_PREFIX) == true
    if (imported) {
        val (edgeHex, edgeW, cutout) = remember(item.styleJson) {
            runCatching {
                val o = org.json.JSONObject(item.styleJson)
                Triple(o.optString("edge").takeIf { it.isNotBlank() },
                    o.optDouble("edgeW", 5.0).toFloat().coerceIn(0f, 8f), o.optBoolean("cutout"))
            }.getOrDefault(Triple(null, 5f, false))
        }
        val edge = wallEdgeColor(edgeHex, colors) ?: colors.stickerEdge
        DieCutSticker(
            model = model,
            modifier = if (cutout || colors.eInk || peelAmount != null) Modifier.fillMaxSize()
                else Modifier.fillMaxSize().shadow(4.dp, RoundedCornerShape(8.dp), spotColor = Color.Black.copy(alpha = 0.3f)),
            edgeColor = edge, edgeWidth = edgeW.dp,
            photoVeil = if (cutout) null else colors.artworkVeil,
            dim = if (colors.wallDark) .08f else 0f, decodeSize = 1024, onReady = onReady,
            peelAmount = peelAmount, direction = direction,
            shadowColor = if (colors.eInk) Color.Transparent else Color.Black.copy(alpha = .18f)
        )
    } else {
        DieCutSticker(
            model = model,
            modifier = Modifier.fillMaxSize(),
            edgeColor = colors.stickerEdge,
            edgeWidth = 3.dp,
            peelAmount = peelAmount, direction = direction,
            onReady = onReady,
            dim = if (colors.wallDark) 0.08f else 0f,
            shadowColor = if (colors.eInk) Color.Transparent else Color.Black.copy(alpha = 0.18f)
        )
    }
}

const val IMPORTED_PREFIX = "imported:"

@Composable
private fun CoverSticker(item: SpaceWallItemEntity, book: Book, colors: SpaceColors,
    onReady: ((Boolean) -> Unit)?, onClipReady: ((Boolean) -> Unit)?,
    peelAmount: (() -> Float)?, direction: Offset) {
    var loaded by remember(book.coverPath) { mutableStateOf(book.coverPath == null) }
    var decorated by remember(item.clip) { mutableStateOf(item.clip == null || WallPlacement.clipAsset(item.clip) == null) }
    val peel = if (peelAmount != null && loaded && decorated) {
        paperPeelModifier(item, book, colors, direction, peelAmount)
    } else Modifier
    val outer = RoundedCornerShape(9.dp)
    val inner = RoundedCornerShape(4.dp)
    Box(Modifier.fillMaxSize().then(peel)) {
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (colors.eInk) Modifier else Modifier.shadow(
                        elevation = 5.dp, shape = outer,
                        ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.32f)
                    )
                )
                .clip(outer)
                .background(colors.stickerEdge)
                .padding(5.dp)
                .clip(inner)
                .background(colors.grid)
                .drawWithContent {
                    drawContent()
                    if (colors.artworkVeil.alpha > 0f) drawRect(colors.artworkVeil)
                },
            contentAlignment = Alignment.Center
        ) {
            if (book.coverPath != null) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(book.coverPath)
                        .memoryCacheKey(bookCoverMemoryCacheKey(book.id, book.coverPath))
                        .size(480)
                        .build(),
                    contentDescription = book.title,
                    onSuccess = { loaded = true; onReady?.invoke(true) },
                    onError = { loaded = true; onReady?.invoke(false) },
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
        ProgressStamp(book, colors, Modifier.align(Alignment.BottomEnd))
        item.clip?.let { clip ->
            ClipDecoration(clip, item.clipOffset, colors, Modifier.align(Alignment.TopCenter)) { ok ->
                decorated = true
                onClipReady?.invoke(ok)
            }
        }
    }
}

/** Nomo-style hand stamp: a fat reading percentage. */
@Composable
internal fun ProgressStamp(book: Book, colors: SpaceColors, modifier: Modifier) {
    val percent = (book.readingProgress.coerceIn(0f, 1f) * 100).roundToInt()
    val family = resolveAppFontFamily(KaiTi)
    Box(modifier.graphicsLayer { translationX = 10.dp.toPx(); translationY = 12.dp.toPx() }) {
        OutlinedLabel("$percent%", 25.sp, family, colors)
    }
}

@Composable
private fun OutlinedLabel(text: String, size: androidx.compose.ui.unit.TextUnit, family: androidx.compose.ui.text.font.FontFamily, colors: SpaceColors) {
    Box {
        Text(
            text, fontSize = size, fontFamily = family, fontWeight = FontWeight.Black, color = colors.stickerEdge,
            style = TextStyle(drawStyle = Stroke(width = 9f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        )
        Text(text, fontSize = size, fontFamily = family, fontWeight = FontWeight.Black, color = colors.ink.takeIf { !colors.wallDark } ?: Color(0xFF1E1B18))
    }
}

/** Clip art from the bundled sticker sheet, pinned over the cover's top edge. */
@Composable
internal fun ClipDecoration(kind: String, offset: Float, colors: SpaceColors, modifier: Modifier,
    onReady: ((Boolean) -> Unit)? = null) {
    val asset = WallPlacement.clipAsset(kind) ?: return
    val tape = WallPlacement.isTapeClip(kind)
    val w = if (tape) 70.dp else 34.dp
    val h = if (tape) 30.dp else 46.dp
    Box(
        modifier
            .size(w, h)
            .graphicsLayer {
                translationX = offset * (WallPlacement.COVER_WIDTH * 0.36f).dp.toPx()
                translationY = -(if (tape) 12.dp else 20.dp).toPx()
                rotationZ = if (tape) offset * 14f else offset * 8f
            }
    ) {
        DieCutSticker(
            model = stickerAssetModel(asset),
            modifier = Modifier.fillMaxSize(),
            edgeWidth = 0.dp,
            dim = if (colors.wallDark) 0.1f else 0f,
            shadowColor = if (colors.eInk) Color.Transparent else Color.Black.copy(alpha = 0.22f),
            shadowOffset = 1.dp,
            decodeSize = 256, onReady = onReady
        )
    }
}
