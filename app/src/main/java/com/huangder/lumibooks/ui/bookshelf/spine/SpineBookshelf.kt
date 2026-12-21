package com.huangder.lumibooks.ui.bookshelf.spine

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery

import android.animation.ValueAnimator
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.layout.onSizeChanged
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.LocalReduceTransparency
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.unit.IntOffset
import com.huangder.lumibooks.ui.bookshelf.BookDragCallbacks
import com.huangder.lumibooks.ui.bookshelf.longPressDragOrMenuAt
import com.huangder.lumibooks.ui.bookshelf.HOLD_TO_MENU_MILLIS
import androidx.compose.runtime.rememberUpdatedState
import com.huangder.lumibooks.ui.bookshelf.longPressMenuSemantics
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.LibraryFolder
import com.huangder.lumibooks.ui.animation.LocalMainTabItemMotion
import com.huangder.lumibooks.ui.animation.VisualMotion
import com.huangder.lumibooks.ui.bookshelf.CoverFlowBookActions
import com.huangder.lumibooks.ui.components.LocalLiquidGlassDialogHost
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled
import com.huangder.lumibooks.ui.theme.LocalPageVisible
import com.huangder.lumibooks.util.FileUtils
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

@Immutable
internal data class SpineShelfParams(
    val books: List<Book>,
    val folders: List<LibraryFolder>,
    val folderBookCounts: Map<String, Int>,
    val isEditing: Boolean,
    val selectedBookIds: Set<String>,
    val deletingBookIds: Set<String>,
    val topPadding: Dp,
    val bottomPadding: Dp,
    val enabled: Boolean,
    /** The folder on show, used to restore its scroll position. */
    val sceneKey: String,
    /** False for retained/prewarmed pages, transitions and non-main collections. */
    val entranceReady: () -> Boolean = { false },
    /** Show each spine's cover strip as is instead of blurred. */
    val sharpCovers: Boolean = false,
    val onFolderRename: (LibraryFolder) -> Unit = {},
    val onFolderSetCover: (LibraryFolder) -> Unit = {},
    val onFolderRemoveCover: (LibraryFolder) -> Unit = {},
    val onFolderMove: (LibraryFolder) -> Unit = {},
    val onFolderDelete: (LibraryFolder) -> Unit = {},
    /** The shelf's own book menu ends in the same operations as Cover Flow's. */
    val actions: CoverFlowBookActions,
    val onFolderClick: (LibraryFolder) -> Unit,
    val onSelectionToggle: (Book) -> Unit,
    val onHaptic: () -> Unit,
    /** True while the book menu is up, so the tab bar and tab swipes stay out of the way. */
    val onMenuVisibleChange: (Boolean) -> Unit,
    /** Null while the saved sort is loading, empty for the standard sort modes. */
    val savedOrder: List<String>? = emptyList(),
    val rowsByItem: Map<String, Int> = emptyMap(),
    /** Commits the visible item order and rows; null turns dragging off. */
    val onArrange: ((SpineArrangement) -> Unit)? = null,
    /** Items of this shelf lying on the flat book before them. */
    val stackedItems: Set<String> = emptySet(),
    /** Placement chosen per book; books without an entry keep their automatic pose. */
    val poses: Map<String, SpinePose> = emptyMap(),
    /** Sets (or with null, clears) a book's placement; null hides the placement choice. */
    val onPoseChange: ((String, SpinePose?) -> Unit)? = null
)

private const val MENU_OPEN_MS = 440
private const val MENU_CLOSE_MS = 360
private const val DRAG_PLACEMENT_MS = 260
/** Size a still long press grows a spine to before its menu opens. */
private const val SPINE_HOLD_SCALE = 1.14f
private const val DRAG_SETTLE_MS = 240

/** Children own the whole horizontal gesture, so the main tabs never page from the shelf's edge. */
private val HorizontalGestureGuard = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(available.x, 0f)
}

@Composable
internal fun SpineBookshelf(params: SpineShelfParams, modifier: Modifier = Modifier) {
    // A folder is its own shelf: drop, scroll position and menu all start fresh inside it.
    key(params.sceneKey) { SpineScene(params, modifier) }
}

/** The book or folder whose menu is up: pulled out of the shelf, turned to its front and parked. */
@Stable
private class SpineMenu {
    var book by mutableStateOf<Book?>(null)
    var folder by mutableStateOf<LibraryFolder?>(null)
    var spine = Rect.Zero
    var spineAngle = 0f
    var flat = false
    var card by mutableStateOf(Rect.Zero)
    val progress = Animatable(0f)
    var closing by mutableStateOf(false)

    val busy: Boolean get() = book != null || folder != null

    /** Shelf id of the lifted item, so its place on the shelf stays empty meanwhile. */
    val liftedId: String? get() = book?.id ?: folder?.let { SPINE_FOLDER_PREFIX + it.id }

    fun clear() {
        book = null
        folder = null
    }
}

/**
 * An item being dragged along the shelf. Its slot stays empty in [draft] while it floats
 * above the shelf under the finger.
 */
@Stable
private class SpineDrag {
    /** Lifted by a long press, not yet dragged or turned into a menu. */
    var liftedId by mutableStateOf<String?>(null)
    /** Whose menu a long hold opened: it stays grown on the shelf until the menu is gone. */
    var menuHeldId by mutableStateOf<String?>(null)
    var itemId by mutableStateOf<String?>(null)
    var draft by mutableStateOf<SpineArrangement?>(null)
    /** Floating item box in scene pixels: where it started, plus the finger travel. */
    var start = Rect.Zero
    var press = Offset.Zero
    var source: SpineArrangement? = null
    var sourcePages = emptyList<SpinePage>()
    var lastTarget: SpineDropTarget? = null
    var horizontalDrag = false
    var travelX by mutableFloatStateOf(0f)
    var travelY by mutableFloatStateOf(0f)
    var flat = false
    /** Drop animation from the release point into the book's new place. */
    var settleFrom = Rect.Zero
    var settleTo by mutableStateOf<Rect?>(null)
    val settle = Animatable(0f)

    val active: Boolean get() = itemId != null && settleTo == null && draft != null
    /** Shelf id that stays empty on the shelf: dragged or still settling. */
    val hiddenId: String? get() = itemId

    fun floatingRect(): Rect {
        val target = settleTo
        return if (target == null) {
            start.translate(travelX, travelY)
        } else {
            val t = settle.value
            Rect(
                lerp(settleFrom.left, target.left, t),
                lerp(settleFrom.top, target.top, t),
                lerp(settleFrom.right, target.right, t),
                lerp(settleFrom.bottom, target.bottom, t)
            )
        }
    }

