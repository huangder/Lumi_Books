package com.huangder.lumibooks.ui.space

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import kotlinx.coroutines.flow.debounce
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.wall.WALL_MAX_SCALE
import com.huangder.lumibooks.ui.space.wall.WALL_MIN_SCALE
import com.huangder.lumibooks.ui.space.wall.WallBox
import com.huangder.lumibooks.ui.space.wall.WallCamera
import com.huangder.lumibooks.ui.space.wall.WallCanvas
import com.huangder.lumibooks.ui.space.compose.ComposerEdit
import com.huangder.lumibooks.ui.space.compose.ComposerMode
import com.huangder.lumibooks.ui.space.compose.SpaceComposerSheet
import com.huangder.lumibooks.ui.space.wall.WallActions
import com.huangder.lumibooks.ui.space.wall.WallInteraction
import com.huangder.lumibooks.ui.space.wall.wallToScreen
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.flow.first
import com.huangder.lumibooks.ui.space.wall.WallPlacement
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppSurfaceRole
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The entrance plays once per process: the first time Space is shown after launch. */
private object SpaceEntrance {
    var played = false
}

private const val HALF_FRACTION = 0.48f

internal fun spaceSidePanelWidth(width: Dp, height: Dp): Dp =
    if (width >= 840.dp && height >= 600.dp && width > height) (width * .4f).coerceIn(360.dp, 480.dp)
    else 0.dp
private val CollapseDistance = 72.dp
private val RubberLimit = 220.dp
private const val FLING_VELOCITY = 1400f
private val PanelShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
private val PanelCorner = 30.dp

private fun <T> settleSpec(): AnimationSpec<T> = spring(dampingRatio = 0.82f, stiffness = 420f)