    fun clear() {
        itemId = null
        draft = null
        settleTo = null
        sourcePages = emptyList()
        source = null
        lastTarget = null
        travelX = 0f
        travelY = 0f
    }
}

private class MenuStages(val stand: Float, val pull: Float, val grow: Float, val panel: Float, val scrim: Float)

private fun menuStages(p: Float): MenuStages {
    val pull = slice(p, 0f, 0.30f)
    return MenuStages(stand = pull, pull = pull, grow = slice(p, 0.15f, 1f),
        panel = slice(p, 0.55f, 1f), scrim = slice(p, 0f, 0.6f))
}

private fun slice(p: Float, from: Float, to: Float): Float =
    FastOutSlowInEasing.transform(((p - from) / (to - from)).coerceIn(0f, 1f))

@Composable
private fun SpineScene(params: SpineShelfParams, modifier: Modifier) {
    val density = LocalDensity.current
    val view = LocalView.current
    val eInk = LocalEInkMode.current
    val motion = LocalMotionEnabled.current && !eInk
    val scope = rememberCoroutineScope()
    val scene = params.sceneKey
    val drag = remember { SpineDrag() }
    val drop = remember { SpineDropMotion(scene) }
    val bookById = remember(params.books) { params.books.associateBy { it.id } }
    val folderById = remember(params.folders) { params.folders.associateBy { SPINE_FOLDER_PREFIX + it.id } }
    val order = remember(params.books, params.folders, params.savedOrder) {
        params.savedOrder?.let { saved ->
            val folders = params.folders.sortedWith(compareBy<LibraryFolder> { it.createdAt }.thenBy { it.id })
            spineShelfOrder(params.books.map { it.id }, folders.map { SPINE_FOLDER_PREFIX + it.id }, saved)
        }.orEmpty()
    }
    val arrangement = remember(order, params.rowsByItem, params.stackedItems, params.poses) {
        SpineArrangement(order, params.rowsByItem, params.stackedItems, params.poses)
    }
    val displayed = drag.draft ?: arrangement
    val origin = remember { arrayOf(Offset.Zero) }
    val bayOrigins = remember { HashMap<Int, Offset>() }
    val menu = remember { SpineMenu() }
    val panelHeight = remember { mutableIntStateOf(0) }
    val glass = LocalAppTheme.current == "liquid_glass" && !eInk
    val blurAllowed = !eInk && !LocalReduceTransparency.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val menuBackdrop = rememberLayerBackdrop()
    val blurSteps = remember { BlurSteps() }
    val dark = AppColors.PageBg.luminance() < 0.4f
    val accent = AppColors.Accent

    fun closeMenu(then: (() -> Unit)? = null) {
        if (!menu.busy || menu.closing) return
        menu.closing = true
        scope.launch {
            try {
                then?.invoke()
                if (motion) menu.progress.animateTo(0f, tween(MENU_CLOSE_MS, easing = LinearEasing))
            } finally {
                menu.clear()
                menu.closing = false
                params.onMenuVisibleChange(false)
            }
        }
    }
    BackHandler(enabled = menu.busy) { closeMenu() }
    LaunchedEffect(menu.busy) { if (!menu.busy) drag.menuHeldId = null }

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin[0] = it.positionInRoot() }
    ) {
        val bounds = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val edge = 14.dp
        // Bays meet edge to edge; full rows are spread to the edge, so keep only a hairline inset.
        val inner = 4.dp
        val bayWidth = maxWidth - edge * 2
        val shelfWidth = (bayWidth - inner * 2).coerceAtLeast(1.dp)
        val top = params.topPadding
        val available = (maxHeight - top - params.bottomPadding).coerceAtLeast(240.dp)
        val rows = SpineLayout.rowCount(available.value)
        val rowHeight = available / rows
        val board = 10.dp
        val clearance = 16.dp
        val maxBookHeight = rowHeight - board - clearance
        val pages = remember(displayed, shelfWidth, maxBookHeight, rows) {
            displayed.layout(shelfWidth.value, maxBookHeight.value, rows)
        }
        val placedById = remember(pages) {
            pages.flatMap { page -> page.rows.flatMap { it.items } }.associateBy { it.id }
        }
        val bayOfId = remember(pages) {
            buildMap { pages.forEachIndexed { bay, page -> page.rows.forEach { row -> row.items.forEach { put(it.id, bay) } } } }
        }
        val rowOfId = remember(pages) {
            buildMap { pages.forEach { page -> page.rows.forEachIndexed { r, row -> row.items.forEach { put(it.id, r) } } } }
        }
        val saved = remember { SpineShelfSession.scrollOf(scene) }
        val listState = rememberLazyListState(saved.first.coerceIn(0, pages.lastIndex), saved.second)
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .collect { (index, offset) -> SpineShelfSession.saveScroll(scene, index, offset) }
        }

        SpineDropEffect(
            drop, params, pages, listState, inner, clearance,
            enabled = motion && !menu.busy && drag.itemId == null && drag.liftedId == null
        )

        fun rowTopPx(row: Int): Float = with(density) { (top + rowHeight * row).toPx() }

        fun spineRect(id: String): Rect? {
            val placed = placedById[id] ?: return null
            val bay = bayOfId[id] ?: return null
            val row = rowOfId[id] ?: return null
            val bayOrigin = bayOrigins[bay] ?: return null
            val px = density.density
            val left = bayOrigin.x + (inner.value + placed.x) * px
            val bottom = rowTopPx(row) + with(density) { (rowHeight - board).toPx() } - placed.lift * px
            return Rect(left, bottom - placed.height * px, left + placed.width * px, bottom)
        }
        // A drag outlives the composition it started in (the shelf is laid out again from the
        // draft on every move), so its coroutines and callbacks look geometry up through these.
        val latestSpineRect by rememberUpdatedState<(String) -> Rect?> { id -> spineRect(id) }
        val latestPlacement by rememberUpdatedState<(String) -> PlacedSpine?> { id -> placedById[id] }

        // The menu stands on the bottom safe edge (the tab bar hides while it is up); the
        // cover is sized and centred in whatever space is left above it.
        val navInsetPx = WindowInsets.navigationBars.getBottom(density).toFloat()
        fun bottomSafePx(): Float {
            val below = (view.height - (origin[0].y + bounds.height)).coerceAtLeast(0f)
            return (navInsetPx - below).coerceAtLeast(0f) + with(density) { 16.dp.toPx() }
        }
        fun cardRect(): Rect {
            val panel = panelHeight.intValue.takeIf { it > 0 }?.toFloat() ?: with(density) { 430.dp.toPx() }
            val areaTop = with(density) { (top + 12.dp).toPx() }
            val areaBottom = bounds.height - bottomSafePx() - panel - with(density) { 20.dp.toPx() }
            val area = (areaBottom - areaTop).coerceAtLeast(0f)
            var width = min(bounds.width * 0.42f, with(density) { 200.dp.toPx() })
            var height = width / 0.68f
            if (height > area) {
                height = area
                width = height * 0.68f
            }
            val left = (bounds.width - width) / 2f
            val cardTop = areaTop + (area - height) / 2f
            return Rect(left, cardTop, left + width, cardTop + height)
        }
        // The first measured menu height corrects the estimate before the book starts to move.
        LaunchedEffect(panelHeight.intValue) {
            if (menu.busy && !menu.closing) menu.card = cardRect()
        }

        /** [grownBy]: the spine's hold scale, so the book leaves (and returns to) that size. */
        fun beginLift(id: String, haptic: Boolean = true, grownBy: Float = 1f, assign: () -> Unit): Boolean {
            if (params.isEditing || !params.enabled || menu.busy) return false
            val placed = placedById[id]
            val spine = spineRect(id)?.let { rect ->
                // Grows as the shelf item does: about the bottom-left corner when leaning,
                // otherwise about the bottom centre.
                val w = rect.width * grownBy
                val h = rect.height * grownBy
                val left = if (placed?.pose == SpinePose.Leaning) rect.left else rect.center.x - w / 2f
                Rect(left, rect.bottom - h, left + w, rect.bottom)
            } ?: return false
            drop.interrupt()
            if (haptic) params.onHaptic()
            assign()
            menu.spine = spine
            menu.spineAngle = placed?.angle ?: 0f
            menu.flat = placed?.pose == SpinePose.Flat
            menu.card = cardRect()
            menu.closing = false
            params.onMenuVisibleChange(true)
            scope.launch {
                menu.progress.snapTo(if (motion) 0f else 1f)
                if (motion) menu.progress.animateTo(1f, tween(MENU_OPEN_MS, easing = LinearEasing))
            }
            return true
        }

        val onLongPress: (Book) -> Unit = { book -> beginLift(book.id) { menu.book = book } }

        // ── Drag to reorder ──
        val edgeZonePx = with(density) { 24.dp.toPx() }
        val horizontalSlopPx = with(density) { 12.dp.toPx() }
        val maxEdgeStepPx = with(density) { 14.dp.toPx() }
        val rowHeightPx = with(density) { rowHeight.toPx() }

        val topPx = with(density) { top.toPx() }
        val bayWidthPx = with(density) { bayWidth.toPx() }

        fun followFinger() {
            val id = drag.itemId ?: return
            val finger = drag.press + Offset(drag.travelX, drag.travelY)
            if (!drag.horizontalDrag) {
                drag.horizontalDrag = isSpineDragHorizontal(drag.travelX, drag.travelY, horizontalSlopPx)
            }
            val bay = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                val x = bayOrigins[item.index]?.x ?: return@firstOrNull false
                finger.x >= x && finger.x < x + bayWidthPx
            }?.index ?: return
            val bayX = bayOrigins[bay]?.x ?: return
            val row = ((finger.y - topPx) / rowHeightPx).toInt().coerceIn(0, rows - 1)
            val localX = (finger.x - bayX) / density.density - inner.value
            // A flat book held over the middle of another flat book goes on top of its pile.
            val target = (if (drag.flat) spineStackTarget(drag.sourcePages, bay, row, localX, id) else null)
                ?: spineDropTarget(drag.sourcePages, bay, row, localX, id) ?: return
            if (target == drag.lastTarget) return
            drag.lastTarget = target
            // Preview positions can change, so hit-test against the starting layout.
            val source = drag.source ?: return
            drag.draft = arrangeSpineRows(source, drag.sourcePages, id, target) {
                bookById[it]?.isPinned == true
            } ?: source
        }

        fun edgeStep(): Float {
            if (!drag.active || !drag.horizontalDrag) return 0f
            val x = drag.press.x + drag.travelX
            return when {
                x < edgeZonePx && listState.canScrollBackward ->
                    -maxEdgeStepPx * ((edgeZonePx - x) / edgeZonePx).coerceIn(0f, 1f)
                x > bounds.width - edgeZonePx && listState.canScrollForward ->
                    maxEdgeStepPx * ((x - bounds.width + edgeZonePx) / edgeZonePx).coerceIn(0f, 1f)
                else -> 0f
            }
        }

        val latestFollow by rememberUpdatedState<() -> Unit> { followFinger() }
        val latestEdgeStep by rememberUpdatedState<() -> Float> { edgeStep() }
        LaunchedEffect(drag.active) {
            if (!drag.active) return@LaunchedEffect
            while (true) {
                withFrameNanos { }
                val step = latestEdgeStep()
                if (step != 0f) {
                    listState.scrollBy(step)
                    latestFollow()
                }
            }
        }

        fun finishDrag() {
            val id = drag.itemId ?: return
            val draft = drag.draft
            val from = drag.floatingRect()
            if (draft != null && draft != drag.source) params.onArrange?.invoke(draft)
            drag.draft = null
            if (!motion) {
                drag.clear()
                return
            }
            drag.settleFrom = from
            drag.settleTo = from
            scope.launch {
                try {
                    // One frame so the shelf is laid out in the committed order.
                    withFrameNanos { }
                    val target = latestSpineRect(id)
                    if (target != null && target.right > 0f && target.left < bounds.width) {
                        drag.settleTo = target
                        drag.settle.snapTo(0f)
                        drag.settle.animateTo(1f, tween(DRAG_SETTLE_MS, easing = FastOutSlowInEasing))
                    }
                } finally {
                    if (drag.itemId == id) drag.clear()
                }
            }
        }

        fun startDrag(id: String, press: Offset): Boolean {
            drag.liftedId = null
            if (menu.busy || drag.itemId != null) return false
            val rect = spineRect(id) ?: return false
            if (id !in order) return false
            drag.start = rect
            drag.press = press
            drag.sourcePages = pages
            drag.source = arrangement
            drag.lastTarget = null
            drag.horizontalDrag = false
            drag.flat = placedById[id]?.pose == SpinePose.Flat
            drag.travelX = 0f
            drag.travelY = 0f
            drag.settleTo = null
            drag.draft = arrangement
            drag.itemId = id
            return true
        }

        /** Hit-test only the visible pages, starting with the top of any flat stack. */
        fun itemAt(point: Offset): String? {
            for (page in listState.layoutInfo.visibleItemsInfo) {
                val row = ((point.y - topPx) / rowHeightPx).toInt()
                val items = pages.getOrNull(page.index)?.rows?.getOrNull(row)?.items ?: continue
                for (item in items.asReversed()) {
                    if (spineRect(item.id)?.contains(point) == true) return item.id
                }
            }
            return null
        }

        val latestStartDrag by rememberUpdatedState<(String, Offset) -> Boolean> { id, press -> startDrag(id, press) }
        val latestFinishDrag by rememberUpdatedState<() -> Unit> { finishDrag() }
        val latestOpenMenu by rememberUpdatedState<(String) -> Unit> { id ->
            val book = bookById[id]
            val folder = folderById[id]
            if (book != null || folder != null) {
                drag.menuHeldId = id
                if (!beginLift(id, grownBy = SPINE_HOLD_SCALE) {
                        menu.book = book
                        menu.folder = folder
                    }) drag.menuHeldId = null
            }
        }
        val dragEnabled = params.onArrange != null && !params.isEditing && params.enabled

        fun dragCallbacks(id: String) = BookDragCallbacks(
            onLift = {
                params.onHaptic()
                drag.liftedId = id
            },
            onDragStart = { press -> latestStartDrag(id, press) },
            onDrag = { delta ->
                drag.travelX += delta.x
                drag.travelY += delta.y
                latestFollow()
            },
            onDragEnd = { latestFinishDrag() },
            onDragCancel = {
                drag.liftedId = null
                if (drag.active) drag.clear()
            },
            onMenu = {
                drag.liftedId = null
                latestOpenMenu(id)
            }
        )

        val onFolderLongPress: (LibraryFolder) -> Unit = { folder ->
            beginLift(SPINE_FOLDER_PREFIX + folder.id) { menu.folder = folder }
        }

        val onClick: (Book) -> Unit = click@{ book ->
            if (params.isEditing) {
                params.onSelectionToggle(book)
                return@click
            }
            if (!params.enabled || menu.busy) return@click
            params.actions.open(book, spineRect(book.id)?.translate(origin[0]))
        }

        // The shelf blurs behind the menu. The blurred result is recorded as a sibling backdrop
        // for the glass panel (outside the blur layer, so the glass samples it already soft and
        // then blurs further); sampling the outer bookshelf backdrop from inside would be cyclic.
        Box(
            Modifier
                .fillMaxSize()
                .then(if (glass) Modifier.layerBackdrop(menuBackdrop) else Modifier)
                .graphicsLayer {
                    val dim = if (menu.busy) menuStages(menu.progress.value).scrim else 0f
                    scaleX = 1f - 0.04f * dim
                    scaleY = 1f - 0.04f * dim
                    renderEffect = if (blurAllowed && dim > 0f) blurSteps.at(dim, this.density) else null
                }
                .longPressDragOrMenuAt(enabled = dragEnabled && !menu.busy, key = Unit) { point ->
                    // The gesture resolver runs on first down, before a click or a long press.
                    drop.interrupt()
                    itemAt(point)?.let { dragCallbacks(it) }
                }
        ) {
        LazyRow(
            state = listState,
            userScrollEnabled = params.enabled && !menu.busy,
            contentPadding = PaddingValues(horizontal = edge),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(HorizontalGestureGuard)
        ) {
            items(pages.size, key = { it }) { bayIndex ->
                val page = pages[bayIndex]
                Box(
                    Modifier
                        .width(bayWidth)
                        .fillMaxHeight()
                        .onGloballyPositioned { bayOrigins[bayIndex] = it.positionInRoot() - origin[0] }
                ) {
                    BayFrame(top = top, rowHeight = rowHeight, rows = page.rows.size, board = board,
                        dark = dark, eInk = eInk, leftEnd = bayIndex == 0, rightEnd = bayIndex == pages.lastIndex)
                    page.rows.forEachIndexed { rowIndex, row ->
                        val rowTop = top + rowHeight * rowIndex
                        row.items.forEach { item ->
                            key(item.id) {
                                ShelfItem(
                                    item = item,
                                    book = if (item.isFolder) null else bookById[item.id],
                                    folder = if (item.isFolder) folderById[item.id] else null,
                                    x = inner + item.x.dp,
                                    y = rowTop + rowHeight - board - item.lift.dp - item.height.dp,
                                    params = params,
                                    accent = accent,
                                    drop = drop,
                                    hidden = { menu.liftedId == item.id || drag.hiddenId == item.id },
                                    lifted = { drag.liftedId == item.id || drag.menuHeldId == item.id },
                                    animatePlacement = motion && drag.itemId != null,
                                    dragEnabled = dragEnabled,
                                    onMenu = { latestOpenMenu(item.id) },
                                    onClick = onClick,
                                    onLongPress = onLongPress,
                                    onFolderLongPress = onFolderLongPress
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        drag.itemId?.let { id ->
            val book = bookById[id]
            val folder = folderById[id]
            val start = drag.start
            val widthDp = with(density) { start.width.toDp() }
            val heightDp = with(density) { start.height.toDp() }
            Box(
                Modifier
                    .requiredSize(widthDp, heightDp)
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        val rect = drag.floatingRect()
                        translationX = rect.left
                        translationY = rect.top
                        val lift = if (drag.settleTo == null) 1f else 1f - drag.settle.value
                        val scale = 1f + 0.06f * lift
                        scaleX = scale
                        scaleY = scale
                        shadowElevation = 10.dp.toPx() * lift
                    }
            ) {
                if (book != null) {
                    BookSpineFace(book, horizontal = drag.flat, width = widthDp, height = heightDp,
                        sharp = params.sharpCovers, modifier = Modifier.fillMaxSize())
                } else if (folder != null) {
                    FolderSpineFace(folder, stringResource(R.string.spine_shelf_folder_count,
                        params.folderBookCounts[folder.id] ?: 0), widthDp, heightDp,
                        modifier = Modifier.fillMaxSize(), sharp = params.sharpCovers)
                }
            }
        }

        if (menu.busy) {
            // Scrim over the shelf; a tap anywhere outside the item and its menu puts it back.
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = menuStages(menu.progress.value).scrim }
                    .background(AppColors.ChromeTint.copy(alpha = if (blurAllowed) 0.30f else 0.80f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        closeMenu()
                    }
            )
        }
        val menuModifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = with(density) { bottomSafePx().toDp() })
            .onSizeChanged { panelHeight.intValue = it.height }

        menu.folder?.let { folder ->
            val live = params.folders.firstOrNull { it.id == folder.id } ?: folder
            val count = stringResource(R.string.spine_shelf_folder_count, params.folderBookCounts[folder.id] ?: 0)
            LiftedItem(
                menu = menu,
                bounds = bounds,
                spineFace = { w, h, _, m -> FolderSpineFace(live, count, w, h, m, sharp = params.sharpCovers) },
                coverFace = { m -> FolderCoverFace(live, count, m) },
                // A file box turns the other way round to its front (spine still on the left).
                reverseTurn = true
            )
            SpineFolderMenu(
                folder = live,
                countLabel = count,
                stage = { menuStages(menu.progress.value).panel },
                maxWidth = maxWidth,
                backdrop = menuBackdrop.takeIf { glass },
                modifier = menuModifier,
                onOpen = {
                    menu.clear()
                    params.onMenuVisibleChange(false)
                    params.onFolderClick(live)
                },
                onAction = { action ->
                    menu.clear()
                    params.onMenuVisibleChange(false)
                    action.run()
                },
                params = params
            )
        }

        menu.book?.let { book ->
            LiftedItem(
                menu = menu,
                bounds = bounds,
                spineFace = { w, h, horizontal, m ->
                    BookSpineFace(book, horizontal = horizontal, width = w, height = h, modifier = m, sharp = params.sharpCovers)
                },
                coverFace = { m -> BookCoverFace(book, modifier = m) }
            )
            SpineBookMenu(
                // The live copy, so a favourite toggled here shows at once.
                book = bookById[book.id] ?: book,
                actions = params.actions,
                pose = params.poses[book.id],
                onPoseChange = params.onPoseChange?.let { change ->
                    { pose: SpinePose? ->
                        change(book.id, pose)
                        // The book is put back where its new placement lands, not where it was.
                        scope.launch {
                            withFrameNanos { }
                            withFrameNanos { }
                            latestSpineRect(book.id)?.let { menu.spine = it }
                            latestPlacement(book.id)?.let { placed ->
                                menu.spineAngle = placed.angle
                                menu.flat = placed.pose == SpinePose.Flat
                            }
                        }
                    }
                },
                stage = { menuStages(menu.progress.value).panel },
                maxWidth = maxWidth,
                backdrop = menuBackdrop.takeIf { glass },
                modifier = menuModifier,
                onOpen = {
                    val cover = menu.card.translate(origin[0])
                    menu.clear()
                    params.onMenuVisibleChange(false)
                    params.actions.open(book, cover)
                },
                // Details covers this Activity and returns to the same selected book; other
                // page and sheet actions dismiss the menu before they run.
                onAction = { action ->
                    if (!action.keepMenuOpen) {
                        menu.clear()
                        params.onMenuVisibleChange(false)
                    }
                    action.run()
                }
            )
        }
    }
}

/** Only the existing graphics layers read the row offsets. No per-book coroutine or layer. */
@Stable
private class SpineDropMotion(scene: String) {
    var finished by mutableStateOf(SpineShelfSession.dropPlayed(scene))
        private set
    var offsets by mutableStateOf<Map<String, FloatState>>(emptyMap())

    fun liftPx(id: String): Float = offsets[id]?.floatValue ?: 0f

    fun interrupt() {
        if (offsets.isNotEmpty()) finish()
    }

    fun finish() {
        offsets = emptyMap()
        finished = true
    }
}

@Composable
private fun SpineDropEffect(
    drop: SpineDropMotion,
    params: SpineShelfParams,
    pages: List<SpinePage>,
    list: LazyListState,
    inner: Dp,
    clearance: Dp,
    enabled: Boolean
) {
    if (drop.finished) return
    val view = LocalView.current
    val density = LocalDensity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by lifecycle.currentStateAsState()
    val tabMotion = LocalMainTabItemMotion.current?.motion
    val window = LocalWindowInfo.current
    val dialog = LocalLiquidGlassDialogHost.current
    val ready = enabled && params.enabled && !params.isEditing && params.deletingBookIds.isEmpty() &&
        params.entranceReady() && LocalPageVisible.current && state == Lifecycle.State.RESUMED &&
        window.isWindowFocused && dialog?.spec == null && tabMotion?.running != true &&
        !list.isScrollInProgress
    LaunchedEffect(ready, pages, list, density) {
        if (!ready || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        val viewport = snapshotFlow { list.layoutInfo }.first {
            it.totalItemsCount == pages.size && it.visibleItemsInfo.isNotEmpty()
        }
        val visible = mutableMapOf<String, Int>()
        for (bay in viewport.visibleItemsInfo) {
            val start = (viewport.viewportStartOffset - bay.offset) / density.density - inner.value
            val end = (viewport.viewportEndOffset - bay.offset) / density.density - inner.value
            SpineDrop.collectVisible(pages[bay.index], start, end, visible)
        }
        if (visible.isEmpty()) return@LaunchedEffect
        if (!SpineShelfSession.claimDrop(params.sceneKey)) {
            drop.finish()
            return@LaunchedEffect
        }
        val rows = visible.values.distinct().sorted()
        val lifts = Array(rows.size) { mutableFloatStateOf(0f) }
        val distance = with(density) { clearance.toPx() }
        val duration = SpineDrop.duration(rows.size)
        var ticked = false
        try {
            drop.offsets = visible.mapValues { lifts[rows.indexOf(it.value)] }
            animate(0f, duration.toFloat(), animationSpec = VisualMotion.tween(duration, easing = LinearEasing)) { ms, _ ->
                for (row in lifts.indices) lifts[row].floatValue = distance * SpineDrop.lift(ms, row)
                if (!ticked && SpineDrop.landing(ms) && !drop.finished && params.entranceReady() &&
                    lifecycle.currentState == Lifecycle.State.RESUMED && view.hasWindowFocus() &&
                    view.isShown && !list.isScrollInProgress && dialog?.spec == null
                ) {
                    ticked = true
                    // No override flags: respect Android's system and view haptics settings.
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }
        } finally {
            // Changing tab, dragging, backgrounding, or a new layout always leaves every item at rest.
            drop.finish()
        }
    }
}

@Composable
private fun ShelfItem(
    item: PlacedSpine,
    book: Book?,
    folder: LibraryFolder?,
    x: Dp,
    y: Dp,
    params: SpineShelfParams,
    accent: Color,
    drop: SpineDropMotion,
    hidden: () -> Boolean,
    lifted: () -> Boolean,
    /** While a book is dragged its neighbours glide to their new places instead of jumping. */
    animatePlacement: Boolean,
    /** The shelf handles long presses on books (drag or menu); this item only clicks. */
    dragEnabled: Boolean,
    onMenu: () -> Unit,
    onClick: (Book) -> Unit,
    onLongPress: (Book) -> Unit,
    onFolderLongPress: (LibraryFolder) -> Unit
) {
    if (book == null && folder == null) return
    val placementSpec: AnimationSpec<Dp> = if (animatePlacement) {
        tween(DRAG_PLACEMENT_MS, easing = FastOutSlowInEasing)
    } else snap()
    val animatedX by animateDpAsState(x, placementSpec, label = "spine-x")
    val animatedY by animateDpAsState(y, placementSpec, label = "spine-y")
    val animatedAngle by animateFloatAsState(
        item.angle,
        if (animatePlacement) tween(DRAG_PLACEMENT_MS, easing = FastOutSlowInEasing) else snap(),
        label = "spine-angle"
    )
    val holding = lifted()
    // A still hold grows the spine steadily until the menu takes the book off the shelf.
    val liftScale by animateFloatAsState(
        if (holding) SPINE_HOLD_SCALE else 1f,
        if (holding) tween(HOLD_TO_MENU_MILLIS.toInt(), easing = LinearEasing) else tween(140),
        label = "spine-lift"
    )
    val itemDrag = dragEnabled
    val deleting = book != null && book.id in params.deletingBookIds
    val selected = book != null && params.isEditing && book.id in params.selectedBookIds
    val gone by animateFloatAsState(if (deleting) 0f else 1f, tween(260), label = "spine-delete")
    val raised by animateFloatAsState(if (selected) 1f else 0f, tween(160), label = "spine-select")
    val label = book?.title ?: folder?.name.orEmpty()
    val width = item.width.dp
    val height = item.height.dp
    Box(
        Modifier
            .offset { IntOffset(animatedX.roundToPx(), animatedY.roundToPx()) }
            .size(width, height)
            .graphicsLayer {
                transformOrigin = TransformOrigin(if (item.pose == SpinePose.Leaning) 0f else 0.5f, 1f)
                rotationZ = animatedAngle
                translationY = -6.dp.toPx() * raised - drop.liftPx(item.id)
                scaleX = liftScale
                scaleY = liftScale
                alpha = if (hidden()) 0f else gone
            }
            .semantics { contentDescription = label }
            .longPressMenuSemantics(enabled = itemDrag, onMenu = onMenu)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    drop.interrupt()
                    when {
                        book != null -> onClick(book)
                        folder != null && !params.isEditing && params.enabled -> params.onFolderClick(folder)
                    }
                },
                onLongClick = if (itemDrag) null else {
                    {
                        when {
                            book != null -> onLongPress(book)
                            folder != null -> onFolderLongPress(folder)
                        }
                    }
                }
            )
            .then(if (selected) Modifier.border(2.dp, accent, RoundedCornerShape(3.dp)) else Modifier)
    ) {
        when {
            book != null -> BookSpineFace(book, horizontal = item.pose == SpinePose.Flat, width = width,
                height = height, sharp = params.sharpCovers, modifier = Modifier.fillMaxSize())
            folder != null -> FolderSpineFace(
                folder = folder,
                countLabel = stringResource(R.string.spine_shelf_folder_count, params.folderBookCounts[folder.id] ?: 0),
                width = width,
                height = height,
                sharp = params.sharpCovers,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * The lifted book as a box: a spine plane and a cover plane hinged on their shared edge. Turning
 * the box from spine-forward (−90°) to cover-forward (0°) while it rises to its place reads as
 * taking the book off the shelf and turning it over in the hand.
 */
@Composable
private fun LiftedItem(
    menu: SpineMenu,
    bounds: Size,
    spineFace: @Composable (width: Dp, height: Dp, horizontal: Boolean, modifier: Modifier) -> Unit,
    coverFace: @Composable (modifier: Modifier) -> Unit,
    /** Same box and hinge, turned the opposite way round its vertical axis. */
    reverseTurn: Boolean = false
) {
    val density = LocalDensity.current
    val spine = menu.spine
    val card = menu.card
    if (spine.width <= 0f || card.width <= 0f || bounds.width <= 0f) return
    val pullPx = with(density) { 18.dp.toPx() }
    val flat = menu.flat
    // A flat book is stood up first; its box starts from the standing rectangle.
    val base = if (flat) Rect(spine.center.x - spine.height / 2f, spine.center.y - spine.width / 2f,
        spine.center.x + spine.height / 2f, spine.center.y + spine.width / 2f) else spine
    val startAngle = if (flat) -90f else menu.spineAngle
    // Leaning books rest on their bottom-left corner (see SpineLayout).
    val pivot = if (flat) spine.center else Offset(spine.left, spine.bottom)
    val baseSize = with(density) { DpSize(base.width.toDp(), base.height.toDp()) }
    val cardSize = with(density) { DpSize(card.width.toDp(), card.height.toDp()) }
    val camera = 12f

    class Pose(val hinge: Float, val top: Float, val height: Float, val theta: Float)
    fun pose(): Pose {
        val stage = menuStages(menu.progress.value)
        val startTop = base.top - pullPx * stage.pull
        return Pose(
            hinge = lerp(base.right, card.left, stage.grow),
            top = lerp(startTop, card.top, stage.grow),
            height = lerp(base.height, card.height, stage.grow),
            theta = -90f + 90f * stage.grow
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val stage = menuStages(menu.progress.value)
                transformOrigin = TransformOrigin(pivot.x / bounds.width, pivot.y / bounds.height)
                rotationZ = startAngle * (1f - stage.stand)
            }
    ) {
        // Spine plane: its right edge is the hinge.
        Box(
            Modifier
                .size(baseSize)
                .graphicsLayer {
                    val p = pose()
                    hinged(base.height, p.height, pivotRight = true)
                    translationX = p.hinge - base.width
                    translationY = p.top + p.height / 2f - base.height / 2f
                    rotationY = if (reverseTurn) -(p.theta + 90f) else p.theta + 90f
                    cameraDistance = camera * this.density
                    alpha = if (kotlin.math.abs(rotationY) < 89.5f) 1f else 0f
                }
        ) {
            spineFace(baseSize.width, baseSize.height, false,
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = if (flat) menuStages(menu.progress.value).stand else 1f
                })
            if (flat) {
                // Lying on the shelf the title runs across; it hands over as the book stands up.
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .requiredSize(width = baseSize.height, height = baseSize.width)
                        .rotate(90f)
                        .graphicsLayer { alpha = 1f - menuStages(menu.progress.value).stand }
                ) {
                    spineFace(baseSize.height, baseSize.width, true, Modifier.fillMaxSize())
                }
            }
        }

        // Cover plane: its left edge is the hinge.
        Box(
            Modifier
                .size(cardSize)
                .graphicsLayer {
                    val p = pose()
                    hinged(card.height, p.height, pivotRight = false)
                    translationX = p.hinge
                    translationY = p.top + p.height / 2f - card.height / 2f
                    rotationY = if (reverseTurn) -p.theta else p.theta
                    cameraDistance = camera * this.density
                    alpha = if (kotlin.math.abs(rotationY) < 89.5f) 1f else 0f
                    shadowElevation = 14.dp.toPx() * ((p.theta + 90f) / 90f)
                    shape = RoundedCornerShape(3.dp)
                }
        ) {
            coverFace(Modifier.fillMaxSize())
        }
    }
}

private class MenuAction(val icon: ImageVector, val label: String, val destructive: Boolean = false,
    val keepMenuOpen: Boolean = false,
    val newFeature: NewFeature? = null,
    val run: () -> Unit)

/**
 * Under the parked cover: title, author, a primary read button with the progress in it, and a
 * calm grid of round actions. Favourite stays on screen (it only flips the heart).
 */
@Composable
private fun SpineBookMenu(
    book: Book,
    actions: CoverFlowBookActions,
    pose: SpinePose?,
    onPoseChange: ((SpinePose?) -> Unit)?,
    stage: () -> Float,
    maxWidth: Dp,
    backdrop: Backdrop?,
    modifier: Modifier,
    onOpen: () -> Unit,
    onAction: (MenuAction) -> Unit
) {
    val density = LocalDensity.current
    val items = buildList {
        add(MenuAction(AppIcons.Info, stringResource(R.string.coverflow_info), keepMenuOpen = true,
            run = { actions.details(book) }))
        add(MenuAction(AppIcons.Heart.resolve(book.isFavorite), stringResource(R.string.favorite),
            keepMenuOpen = true, run = { actions.favorite(book) }))
        add(MenuAction(AppIcons.Bookmark.regular, stringResource(R.string.spine_menu_notes), run = { actions.notes(book) }))
        actions.export?.let { export ->
            add(MenuAction(AppIcons.DownloadSimple, stringResource(R.string.book_export_action),
                newFeature = NewFeature.BOOK_EXPORT, run = { export(book) }))
        }
        add(MenuAction(AppIcons.Tag, stringResource(R.string.spine_menu_tags), run = { actions.tags(book) }))
        add(MenuAction(AppIcons.PencilSimple, stringResource(R.string.spine_menu_edit), run = { actions.editInfo(book) }))
        add(MenuAction(AppIcons.Image, stringResource(R.string.spine_menu_cover), run = { actions.customCover(book) }))
        if (FileUtils.isCustomCover(book.coverPath)) {
            add(MenuAction(AppIcons.ArrowCounterClockwise, stringResource(R.string.spine_menu_restore_cover),
                run = { actions.removeCustomCover(book) }))
        }
        add(MenuAction(AppIcons.FolderSimple, stringResource(R.string.spine_menu_move), run = { actions.move(book) }))
        actions.hide?.let { hide ->
            add(MenuAction(AppIcons.EyeSlash, stringResource(R.string.spine_menu_hide), run = { hide(book) }))
        }
        actions.archive?.let { archive ->
            add(MenuAction(AppIcons.Archive, stringResource(R.string.spine_menu_archive), run = { archive(book) }))
        }
        add(MenuAction(AppIcons.Trash, stringResource(R.string.delete), destructive = true, run = { actions.delete(book) }))
    }
    val progress = book.readingProgress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    val percent = (progress * 100).roundToInt()
    val readLabel = when {
        percent >= 1 -> "${stringResource(R.string.book_detail_continue)} · $percent%"
        progress > 0f -> stringResource(R.string.book_detail_continue)
        else -> stringResource(R.string.book_detail_start)
    }
    val panelWidth = minOf(maxWidth - 40.dp, 380.dp)
    val titleLineHeight = 25.sp
    val titleMaxHeight = with(density) { titleLineHeight.toDp() * 2 }
    val accent = AppColors.Accent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = stage()
                alpha = p
                translationY = (1f - p) * 20.dp.toPx()
            }
    ) {
        Text(
            text = book.title,
            color = AppColors.TextPrimary,
            fontFamily = spineFontFor(book.title),
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = titleLineHeight,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .width(panelWidth)
                .heightIn(max = titleMaxHeight)
                .verticalScroll(rememberScrollState())
        )
        if (book.author.isNotBlank()) {
            Text(
                text = book.author,
                color = AppColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp).width(panelWidth)
            )
        }
        // Primary action: a pill that fills with the reading progress.
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 18.dp)
                .width(panelWidth.coerceAtMost(260.dp))
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(accent.copy(alpha = 0.16f))
                .clickable(onClick = onOpen)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(if (progress > 0f) progress.coerceAtLeast(0.08f) else 1f)
                    .background(if (progress > 0f) accent.copy(alpha = 0.22f) else accent)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ink = if (progress > 0f) accent else Color.White
                Icon(AppIcons.BookOpen, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                Text(readLabel, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (onPoseChange != null) SpinePosePicker(pose, panelWidth, onPoseChange)
        MenuGrid(items, backdrop, panelWidth, onAction)
    }
}

/** Placement choice for one book: automatic, lying flat, leaning or standing upright. */
@Composable
private fun SpinePosePicker(current: SpinePose?, width: Dp, onChange: (SpinePose?) -> Unit) {
    val accent = AppColors.Accent
    val discovery = discovery()
    val options = listOf(
        null to stringResource(R.string.spine_pose_auto),
        SpinePose.Flat to stringResource(R.string.spine_pose_flat),
        SpinePose.Leaning to stringResource(R.string.spine_pose_leaning),
        SpinePose.Upright to stringResource(R.string.spine_pose_upright)
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 16.dp).width(width)
    ) {
        Row(Modifier.padding(start = 6.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.spine_menu_pose), color = AppColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
            FeatureMark(NewFeature.SPINE_POSE, Modifier.padding(start = 4.dp), dot = true)
        }
        Row(
            Modifier
                .weight(1f)
                .height(34.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(AppColors.TextPrimary.copy(alpha = 0.06f))
                .padding(3.dp)
        ) {
            options.forEach { (option, label) ->
                val selected = option == current
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accent else Color.Transparent)
                        .semantics { this.selected = selected }
                        .clickable {
                            discovery.read(NewFeature.SPINE_POSE)
                            if (!selected) onChange(option)
                        }
                ) {
                    Text(
                        label,
                        color = if (selected) Color.White else AppColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Round actions on a glass panel, four to a row. */
@Composable
private fun MenuGrid(items: List<MenuAction>, backdrop: Backdrop?, panelWidth: Dp, onAction: (MenuAction) -> Unit) {
        LiquidGlassSurface(
            shape = AppRoundedCornerShape(28.dp),
            fallbackColor = AppColors.CardBg,
            backdrop = backdrop,
            forceFallback = backdrop == null,
            contentScrimColor = AppColors.CardBg.copy(alpha = 0.52f),
            controlEdge = true,
            interactive = false,
            blurBoost = 10.dp,
            modifier = Modifier.padding(top = 22.dp).width(panelWidth)
        ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .padding(horizontal = 8.dp, vertical = 14.dp)
        ) {
            items.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { action ->
                        val tint = if (action.destructive) AppColors.Destructive else AppColors.TextPrimary
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onAction(action) }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(tint.copy(alpha = if (action.destructive) 0.10f else 0.06f))
                            ) {
                                Icon(action.icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp))
                                action.newFeature?.let {
                                    FeatureMark(it, Modifier.align(Alignment.TopEnd).padding(7.dp), dot = true)
                                }
                            }
                            Text(
                                text = action.label,
                                color = if (action.destructive) tint else AppColors.TextSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        }
}

/** The folder's menu: name, size, an open button and its own actions on the same glass grid. */
@Composable
private fun SpineFolderMenu(
    folder: LibraryFolder,
    countLabel: String,
    stage: () -> Float,
    maxWidth: Dp,
    backdrop: Backdrop?,
    modifier: Modifier,
    onOpen: () -> Unit,
    onAction: (MenuAction) -> Unit,
    params: SpineShelfParams
) {
    val items = buildList {
        add(MenuAction(AppIcons.PencilSimple, stringResource(R.string.rename), run = { params.onFolderRename(folder) }))
        add(MenuAction(AppIcons.Image, stringResource(R.string.spine_menu_cover), run = { params.onFolderSetCover(folder) }))
        if (!folder.coverPath.isNullOrBlank()) {
            add(MenuAction(AppIcons.ArrowCounterClockwise, stringResource(R.string.spine_menu_restore_cover),
                run = { params.onFolderRemoveCover(folder) }))
        }
        add(MenuAction(AppIcons.FolderSimple, stringResource(R.string.spine_menu_move), run = { params.onFolderMove(folder) }))
        add(MenuAction(AppIcons.Trash, stringResource(R.string.delete), destructive = true,
            run = { params.onFolderDelete(folder) }))
    }
    val panelWidth = minOf(maxWidth - 40.dp, 380.dp)
    val accent = AppColors.Accent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val p = stage()
                alpha = p
                translationY = (1f - p) * 20.dp.toPx()
            }
    ) {
        Text(
            text = folder.name,
            color = AppColors.TextPrimary,
            fontFamily = spineFontFor(folder.name),
            fontWeight = FontWeight.SemiBold,
            fontSize = 19.sp,
            lineHeight = 25.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(panelWidth)
        )
        Text(
            text = countLabel,
            color = AppColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp).width(panelWidth)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 18.dp)
                .width(panelWidth.coerceAtMost(260.dp))
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(accent)
                .clickable(onClick = onOpen)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.FolderSimple, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.coverflow_open), color = Color.White, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
            }
        }
        MenuGrid(items, backdrop, panelWidth, onAction)
    }
}