/**
 * LUMI Space: the handbook wall with the day's panel over it. The panel rests at half height,
 * opens to full, or slides away entirely to hand the screen to the wall (the handbook page,
 * where the tab bar steps aside and a back button appears).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, kotlinx.coroutines.FlowPreview::class)
@Composable
internal fun LumiSpaceHome(
    lastReadBook: Book?,
    booksById: Map<String, Book>,
    todayReadingTimeMs: Long,
    dailyGoalMinutes: Int,
    weekRead: List<Boolean>,
    todayIndex: Int,
    streakDays: Int,
    avatarUri: String?,
    onOpenBook: (Book, Rect?) -> Unit,
    onImportClick: () -> Unit,
    onOpenGoal: () -> Unit,
    onAvatarClick: () -> Unit,
    onTabBarVisibleChange: (Boolean) -> Unit,
    viewModel: LumiSpaceViewModel,
    modifier: Modifier = Modifier,
    /** Recently read books other than the continue-reading one, newest first. */
    recentBooks: List<Book> = emptyList(),
    /** Opens the cross-book highlights and notes feed. */
    onOpenDrawer: () -> Unit = {},
    /** Opens one book's highlights and notes page (全部笔记 on the memory card). */
    onOpenNotes: (Book) -> Unit = {}
) {
    val wallPaper by viewModel.wallPaper.collectAsStateWithLifecycle()
    val wallTone by viewModel.wallTone.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val colors = rememberSpaceColors(wallPaper, wallTone)
    var exportOpen by remember { mutableStateOf(false) }
    var backgroundOpen by remember { mutableStateOf(false) }
    val items by viewModel.wallItems.collectAsStateWithLifecycle()
    val nickname by viewModel.nickname.collectAsStateWithLifecycle()
    val slogan by viewModel.slogan.collectAsStateWithLifecycle()
    val reunionDays by viewModel.reunionDays.collectAsStateWithLifecycle()
    val drawerSummary by viewModel.drawerSummary.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshToday()
        viewModel.refreshSlogan()
        viewModel.reloadPhotoLibrary()
    }
    val eInk = LocalEInkMode.current
    val motion = LocalMotionEnabled.current && !eInk
    val isLiquidGlass = LocalAppTheme.current == "liquid_glass" && !eInk
    val canBlur = Build.VERSION.SDK_INT >= 31 && !LocalReduceTransparency.current && !eInk
    val context = androidx.compose.ui.platform.LocalContext.current
    val savedView = remember { context.getSharedPreferences("space_view", 0) }
    val restored = remember { savedView.contains("zoom") }
    val underWelcome = LocalSpaceWave.current != null
    val entrance = remember { Animatable(if (underWelcome || restored || SpaceEntrance.played || !motion) 1f else 0f) }
    val camera = remember { WallCamera() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val wallBackdrop = rememberLayerBackdrop()
    val interaction = remember { WallInteraction() }
    val memory = remember { MemoryCardState(interaction, scope) }
    memory.motion = when {
        eInk -> MemoryMotion.None
        !motion -> MemoryMotion.Reduced
        else -> MemoryMotion.Full
    }
    val memoryBookId = memory.item?.refId
    val memoryData by remember(memoryBookId) {
        memoryBookId?.let(viewModel::memoryCard) ?: kotlinx.coroutines.flow.flowOf(null)
    }.collectAsStateWithLifecycle(null)
    val stickers by viewModel.stickers.collectAsStateWithLifecycle()
    val imported by viewModel.imported.collectAsStateWithLifecycle()
    val recentStickers by viewModel.recentStickers.collectAsStateWithLifecycle()
    val unlocked by viewModel.unlocked.collectAsStateWithLifecycle()
    val stickerGate = com.huangder.lumibooks.edition.rememberSpaceStickerGate()
    val canImportPhoto = com.huangder.lumibooks.edition.editionHasSpaceStickerImport
    var addOpen by remember { mutableStateOf(false) }
    var addAtWall by remember { mutableStateOf<Offset?>(null) }
    var composer by remember { mutableStateOf<ComposerMode?>(null) }
    var composerEdit by remember { mutableStateOf<ComposerEdit?>(null) }
    var viewingNote by remember { mutableStateOf<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity?>(null) }
    var undo by remember { mutableStateOf<SpaceUndo?>(null) }
    var ghost by remember { mutableStateOf<com.huangder.lumibooks.ui.space.stickers.StickerPayload?>(null) }
    var ghostPreview by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var releasing by remember { mutableStateOf(false) }
    val ghostBend = remember(ghost) { Animatable(0f) }
    val currentBend = androidx.compose.runtime.rememberUpdatedState(ghostBend)
    LaunchedEffect(ghost, motion, releasing) {
        if (ghost != null && motion && !releasing) ghostBend.animateTo(1f, tween(com.huangder.lumibooks.ui.space.stickers.PEEL_UP_MS))
    }
    var ghostPos by remember { mutableStateOf(Offset.Zero) }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(undo?.token) {
        if (undo != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(4500L, containsText = true, containsControls = true) ?: 4500L)
            undo = null
        }
    }

    val customFonts by viewModel.customFonts.collectAsStateWithLifecycle(emptyList())
    com.huangder.lumibooks.ui.space.wall.ProvideSpaceFonts(customFonts) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { rootOffset = it.positionInRoot() }
            .pointerInput(Unit) {
                // Any touch during the entrance skips it.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (entrance.value < 1f) scope.launch { entrance.snapTo(1f) }
                }
            }
    ) {
        val density = LocalDensity.current
        val height = constraints.maxHeight.toFloat()
        val width = constraints.maxWidth.toFloat()
        val sideWidth = spaceSidePanelWidth(maxWidth, maxHeight)
        val sidePanel = sideWidth > 0.dp
        val sidePx = with(density) { sideWidth.toPx() }
        val statusTop = with(density) { WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding().toPx() }
        val navBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        val fullTop = statusTop + with(density) { 64.dp.toPx() }
        val halfTop = height * HALF_FRACTION
        val hiddenTop = height
        val restoredTop = remember(height, sidePanel) {
            when (savedView.getInt("panel", 0)) {
                1 -> hiddenTop
                2 -> if (sidePanel) halfTop else fullTop
                else -> halfTop
            }
        }
        val collapsePx = with(density) { CollapseDistance.toPx() }
        val rubberPx = with(density) { RubberLimit.toPx() }

        var panelTop by remember(height, sidePanel) { mutableFloatStateOf(if (entrance.value < 1f) hiddenTop else restoredTop) }
        var panelJob by remember(height, sidePanel) { mutableStateOf<Job?>(null) }
        androidx.compose.runtime.DisposableEffect(height, sidePanel) { onDispose { panelJob?.cancel() } }
        var settledTarget by remember(height, sidePanel) { mutableFloatStateOf(if (entrance.value < 1f) hiddenTop else restoredTop) }
        fun settle(target: Float, velocity: Float = 0f) {
            panelJob?.cancel()
            settledTarget = target
            panelJob = scope.launch {
                animate(panelTop, target, velocity, if (motion) settleSpec() else tween(150)) { v, _ -> panelTop = v }
            }
        }
        val handbook by remember(hiddenTop, halfTop, sidePanel) {
            derivedStateOf { settledTarget >= hiddenTop - 1f }
        }
        LaunchedEffect(handbook, memory.visible) { onTabBarVisibleChange(!handbook && !memory.visible) }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onTabBarVisibleChange(true) } }
        BackHandler(enabled = handbook) { settle(halfTop) }
        BackHandler(enabled = interaction.editMode) {
            interaction.editMode = false
            interaction.selectedId = null
        }
        // Lifting something while the panel is up hands the screen to the wall, bin included.
        LaunchedEffect(interaction.dragging) {
            if (interaction.dragging && !handbook) settle(hiddenTop)
        }
        LaunchedEffect(handbook) {
            if (!handbook) {
                interaction.editMode = false
                interaction.selectedId = null
            }
        }
        val removedText = stringResource(R.string.space_removed)
        val wordDeletedText = stringResource(R.string.space_memory_word_deleted)
        val scatteredText = stringResource(R.string.space_scattered)
        val importFailedText = stringResource(R.string.space_import_failed)
        /** Lands a new item once its row is on the wall; [fromLift] = it was dropped off the finger. */
        fun popWhenShown(id: String, fromLift: Boolean = false, onShown: () -> Unit = {}) {
            scope.launch {
                interaction.land(id, fromLift, motion, if (fromLift) ghostBend.value else 1f) {
                    if (!fromLift && !id.startsWith("sticker-")) {
                        kotlinx.coroutines.withTimeoutOrNull(1500) {
                            viewModel.wallItems.first { rows -> rows.any { it.id == id } }
                        }
                        androidx.compose.runtime.withFrameNanos { }
                    }
                    onShown()
                }
            }
        }
        /** Where a new item goes: the long-pressed spot, else the middle of what is on screen. */
        fun dropPoint(): Offset {
            addAtWall?.let { return it }
            val c = interaction.toWall(Offset(width / 2f, height * 0.45f))
            val r = kotlin.random.Random(System.nanoTime())
            return Offset(c.x + (r.nextFloat() - 0.5f) * 60f, c.y + (r.nextFloat() - 0.5f) * 60f)
        }
        fun removeWithUndo(id: String) {
            val row = viewModel.deleteItem(id) ?: return
            if (interaction.selectedId == id) interaction.selectedId = null
            undo = SpaceUndo(removedText, System.nanoTime()) { viewModel.undo() }
        }
        fun addPhoto(photo: android.graphics.Bitmap, ratio: String, cutout: Boolean, style: String) {
            val at = dropPoint()
            scope.launch {
                val sticker = viewModel.importSticker(photo, ratio, cutout)
                if (sticker == null) {
                    android.widget.Toast.makeText(context, importFailedText, android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    popWhenShown(viewModel.addSticker(com.huangder.lumibooks.ui.space.stickers.StickerPayload.Imported(sticker), at.x, at.y, style))
                }
                addAtWall = null
            }
        }
        fun editItem(item: com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity) {
            composerEdit = ComposerEdit(item.id, item.type, item.text.orEmpty(), item.styleJson)
            composer = if (item.type == com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_NOTE) ComposerMode.Note else ComposerMode.Text
        }

        var previousCenter by remember { mutableStateOf(Offset.Unspecified) }
        androidx.compose.runtime.DisposableEffect(width, height, density.density) {
            val center = Offset(width / 2f, height / 2f)
            val unit = density.density
            if (previousCenter == Offset.Unspecified || camera.offset == Offset.Unspecified) {
                camera.scale = savedView.getFloat("zoom", 1f).coerceIn(WALL_MIN_SCALE, WALL_MAX_SCALE)
                camera.offset = center + Offset(savedView.getFloat("x", 0f), savedView.getFloat("y", 0f)) * unit
            } else camera.offset += center - previousCenter
            previousCenter = center
            onDispose { saveSpaceView(savedView, camera, center, unit, settledTarget, hiddenTop, fullTop) }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            if (entrance.value >= 1f) saveSpaceView(savedView, camera, Offset(width / 2f, height / 2f),
                density.density, settledTarget, hiddenTop, fullTop)
        }
        LaunchedEffect(width, height, density.density, sidePanel) {
            val center = Offset(width / 2f, height / 2f)
            androidx.compose.runtime.snapshotFlow { Triple(camera.offset, camera.scale, settledTarget) }
                .debounce(220L)
                .collect {
                    if (entrance.value >= 1f) saveSpaceView(savedView, camera, center, density.density, settledTarget, hiddenTop, fullTop)
                }
        }
        LaunchedEffect(height, sidePanel) {
            SpaceEntrance.played = true
            if (entrance.value < 1f) {
                launch { entrance.animateTo(1f, tween(1200, easing = LinearEasing)) }
                delay(480)
                settle(halfTop)
            }
        }

        // ── The wall ──
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val q = ((halfTop - panelTop) / (halfTop - fullTop)).coerceIn(0f, 1f)
                    // The full panel or an open memory card blurs the wall behind it.
                    memoryBackdropBlur(memory, canBlur, extra = q)
                }
                .then(if (isLiquidGlass) Modifier.layerBackdrop(wallBackdrop) else Modifier)
                // Sideways swipes on the wall pan the wall, never turn the main tabs. The wall has
                // already seen each move (children go first); swallowing it here keeps the tab
                // pager, which only starts on unconsumed moves, out of it.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { if (it.positionChange() != Offset.Zero) it.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                }
        ) {
            WallCanvas(
                items = items,
                booksById = booksById,
                colors = colors,
                camera = camera,
                interaction = interaction,
                entrance = { entrance.value },
                trashBottomPadding = navBottom,
                viewShiftX = { -sidePx / 2f * ((hiddenTop - panelTop) / (hiddenTop - halfTop)).coerceIn(0f, 1f) },
                // Collapsing the panel hands the wall the whole screen: it eases toward the
                // middle and comes a touch closer. Opening the panel fully pushes it back.
                viewShiftY = {
                    val p = ((panelTop - halfTop) / (hiddenTop - halfTop)).coerceIn(0f, 1f)
                    if (sidePanel) 0f else -(1f - p) * (hiddenTop - halfTop) / 2f
                },
                viewZoom = {
                    val p = ((panelTop - halfTop) / (hiddenTop - halfTop)).coerceIn(0f, 1f)
                    val q = ((halfTop - panelTop) / (halfTop - fullTop)).coerceIn(0f, 1f)
                    1f + 0.06f * p - 0.03f * q
                },
                actions = WallActions(
                    onBlankTap = {
                        when {
                            handbook -> Unit
                            panelTop < halfTop - 1f -> settle(halfTop)
                            else -> settle(hiddenTop)
                        }
                    },
                    onItemTap = { item ->
                        when (item.type) {
                            // A cover turns over into its memory card.
                            com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK ->
                                if (item.refId?.let(booksById::get) != null) memory.open(item)
                            com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_NOTE -> viewingNote = item
                        }
                    },
                    onBlankLongPress = { wall ->
                        if (!handbook) settle(hiddenTop)
                        addAtWall = wall
                        addOpen = true
                    },
                    onCommit = { id, t -> viewModel.commitTransform(id, t) },
                    onTrash = { item -> removeWithUndo(item.id) }
                )
            )
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val q = ((halfTop - panelTop) / (halfTop - fullTop)).coerceIn(0f, 1f)
                    if (q > 0f) drawRect(Color.Black.copy(alpha = 0.25f * q))
                }
            )
        }

        // ── Top bar ──
        SpaceTopBar(
            colors = colors,
            camera = camera,
            handbook = handbook,
            weekRead = weekRead,
            todayIndex = todayIndex,
            onBack = { settle(halfTop) },
            onOpenGoal = onOpenGoal,
            onFitAll = { fitAll(scope, camera, items, width, height, density.density) },
            onReset = { zoomTo(scope, camera, 1f, Offset(width / 2f, height / 2f)) },
            onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
            glass = if (isLiquidGlass) wallBackdrop else null,
            editMode = interaction.editMode,
            onExport = if (com.huangder.lumibooks.edition.editionHasSpaceExport && items.any {
                !it.deleted && (it.type != com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK || it.refId in booksById)
            }) ({ exportOpen = true; undo = null; addOpen = false; addAtWall = null }) else null,
            onEditToggle = {
                interaction.editMode = !interaction.editMode
                interaction.selectedId = null
            },
            screenCenter = Offset(width / 2f, height / 2f),
            modifier = Modifier
                .padding(end = if (handbook) 0.dp else sideWidth)
                .padding(top = with(density) { statusTop.toDp() })
                .spaceWaveItem(weight = .74f)
                .graphicsLayer {
                    alpha = (entrance.value * 3f).coerceAtMost(1f)
                    memoryBackdropBlur(memory, canBlur)
                }
        )

        // ── The panel ──
        val panelScroll = rememberScrollState()
        val connection = remember(halfTop, fullTop, hiddenTop, sidePanel) {
            object : NestedScrollConnection {
                var rubber = 0f
                fun rubberShow(d: Float) = rubberPx * d / (rubberPx + d)

                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    val dy = available.y
                    panelJob?.cancel()
                    if (dy < 0f) {
                        if (rubber > 0f) {
                            rubber = (rubber + dy).coerceAtLeast(0f)
                            panelTop = halfTop + rubberShow(rubber)
                            return available
                        }
                        if (panelTop > fullTop + 0.5f) {
                            val next = (panelTop + dy).coerceAtLeast(fullTop)
                            val used = next - panelTop
                            panelTop = next
                            return Offset(0f, used)
                        }
                    } else if (dy > 0f && panelScroll.value == 0) {
                        if (panelTop < halfTop - 0.5f) {
                            panelTop = (panelTop + dy).coerceAtMost(halfTop)
                            return available
                        }
                        // Below half the panel resists: the further it is pulled the heavier it gets.
                        rubber += dy
                        panelTop = halfTop + rubberShow(rubber)
                        return available
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    val v = available.y
                    val top = panelTop
                    rubber = 0f
                    if (abs(top - fullTop) < 1f && v < 0f) return Velocity.Zero
                    val target = when {
                        top > halfTop + 0.5f -> if (top - halfTop > collapsePx || v > FLING_VELOCITY) hiddenTop else halfTop
                        v < -FLING_VELOCITY -> fullTop
                        v > FLING_VELOCITY -> halfTop
                        else -> if (top - fullTop < halfTop - top) fullTop else halfTop
                    }
                    if (abs(top - target) < 1f) {
                        settledTarget = target
                        return Velocity.Zero
                    }
                    settle(target, v)
                    return available
                }
            }
        }
        val panelHeight = with(density) { (height - if (sidePanel) statusTop else fullTop).toDp() }
        val panelContent: @Composable () -> Unit = {
            if (isLiquidGlass) {
                // Glass while it rests over the wall; solid once it takes the whole screen.
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        val q = ((halfTop - panelTop) / (halfTop - fullTop)).coerceIn(0f, 1f)
                        val a = FastOutSlowInEasing.transform(q)
                        if (a > 0f) drawRect(colors.panel.copy(alpha = a))
                    }
                )
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .then(if (sidePanel) Modifier else Modifier.nestedScroll(connection))
                    .verticalScroll(panelScroll)
                    .padding(horizontal = AppSpace.page)
            ) {
                if (sidePanel) Spacer(Modifier.height(AppSpace.lg)) else Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(width = 40.dp, height = 5.dp).clip(CircleShape).background(colors.cardInkSoft.copy(alpha = 0.3f)))
                }
                SpacePanelHeader(
                    colors = colors,
                    nickname = nickname,
                    slogan = slogan?.let { sloganText(it) }.orEmpty(),
                    avatarUri = avatarUri,
                    onAvatarClick = onAvatarClick
                )
                Spacer(Modifier.height(AppSpace.lg))
                val pileBooks = remember(lastReadBook, recentBooks) {
                    (listOfNotNull(lastReadBook) + recentBooks).distinctBy { it.id }.take(6)
                }
                SpaceTodayRow(
                    colors = colors,
                    books = pileBooks,
                    todayMs = todayReadingTimeMs,
                    goalMinutes = dailyGoalMinutes,
                    streakDays = streakDays,
                    onOpenBook = onOpenBook,
                    onImportClick = onImportClick,
                    onGoalClick = onOpenGoal
                )
                Spacer(Modifier.height(AppSpace.md))
                SpaceReunionCard(
                    colors = colors,
                    days = reunionDays,
                    motion = motion,
                    onOpenBook = { id -> booksById[id]?.let { onOpenBook(it, null) } },
                    onSaveReply = viewModel::saveReply,
                    onDeleteReply = viewModel::deleteReflection,
                    modifier = Modifier.spaceWaveItem()
                )
                Spacer(Modifier.height(AppSpace.md))
                SpaceShelfRow(
                    colors = colors,
                    recentBooks = recentBooks,
                    drawer = drawerSummary,
                    onOpenBook = onOpenBook,
                    onOpenDrawer = onOpenDrawer
                )
                SpaceYearReview(items, booksById, colors)
                if (items.size < 5 || sidePanel) {
                    Spacer(Modifier.height(AppSpace.md))
                    SpaceWallHintCard(colors = colors, onClick = { settle(hiddenTop) }, sidePanel = sidePanel)
                }
                // Room for the floating tab bar. The panel only scrolls once it is fully open
                // (the nested-scroll connection moves the panel first), so nothing else is needed.
                Spacer(Modifier.height(navBottom + 120.dp))
            }
        }
        // Back at half or below, the panel shows its top again.
        LaunchedEffect(settledTarget) {
            if (!sidePanel && settledTarget > fullTop + 1f && panelScroll.value > 0) panelScroll.animateScrollTo(0)
        }
        // The top corners straighten out as the panel takes over the whole screen.
        val cornerPx = with(density) { PanelCorner.toPx() }
        val panelShape: () -> androidx.compose.ui.graphics.Shape = {
            val q = ((halfTop - panelTop) / (halfTop - fullTop)).coerceIn(0f, 1f)
            val r = cornerPx * (1f - FastOutSlowInEasing.transform(q))
            androidx.compose.foundation.shape.RoundedCornerShape(topStart = r, topEnd = r, bottomStart = 0f, bottomEnd = 0f)
        }
        val panelModifier = (if (sidePanel) {
            Modifier.align(Alignment.TopEnd).width(sideWidth).offset {
                val progress = ((panelTop - halfTop) / (hiddenTop - halfTop)).coerceIn(0f, 1f)
                IntOffset(((sidePx + 32.dp.toPx()) * progress).roundToInt(), statusTop.roundToInt())
            }
        } else Modifier.offset { IntOffset(0, panelTop.roundToInt()) }.fillMaxWidth())
            .height(panelHeight)
            .spaceWaveItem(weight = .32f, anchorY = .12f)
            .graphicsLayer { memoryBackdropBlur(memory, canBlur) }
        if (isLiquidGlass) {
            LiquidGlassSurface(
                shape = PanelShape,
                fallbackColor = colors.panel,
                backdrop = wallBackdrop,
                role = AppSurfaceRole.Overlay,
                contentAlignment = Alignment.TopStart,
                shapeProvider = panelShape,
                modifier = panelModifier
            ) { panelContent() }
        } else {
            Box(
                panelModifier
                    .graphicsLayer {
                        shape = panelShape()
                        clip = true
                        if (!eInk) {
                            shadowElevation = 18.dp.toPx()
                            spotShadowColor = Color.Black.copy(alpha = 0.18f)
                        }
                    }
                    .background(colors.panel)
            ) { panelContent() }
        }

        // ── Pull tab on the handbook page: drag or tap to bring the panel back ──
        AnimatedVisibility(
            visible = handbook && !interaction.editMode && !interaction.dragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            val dragState = rememberDraggableState { delta ->
                panelJob?.cancel()
                panelTop = (panelTop + delta).coerceIn(fullTop, hiddenTop)
            }
            val backLabel = stringResource(R.string.back)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(navBottom + 36.dp)
                    .semantics { contentDescription = backLabel }
                    .draggable(
                        dragState, Orientation.Vertical,
                        onDragStarted = { settledTarget = hiddenTop },
                        onDragStopped = { v ->
                            val target = if (hiddenTop - panelTop > collapsePx || v < -FLING_VELOCITY) halfTop else hiddenTop
                            settle(target, v)
                        }
                    )
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { settle(halfTop) },
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    Modifier.padding(top = 14.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape)
                        .background(colors.ink.copy(alpha = 0.35f))
                )
            }
        }

        // ── Editing the handbook ──
        val glass = if (isLiquidGlass) wallBackdrop else null
        if (addOpen) {
            BackHandler { addOpen = false; addAtWall = null }
            Box(
                Modifier.fillMaxSize().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                    addOpen = false
                    addAtWall = null
                }
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = AppSpace.md).padding(bottom = navBottom + AppSpace.md),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            AnimatedVisibility(
                visible = handbook && !interaction.dragging,
                enter = fadeIn() + scaleIn(initialScale = 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.6f),
                modifier = Modifier.widthIn(max = 480.dp)
            ) {
                SpaceAddBar(
                    expanded = addOpen,
                    canImportPhoto = canImportPhoto,
                    colors = colors,
                    glass = glass,
                    onToggle = {
                        if (addOpen) addAtWall = null
                        addOpen = !addOpen
                    },
                    onSticker = { addOpen = false; composerEdit = null; composer = ComposerMode.Sticker },
                    onText = { addOpen = false; composerEdit = null; composer = ComposerMode.Text },
                    onNote = { addOpen = false; composerEdit = null; composer = ComposerMode.Note },
                    onPhoto = { addOpen = false; composerEdit = null; composer = ComposerMode.Photo },
                    onBook = { addOpen = false; composerEdit = null; composer = ComposerMode.Book }
                )
            }
            val selectedItem = interaction.selectedId?.let { id -> items.firstOrNull { it.id == id } }
            SpaceEditToolbar(
                visible = handbook && interaction.editMode && !interaction.dragging,
                selected = selectedItem,
                colors = colors,
                onEdit = {
                    selectedItem?.let(::editItem)
                },
                onFront = { selectedItem?.let { viewModel.bringToFront(it.id) } },
                onCopy = { selectedItem?.let { viewModel.duplicate(it.id)?.let(::popWhenShown) } },
                onDelete = { selectedItem?.let { removeWithUndo(it.id) } },
                onScatter = {
                    val before = viewModel.scatter()
                    undo = SpaceUndo(scatteredText, System.nanoTime()) { if (before.isNotEmpty()) viewModel.undo() }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally).widthIn(max = 480.dp),
                glass = glass,
                onBackground = if (colors.eInk) null else ({ backgroundOpen = true }),
                canUndo = canUndo,
                canRedo = canRedo,
                onUndo = { undo = null; viewModel.undo() },
                onRedo = { undo = null; viewModel.redo() },
                onBackward = { selectedItem?.let { viewModel.sendBackward(it.id) } },
                onLock = { selectedItem?.let { viewModel.toggleLock(it.id) } },
                onClip = { selectedItem?.let { viewModel.cycleClip(it.id) } }
            )
        }
        SpaceComposerSheet(
            mode = composer,
            editing = composerEdit,
            stickers = stickers,
            unlocked = unlocked,
            recentIds = recentStickers,
            imported = imported,
            canImportPhoto = canImportPhoto,
            importsLeft = if (unlocked) null else (LumiSpaceViewModel.FREE_IMPORT_LIMIT - imported.size).coerceAtLeast(0),
            colors = colors,
            glass = glass,
            onPickSticker = { payload ->
                composer = null
                val at = dropPoint()
                popWhenShown(viewModel.addSticker(payload, at.x, at.y))
                addAtWall = null
            },
            onLockedPick = { stickerGate { } },
            onDragOutStart = { payload, root, preview ->
                releasing = false
                ghostPreview = preview
                ghost = payload
                ghostPos = root - rootOffset
            },
            onDragOut = { root -> ghostPos = root - rootOffset },
            onDragOutEnd = { root ->
                val payload = ghost
                releasing = true
                composer = null
                if (payload != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    ghostPos = root - rootOffset
                    val wall = interaction.toWall(root - rootOffset)
                    // The ghost stays under the finger until the real sticker is there to take over.
                    popWhenShown(viewModel.addSticker(payload, wall.x, wall.y), fromLift = true) {
                        if (ghostBend === currentBend.value && releasing) {
                            ghost = null
                            ghostPreview = null
                        }
                    }
                } else {
                    ghost = null
                }
                addAtWall = null
            },
            onAddText = { text, style ->
                composer = null
                val at = dropPoint()
                popWhenShown(viewModel.addTextItem(com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_TEXT, text, style, at.x, at.y))
                addAtWall = null
            },
            onAddNote = { text, style ->
                composer = null
                val at = dropPoint()
                popWhenShown(viewModel.addTextItem(com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_NOTE, text, style, at.x, at.y))
                addAtWall = null
            },
            onSaveEdit = { id, text, style ->
                composer = null
                composerEdit = null
                viewModel.updateTextItem(id, text, style)
            },
            onAddPhoto = { photo, ratio, cutout, style ->
                composer = null
                addPhoto(photo, ratio, cutout, style)
            },
            onImportBlocked = { stickerGate { } },
            books = remember(booksById) { booksById.values.toList() },
            booksOnWall = remember(items) {
                items.filter { it.type == com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK }
                    .mapNotNullTo(HashSet()) { it.refId }
            },
            onPickBook = { book ->
                composer = null
                val at = dropPoint()
                popWhenShown(viewModel.addBook(book.id, at.x, at.y))
                addAtWall = null
            },
            onDismiss = {
                composer = null
                composerEdit = null
                addAtWall = null
            }
        )
        com.huangder.lumibooks.ui.space.compose.ComposerBackgroundSheet(
            visible = backgroundOpen && handbook,
            paper = wallPaper,
            tone = wallTone,
            colors = colors,
            glass = glass,
            onPaper = viewModel::setWallPaper,
            onTone = viewModel::setWallTone,
            onDismiss = { backgroundOpen = false }
        )
        com.huangder.lumibooks.edition.EditionSpaceExport(
            visible = exportOpen && handbook, items = items, books = booksById,
            colors = colors, glass = glass, onDismiss = { exportOpen = false }
        )
        if (ghost != null) StickerGhost(ghost, { ghostPos }, interaction.pixelsPerUnit(), colors, ghostPreview) { ghostBend.value }
        SpaceNoteViewer(
            note = viewingNote,
            glass = glass,
            colors = colors,
            onEdit = {
                viewingNote?.let(::editItem)
                viewingNote = null
            },
            onClose = { viewingNote = null }
        )
        // ── 回忆卡: a tapped cover, turned over ──
        val memoryBook = memory.item?.refId?.let(booksById::get)
        // The home page's glass backdrop captures this very screen, card included; glass controls on
        // the card sampling it would make the render tree draw itself (native HWUI stack overflow).
        // Same fix as the home cards' menu button: the material fallback, unless the card captures
        // its own surface (LumiCardWithControlBackdrop provides that backdrop further in).
        androidx.compose.runtime.CompositionLocalProvider(
            com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop provides null
        ) {
        MemoryCardOverlay(
            state = memory,
            interaction = interaction,
            book = memoryBook,
            data = memoryData,
            colors = colors,
            onWrite = { text -> memoryBook?.let { viewModel.saveBookWords(it.id, text) } },
            onDeleteWord = { word ->
                viewModel.deleteMemoryWord(word) { restore ->
                    undo = SpaceUndo(wordDeletedText, System.nanoTime(), restore)
                }
            },
            onContinue = { bounds -> memoryBook?.let { onOpenBook(it, bounds) } },
            onAllNotes = { memoryBook?.let(onOpenNotes) },
            onRemove = {
                memory.remove { item ->
                    removeWithUndo(item.id)
                    kotlinx.coroutines.withTimeoutOrNull(1500) {
                        viewModel.wallItems.first { rows -> rows.none { it.id == item.id } }
                    }
                }
            }
        )
        }
        // Keep the action above the card and available if the reader closes it immediately.
        SpaceUndoBar(
            undo = undo,
            glass = if (memory.visible) null else glass,
            colors = colors,
            onUndo = {
                undo?.undo?.invoke()
                undo = null
            },
            modifier = Modifier.align(Alignment.BottomCenter)
                .imePadding()
                .padding(horizontal = AppSpace.md)
                .padding(bottom = navBottom + when {
                    memory.visible -> AppSpace.sm
                    interaction.editMode -> 148.dp
                    handbook -> 84.dp
                    else -> 48.dp
                })
        )
    }
    }
}