/** Quantised blur effects, reused in both directions instead of allocating one per frame. */
private class BlurSteps {
    private val effects = arrayOfNulls<androidx.compose.ui.graphics.RenderEffect>(25)

    fun at(fraction: Float, density: Float): androidx.compose.ui.graphics.RenderEffect? {
        val step = (fraction * 24f).roundToInt().coerceIn(0, 24)
        if (step == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        return effects[step] ?: android.graphics.RenderEffect.createBlurEffect(
            step * 0.75f * density, step * 0.75f * density, android.graphics.Shader.TileMode.CLAMP
        ).asComposeRenderEffect().also { effects[step] = it }
    }
}

/** Uniform scale about the plane's hinge edge (left, or right for the spine). */
private fun GraphicsLayerScope.hinged(baseHeight: Float, height: Float, pivotRight: Boolean) {
    transformOrigin = TransformOrigin(if (pivotRight) 1f else 0f, 0.5f)
    val scale = if (baseHeight > 0f) height / baseHeight else 1f
    scaleX = scale
    scaleY = scale
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float = start + (stop - start) * fraction

/**
 * One bay of the bookcase. Boards run edge to edge into the next bay, so the shelf reads as one
 * long case of bare planks; only the two outer ends of the case are rounded off.
 */
@Composable
private fun BayFrame(top: Dp, rowHeight: Dp, rows: Int, board: Dp, dark: Boolean, eInk: Boolean,
    leftEnd: Boolean, rightEnd: Boolean) {
    val woodTop = if (eInk) Color.Black else if (dark) Color(0xFF6B4A33) else Color(0xFFC89B6D)
    val woodBottom = if (eInk) Color.Black else if (dark) Color(0xFF452E1F) else Color(0xFF94653F)
    val boardBrush = remember(woodTop, woodBottom) { Brush.verticalGradient(listOf(woodTop, woodBottom)) }
    val shadowBrush = remember { Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent)) }
    val endRadius = board / 2
    val boardShape = remember(leftEnd, rightEnd, endRadius) {
        RoundedCornerShape(
            topStart = if (leftEnd) endRadius else 0.dp,
            bottomStart = if (leftEnd) endRadius else 0.dp,
            topEnd = if (rightEnd) endRadius else 0.dp,
            bottomEnd = if (rightEnd) endRadius else 0.dp
        )
    }
    Box(Modifier.fillMaxSize()) {
        repeat(rows) { row ->
            val y = top + rowHeight * (row + 1) - board
            Box(Modifier.offset(y = y).fillMaxWidth().height(board).clip(boardShape).background(boardBrush)) {
                if (!eInk) {
                    Box(
                        Modifier.fillMaxWidth().height(1.dp)
                            .background(Color.White.copy(alpha = if (dark) 0.10f else 0.28f))
                    )
                }
            }
            if (!eInk) {
                Box(Modifier.offset(y = y + board).fillMaxWidth().height(8.dp).background(shadowBrush))
            }
        }
    }
}