@Composable
private fun sloganText(pick: SloganPick): String {
    val id = when (pick.group) {
        SloganGroup.Daily -> R.array.space_slogans_daily
        SloganGroup.Morning -> R.array.space_slogans_morning
        SloganGroup.Afternoon -> R.array.space_slogans_afternoon
        SloganGroup.Night -> R.array.space_slogans_night
        SloganGroup.Literary -> R.array.space_slogans_literary
        SloganGroup.Companion -> R.array.space_slogans_companion
        SloganGroup.Curious -> R.array.space_slogans_curious
        SloganGroup.Playful -> R.array.space_slogans_playful
        SloganGroup.Life -> R.array.space_slogans_life
        SloganGroup.Brand -> R.array.space_slogans_brand
    }
    val lines = stringArrayResource(id)
    return lines.getOrElse(pick.index) { lines.first() }
}

@Composable
internal fun SpaceTopBar(
    colors: SpaceColors,
    camera: WallCamera,
    handbook: Boolean,
    weekRead: List<Boolean>,
    todayIndex: Int,
    onBack: () -> Unit,
    onOpenGoal: () -> Unit,
    onFitAll: () -> Unit,
    onReset: () -> Unit,
    onHaptic: () -> Unit,
    glass: com.kyant.backdrop.Backdrop?,
    editMode: Boolean,
    onEditToggle: () -> Unit,
    onExport: (() -> Unit)?,
    screenCenter: Offset,
    modifier: Modifier
) {
    var rulerOpen by remember { mutableStateOf(false) }
    val discovery = discovery()
    LaunchedEffect(handbook) {
        if (handbook) discovery.read(NewFeature.SPACE)
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val compact = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.2f
        val iconActions = maxWidth < 320.dp || (maxWidth < 380.dp && LocalDensity.current.fontScale > 1.3f)
        val ringsWidth = maxWidth * .48f
        Row(
            Modifier.fillMaxWidth().padding(horizontal = if (handbook) AppSpace.md else 20.dp, vertical = AppSpace.sm),
            verticalAlignment = Alignment.Top
        ) {
            if (handbook) {
                GlassSurface(colors, glass, CircleShape, Modifier.size(44.dp), onBack) {
                    Icon(AppIcons.ArrowLeft, contentDescription = stringResource(R.string.back), tint = colors.ink, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                GlassSurface(colors, glass, RoundedCornerShape(50), Modifier.height(44.dp), { rulerOpen = !rulerOpen }) {
                    if (compact) Icon(AppIcons.MagnifyingGlass, percentLabel(camera.scale),
                        tint = colors.ink, modifier = Modifier.width(44.dp).height(20.dp))
                    else ZoomText(colors, camera, Modifier.padding(horizontal = 12.dp))
                }
            } else {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        val logoSize = if (compact) 18.sp else 22.sp
                        Text("LUMI", color = colors.wallInk, fontSize = logoSize, fontWeight = FontWeight.Black, letterSpacing = 0.5.sp)
                        Text("SPACE", color = colors.wallInk, fontSize = logoSize, fontWeight = FontWeight.Light, letterSpacing = 0.5.sp)
                        FeatureMark(NewFeature.SPACE, Modifier.padding(start = if (compact) 4.dp else 0.dp), dot = compact)
                    }
                    ZoomLabel(colors, camera, big = false) { rulerOpen = !rulerOpen }
                }
            }
            Spacer(Modifier.weight(1f))
            if (handbook) {
                if (onExport != null) {
                    TopAction(colors, glass, stringResource(R.string.space_share), AppIcons.ShareNetwork,
                        iconActions, false, newFeature = NewFeature.SPACE_EXPORT) {
                        discovery.read(NewFeature.SPACE_EXPORT)
                        rulerOpen = false
                        onExport()
                    }
                    Spacer(Modifier.width(AppSpace.sm))
                }
                TopAction(colors, glass, stringResource(if (editMode) R.string.space_done else R.string.space_edit),
                    if (editMode) AppIcons.Check else AppIcons.PencilSimple, iconActions, editMode, onClick = onEditToggle)
            } else {
                WeekRings(colors, weekRead, todayIndex, onOpenGoal, Modifier.widthIn(max = ringsWidth))
            }
        }
        AnimatedVisibility(
            visible = rulerOpen,
            enter = fadeIn() + scaleIn(initialScale = 0.92f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.1f, 0f)),
            exit = fadeOut() + scaleOut(targetScale = 0.92f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.1f, 0f)),
            modifier = Modifier.padding(top = 64.dp, start = 16.dp, end = 16.dp)
        ) {
            ZoomRuler(colors, glass, camera, onFitAll, onReset, onHaptic, onClose = { rulerOpen = false }, pivot = screenCenter)
        }
    }
}

@Composable
private fun TopAction(
    colors: SpaceColors, glass: com.kyant.backdrop.Backdrop?, label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector, compact: Boolean,
    active: Boolean, newFeature: NewFeature? = null, onClick: () -> Unit
) {
    val tint = if (active) colors.accent else colors.ink
    GlassSurface(colors, glass, RoundedCornerShape(50), Modifier.height(44.dp).widthIn(min = 44.dp), onClick) {
        if (compact) Icon(icon, label, tint = tint, modifier = Modifier.size(20.dp))
        else Text(label, color = tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, modifier = Modifier.padding(horizontal = 18.dp))
        newFeature?.let { FeatureMark(it, Modifier.align(Alignment.TopEnd).padding(4.dp), dot = true) }
    }
}

@Composable
private fun ZoomText(colors: SpaceColors, camera: WallCamera, modifier: Modifier = Modifier) {
    Text(percentLabel(camera.scale), color = colors.ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
private fun ZoomLabel(colors: SpaceColors, camera: WallCamera, big: Boolean, onClick: () -> Unit) {
    Text(
        percentLabel(camera.scale),
        color = colors.wallInkSoft,
        fontSize = if (big) 15.sp else 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = if (big) 10.dp else 2.dp, vertical = if (big) 9.dp else 2.dp)
    )
}

/** A strip of ticks: drag sideways to zoom, with a click at 50%, 100% and 200%. */
@Composable
private fun ZoomRuler(
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    camera: WallCamera,
    onFitAll: () -> Unit,
    onReset: () -> Unit,
    onHaptic: () -> Unit,
    onClose: () -> Unit,
    pivot: Offset
) {
    GlassSurface(colors, glass, RoundedCornerShape(24.dp), Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
        Column(Modifier.padding(AppSpace.md)) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp)) {
                val w = constraints.maxWidth.toFloat()
                val minLn = ln(WALL_MIN_SCALE)
                val maxLn = ln(WALL_MAX_SCALE)
                fun xOf(s: Float) = (ln(s) - minLn) / (maxLn - minLn) * w
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(w) {
                            detectHorizontalDragGestures { change, drag ->
                                change.consume()
                                val before = camera.scale
                                val after = exp(ln(before) + drag / w * (maxLn - minLn)).coerceIn(WALL_MIN_SCALE, WALL_MAX_SCALE)
                                camera.zoomAround(pivot, after)
                                if (listOf(0.5f, 1f, 2f).any { (before - it) * (after - it) <= 0f && before != after }) onHaptic()
                            }
                        }
                ) {
                    val ticks = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f)
                    ticks.forEach { t ->
                        val x = xOf(t)
                        val major = t == 0.5f || t == 1f || t == 2f
                        drawLine(colors.inkSoft.copy(alpha = if (major) 0.9f else 0.45f), Offset(x, if (major) 6f else 14f), Offset(x, size.height * 0.55f), 2f)
                    }
                    var s = WALL_MIN_SCALE
                    while (s < WALL_MAX_SCALE) {
                        val x = xOf(s)
                        drawLine(colors.inkSoft.copy(alpha = 0.22f), Offset(x, 18f), Offset(x, size.height * 0.45f), 1.5f)
                        s *= 1.08f
                    }
                    val cx = xOf(camera.scale)
                    drawLine(colors.accent, Offset(cx, 0f), Offset(cx, size.height * 0.62f), 5f)
                }
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("25", "50", "100", "200", "300").forEach {
                        Text(it, color = colors.inkSoft, fontSize = 10.sp)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RulerChip(colors, stringResource(R.string.space_zoom_fit)) { onFitAll(); onClose() }
                RulerChip(colors, "100%") { onReset(); onClose() }
            }
        }
    }
}

@Composable
private fun RulerChip(colors: SpaceColors, label: String, onClick: () -> Unit) {
    Text(
        label, color = colors.cardInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(colors.card).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

private fun zoomTo(scope: kotlinx.coroutines.CoroutineScope, camera: WallCamera, target: Float, pivot: Offset) {
    scope.launch {
        val from = camera.scale
        animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 300f)) { t, _ ->
            camera.zoomAround(pivot, from + (target - from) * t)
        }
    }
}

/** Frames every pinned item in the middle of the screen. */
private fun fitAll(
    scope: kotlinx.coroutines.CoroutineScope,
    camera: WallCamera,
    items: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>,
    width: Float,
    height: Float,
    density: Float
) {
    val bounds = WallPlacement.bounds(items.map {
        WallBox(it.x, it.y, WallPlacement.COVER_WIDTH * it.scale * 1.15f, WallPlacement.COVER_HEIGHT * it.scale * 1.15f)
    }) ?: return
    val targetScale = min(width * 0.86f / (bounds.w * density), height * 0.72f / (bounds.h * density))
        .coerceIn(WALL_MIN_SCALE, WALL_MAX_SCALE)
    val targetOffset = Offset(width / 2f - bounds.cx * density * targetScale, height / 2f - bounds.cy * density * targetScale)
    scope.launch {
        val fromScale = camera.scale
        val fromOffset = camera.offset
        animate(0f, 1f, animationSpec = spring(dampingRatio = 0.9f, stiffness = 260f)) { t, _ ->
            camera.scale = fromScale + (targetScale - fromScale) * t
            camera.offset = fromOffset + (targetOffset - fromOffset) * t
        }
    }
}

private fun saveSpaceView(
    prefs: android.content.SharedPreferences, camera: WallCamera, center: Offset, unit: Float,
    top: Float, hidden: Float, full: Float
) {
    if (camera.offset == Offset.Unspecified) return
    val delta = (camera.offset - center) / unit
    prefs.edit().putFloat("zoom", camera.scale).putFloat("x", delta.x).putFloat("y", delta.y)
        .putInt("panel", when (top) { hidden -> 1; full -> 2; else -> 0 }).apply()
}
