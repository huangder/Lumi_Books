package com.huangder.lumibooks.domain.model

/** The two reader menus that can be customized: text books, and PDF / comic (raster) books. */
enum class ReaderKind { TEXT, RASTER }

/** Which part of the reader menu a layout belongs to. */
enum class ReaderBar { TOP, BOTTOM }

/**
 * Everything that can be placed in the reader's top bar, bottom bar or a tap zone.
 *
 * [storageKey] is persisted in user settings; never rename an existing key.
 */
enum class ReaderControl(
    val storageKey: String,
    private val text: Boolean = true,
    private val raster: Boolean = false
) {
    PREVIOUS_PAGE("previous_page", raster = true),
    NEXT_PAGE("next_page", raster = true),
    PREVIOUS_CHAPTER("previous_chapter"),
    NEXT_CHAPTER("next_chapter"),
    CATALOG("catalog", raster = true),
    INFO("info"),
    NOTES("notes", raster = true),
    SEARCH("search"),
    THEME("theme"),
    LISTEN("listen", raster = true),
    BOOKMARK("bookmark", raster = true),
    HIGHLIGHT_RULES("highlight_rules"),
    REPLACEMENT_RULES("replacement_rules"),
    LINE_GUIDE("line_guide"),
    AUTO_READING("auto_reading"),
    COMIC_MODE("comic_mode"),
    SWITCH_COMIC_READER("switch_comic_reader"),
    BIONIC_READING("bionic_reading"),
    /** Premium: interlinear glosses under looked-up words (per book). */
    FOREIGN_LANGUAGE_MODE("foreign_language_mode"),
    /** Premium: opens the vocabulary book filtered to this book. */
    VOCABULARY("vocabulary"),
    TXT_EDIT("txt_edit"),
    TXT_ENCODING("txt_encoding"),
    TXT_TOC_RULE("txt_toc_rule"),
    BRIGHTNESS_UP("brightness_up", raster = true),
    BRIGHTNESS_DOWN("brightness_down", raster = true),
    FONT_SIZE_UP("font_size_up"),
    FONT_SIZE_DOWN("font_size_down"),
    TOGGLE_NIGHT("toggle_night"),

    /** Sliders, dragged directly like the iOS Control Center brightness module. Bottom bar only. */
    BRIGHTNESS_SLIDER("brightness_slider", raster = true),
    FONT_SIZE_SLIDER("font_size_slider"),
    LINE_HEIGHT_SLIDER("line_height_slider"),
    AUTO_READING_SPEED_SLIDER("auto_reading_speed_slider"),

    PAGE_MODE("page_mode", text = false, raster = true),
    ZOOM_LOCK("zoom_lock", text = false, raster = true),
    RENDER_MODE("render_mode", text = false, raster = true),
    READING_DIRECTION("reading_direction", text = false, raster = true),
    TWO_PAGE_SPREAD("two_page_spread", text = false, raster = true),
    ANNOTATE("annotate", text = false, raster = true),
    BOOKMARK_LIST("bookmark_list", text = false, raster = true),
    IMAGE_ADJUST("image_adjust", text = false, raster = true),
    CONVERT("convert", text = false, raster = true),

    /** Top bar only: leaves the reader. */
    BACK("back", raster = true),

    /** Top bar only: the book title. */
    TITLE("title", raster = true),

    /** Top bar only: holds every available control that is not placed in the top bar. */
    MORE("more", raster = true),

    /** Tap zones only: opens the reader menu. */
    MENU("menu", raster = true),

    /** Tap zones only: starts, pauses or resumes listening. */
    TTS_PLAY_PAUSE("tts_play_pause", raster = true),

    /** Tap zones only: the cell does nothing. */
    NONE("none", raster = true);

    fun supports(kind: ReaderKind): Boolean = when (kind) {
        ReaderKind.TEXT -> text
        ReaderKind.RASTER -> raster
    }

    /** A slider adjusts a value by dragging across the module instead of acting on a tap. */
    val isSlider: Boolean
        get() = this == BRIGHTNESS_SLIDER || this == FONT_SIZE_SLIDER ||
            this == LINE_HEIGHT_SLIDER || this == AUTO_READING_SPEED_SLIDER

    /** One step of a value a slider adjusts; offered to tap zones only, bars use the slider. */
    val isStep: Boolean
        get() = this == BRIGHTNESS_UP || this == BRIGHTNESS_DOWN ||
            this == FONT_SIZE_UP || this == FONT_SIZE_DOWN

    /** Sizes this control can take: sliders are a vertical or a horizontal bar, nothing else. */
    val allowedSizes: List<ReaderControlSize>
        get() = if (isSlider) SLIDER_SIZES else ReaderControlSize.entries

    /** True when this control may be placed in [bar] of the [kind] reader. */
    fun fits(bar: ReaderBar, kind: ReaderKind): Boolean = when {
        this == MENU || this == TTS_PLAY_PAUSE || this == NONE || isStep -> false
        this == MORE || this == BACK || this == TITLE -> bar == ReaderBar.TOP && supports(kind)
        isSlider -> bar == ReaderBar.BOTTOM && supports(kind)
        else -> supports(kind)
    }

    /** True when this control may be assigned to a tap zone. */
    val fitsTapZone: Boolean
        get() = this != MORE && this != INFO && this != BACK && this != TITLE && !isSlider

    companion object {
        private val byKey = entries.associateBy(ReaderControl::storageKey)
        private val SLIDER_SIZES = listOf(ReaderControlSize.TALL, ReaderControlSize.WIDE)

        fun fromStorageKey(key: String): ReaderControl? = byKey[key]
    }
}

/** Columns of a bar's grid: small cells on top, capsule-height cells at the bottom. */
fun readerControlColumns(bar: ReaderBar): Int = if (bar == ReaderBar.TOP) 8 else 6

/**
 * Sizes a control can take, as columns x rows. [FULL] spans the whole row whatever the grid.
 *
 * [storageKey] is persisted in user settings; never rename an existing key.
 */
enum class ReaderControlSize(val storageKey: String, private val columns: Int, val rows: Int) {
    SMALL("1x1", 1, 1),
    WIDE("2x1", 2, 1),
    TALL("1x2", 1, 2),
    LARGE("2x2", 2, 2),
    LONG("4x1", 4, 1),
    FULL("full", Int.MAX_VALUE, 1);

    /** Columns taken on a grid of [gridColumns]. */
    fun span(gridColumns: Int): Int = minOf(columns, gridColumns)

    companion object {
        private val byKey = entries.associateBy(ReaderControlSize::storageKey)

        fun fromStorageKey(key: String): ReaderControlSize? = byKey[key]

        /**
         * The size closest to a free-form [columns] x [rows] request on a grid of [gridColumns],
         * used while a resize handle is dragged. Ties resolve to the earlier (smaller) size.
         */
        fun nearest(
            columns: Float,
            rows: Float,
            gridColumns: Int,
            allowed: List<ReaderControlSize> = entries
        ): ReaderControlSize = allowed.minBy { size ->
            val dc = size.span(gridColumns) - columns
            val dr = size.rows - rows
            dc * dc + dr * dr
        }
    }
}

/** One placed control. [id] is unique inside its layout so the same control can appear twice. */
data class ReaderControlSlot(
    val id: String,
    val control: ReaderControl,
    val size: ReaderControlSize
)

/**
 * Ordered controls of one reader bar.
 *
 * Instances are immutable and always normalized:
 * - only controls that fit the bar are kept, each with a unique id;
 * - a top bar ends with exactly one [ReaderControl.MORE];
 * - a bottom bar holds at least one [ReaderControl.CATALOG].
 *
 * A top bar is laid out from the top down; a bottom bar from the bottom up, so the first slot of
 * a bottom bar sits in the lowest row. See [placeReaderControls].
 */
class ReaderBarLayout private constructor(
    val bar: ReaderBar,
    val kind: ReaderKind,
    val slots: List<ReaderControlSlot>
) {
    val columns: Int get() = readerControlColumns(bar)

    fun plan(maxRows: Int = Int.MAX_VALUE): ReaderControlGridPlan = placeReaderControls(slots, columns, maxRows)

    fun slot(id: String): ReaderControlSlot? = slots.firstOrNull { it.id == id }

    fun contains(control: ReaderControl): Boolean = slots.any { it.control == control }

    /** False for More, and for the last remaining catalog of a bottom bar. */
    fun canRemove(id: String): Boolean {
        val slot = slot(id) ?: return false
        return when {
            slot.control == ReaderControl.MORE -> false
            bar == ReaderBar.BOTTOM && slot.control == ReaderControl.CATALOG ->
                slots.count { it.control == ReaderControl.CATALOG } > 1
            else -> true
        }
    }

    /** More stays last, so it cannot be dragged. */
    fun canMove(id: String): Boolean = slot(id)?.let { it.control != ReaderControl.MORE } ?: false

    fun remove(id: String): ReaderBarLayout =
        if (canRemove(id)) create(bar, kind, slots.filterNot { it.id == id }) else this

    /** Adds [control] at [index] (default: the end, before More). A control that does not fit is ignored. */
    fun add(
        control: ReaderControl,
        size: ReaderControlSize = defaultReaderControlSize(control, bar),
        index: Int? = null
    ): ReaderBarLayout {
        if (!control.fits(bar, kind) || control == ReaderControl.MORE) return this
        val added = slots.toMutableList()
        added.add((index ?: added.size).coerceIn(0, added.size), ReaderControlSlot(nextId(), control, size))
        return create(bar, kind, added)
    }

    /**
     * Swaps the control of slot [id], keeping its position. The slot keeps its size unless [size]
     * is given or the new control cannot take it.
     */
    fun replace(id: String, control: ReaderControl, size: ReaderControlSize? = null): ReaderBarLayout {
        val slot = slot(id) ?: return this
        val newSize = size ?: slot.size
        if (slot.control == control && slot.size == newSize) return this
        if (slot.control != control &&
            (!canRemove(id) || !control.fits(bar, kind) || control == ReaderControl.MORE)
        ) return this
        return create(bar, kind, slots.map { if (it.id == id) it.copy(control = control, size = newSize) else it })
    }

    fun resize(id: String, size: ReaderControlSize): ReaderBarLayout {
        val slot = slot(id) ?: return this
        if (slot.size == size || size !in slot.control.allowedSizes) return this
        return create(bar, kind, slots.map { if (it.id == id) it.copy(size = size) else it })
    }

    fun moveTo(id: String, index: Int): ReaderBarLayout {
        if (!canMove(id)) return this
        val moved = slots.toMutableList()
        val slot = moved.first { it.id == id }
        moved.remove(slot)
        moved.add(index.coerceIn(0, moved.size), slot)
        return create(bar, kind, moved)
    }

    private fun nextId(): String {
        val used = slots.mapTo(HashSet()) { it.id }
        var number = slots.size + 1
        while ("s$number" in used) number++
        return "s$number"
    }

    override fun equals(other: Any?): Boolean =
        other is ReaderBarLayout && bar == other.bar && kind == other.kind && slots == other.slots

    override fun hashCode(): Int = 31 * (31 * bar.hashCode() + kind.hashCode()) + slots.hashCode()

    override fun toString(): String =
        "ReaderBarLayout($kind $bar: " +
            slots.joinToString { "${it.control.storageKey}:${it.size.storageKey}" } + ")"

    companion object {
        /** Builds a normalized layout from possibly incomplete or invalid input. */
        fun create(bar: ReaderBar, kind: ReaderKind, slots: List<ReaderControlSlot>): ReaderBarLayout {
            val usedIds = HashSet<String>()
            var generated = 0
            fun uniqueId(preferred: String): String {
                var id = preferred
                while (id.isBlank() || !usedIds.add(id)) id = "n${++generated}"
                return id
            }

            val kept = slots.filter { it.control.fits(bar, kind) }.map { slot ->
                if (slot.size in slot.control.allowedSizes) slot
                else slot.copy(size = defaultReaderControlSize(slot.control, bar))
            }
            val normalized = ArrayList<ReaderControlSlot>(kept.size + 1)
            when (bar) {
                ReaderBar.TOP -> {
                    val more = kept.firstOrNull { it.control == ReaderControl.MORE }
                        ?: ReaderControlSlot("more", ReaderControl.MORE, ReaderControlSize.SMALL)
                    kept.filterTo(normalized) { it.control != ReaderControl.MORE }
                    normalized += more
                }
                ReaderBar.BOTTOM -> {
                    normalized += kept
                    if (kept.none { it.control == ReaderControl.CATALOG }) {
                        normalized += ReaderControlSlot("catalog", ReaderControl.CATALOG, ReaderControlSize.FULL)
                    }
                }
            }
            return ReaderBarLayout(bar, kind, normalized.map { it.copy(id = uniqueId(it.id)) })
        }

        /** The layout closest to the built-in reader menu. */
        fun default(bar: ReaderBar, kind: ReaderKind): ReaderBarLayout {
            val small = ReaderControlSize.SMALL
            val wide = ReaderControlSize.WIDE
            val full = ReaderControlSize.FULL
            val controls: List<Pair<ReaderControl, ReaderControlSize>> = when (kind) {
                ReaderKind.TEXT -> when (bar) {
                    ReaderBar.TOP -> listOf(
                        ReaderControl.BACK to small,
                        ReaderControl.TITLE to ReaderControlSize.LONG,
                        ReaderControl.LISTEN to small,
                        ReaderControl.BOOKMARK to small,
                        ReaderControl.MORE to small
                    )
                    ReaderBar.BOTTOM -> listOf(
                        ReaderControl.NOTES to wide,
                        ReaderControl.SEARCH to wide,
                        ReaderControl.THEME to wide,
                        ReaderControl.INFO to full,
                        ReaderControl.CATALOG to full
                    )
                }
                ReaderKind.RASTER -> when (bar) {
                    ReaderBar.TOP -> listOf(
                        ReaderControl.BACK to small,
                        ReaderControl.TITLE to wide,
                        ReaderControl.PAGE_MODE to small,
                        ReaderControl.ZOOM_LOCK to small,
                        ReaderControl.LISTEN to small,
                        ReaderControl.BOOKMARK to small,
                        ReaderControl.MORE to small
                    )
                    ReaderBar.BOTTOM -> listOf(
                        ReaderControl.ANNOTATE to wide,
                        ReaderControl.BOOKMARK_LIST to wide,
                        ReaderControl.IMAGE_ADJUST to wide,
                        ReaderControl.CATALOG to full
                    )
                }
            }
            return create(
                bar,
                kind,
                controls.mapIndexed { index, (control, size) -> ReaderControlSlot("s${index + 1}", control, size) }
            )
        }
    }
}

/** Size a newly added control starts with. */
fun defaultReaderControlSize(control: ReaderControl, bar: ReaderBar): ReaderControlSize = when {
    control == ReaderControl.CATALOG || control == ReaderControl.INFO -> ReaderControlSize.FULL
    control == ReaderControl.TITLE -> ReaderControlSize.LONG
    control.isSlider -> ReaderControlSize.TALL
    else -> ReaderControlSize.SMALL
}

/**
 * Grid cell of a placed slot, [span] columns wide. [row] 0 is the top row of a top bar and the
 * bottom row of a bottom bar.
 */
data class ReaderControlPlacement(
    val slot: ReaderControlSlot,
    val column: Int,
    val row: Int,
    val span: Int
)

data class ReaderControlGridPlan(
    val columns: Int,
    val placements: List<ReaderControlPlacement>,
    val rowCount: Int,
    /** Slots left out because they would exceed the row limit; they stay in the layout. */
    val overflow: List<ReaderControlSlot>
)

/**
 * Places [slots] on a grid of [columns] columns.
 *
 * Each slot takes the first position it fits (scanning a row from the start, then the next row),
 * so smaller controls fill the gaps beside taller ones, as on the iOS Control Center. Slots that
 * would reach past [maxRows] are reported as overflow instead of being placed.
 */
fun placeReaderControls(
    slots: List<ReaderControlSlot>,
    columns: Int,
    maxRows: Int = Int.MAX_VALUE
): ReaderControlGridPlan {
    val occupied = HashSet<Int>()
    fun isFree(column: Int, row: Int, span: Int, rows: Int): Boolean {
        if (column + span > columns) return false
        for (r in row until row + rows) {
            for (c in column until column + span) {
                if (r * columns + c in occupied) return false
            }
        }
        return true
    }

    val placements = ArrayList<ReaderControlPlacement>(slots.size)
    val overflow = ArrayList<ReaderControlSlot>()
    var rowCount = 0
    for (slot in slots) {
        val span = slot.size.span(columns)
        val rows = slot.size.rows
        var position = 0
        while (!isFree(position % columns, position / columns, span, rows)) position++
        val column = position % columns
        val row = position / columns
        if (row.toLong() + rows > maxRows) {
            overflow += slot
            continue
        }
        for (r in row until row + rows) {
            for (c in column until column + span) occupied += r * columns + c
        }
        placements += ReaderControlPlacement(slot, column, row, span)
        rowCount = maxOf(rowCount, row + rows)
    }
    return ReaderControlGridPlan(columns, placements, rowCount, overflow)
}

/**
 * Empty cells (column to row) shown as placeholders while editing: every free cell of the rows in
 * use, plus one more row when [maxRows] allows it.
 */
fun ReaderControlGridPlan.freeCells(maxRows: Int): List<Pair<Int, Int>> {
    val occupied = HashSet<Int>()
    for (placement in placements) {
        for (r in placement.row until placement.row + placement.slot.size.rows) {
            for (c in placement.column until placement.column + placement.span) occupied += r * columns + c
        }
    }
    val rows = minOf(rowCount + 1, maxRows)
    return (0 until rows * columns).filter { it !in occupied }.map { it % columns to it / columns }
}

const val READER_TAP_ZONE_COUNT = 9
const val READER_TAP_ZONE_CENTER = 4

/**
 * Controls of the 3x3 tap grid, row by row from the top left. The center cell always opens the
 * reader menu.
 */
class ReaderTapZones private constructor(val cells: List<ReaderControl>) {
    /** Default grid: left column previous page, right column next page. */
    constructor() : this(DEFAULT_CELLS)

    operator fun get(index: Int): ReaderControl = cells.getOrElse(index) { ReaderControl.MENU }

    fun canEdit(index: Int): Boolean = index in cells.indices && index != READER_TAP_ZONE_CENTER

    fun with(index: Int, control: ReaderControl): ReaderTapZones {
        if (!canEdit(index) || !control.fitsTapZone || cells[index] == control) return this
        return ReaderTapZones(cells.toMutableList().also { it[index] = control })
    }

    override fun equals(other: Any?): Boolean = other is ReaderTapZones && cells == other.cells

    override fun hashCode(): Int = cells.hashCode()

    override fun toString(): String = "ReaderTapZones(" + cells.joinToString { it.storageKey } + ")"

    companion object {
        private val DEFAULT_CELLS = List(READER_TAP_ZONE_COUNT) { index ->
            when {
                index == READER_TAP_ZONE_CENTER -> ReaderControl.MENU
                index % 3 == 0 -> ReaderControl.PREVIOUS_PAGE
                index % 3 == 2 -> ReaderControl.NEXT_PAGE
                else -> ReaderControl.NONE
            }
        }

        /** Missing or invalid cells take the default; the center is always the menu. */
        fun create(cells: List<ReaderControl?>): ReaderTapZones = ReaderTapZones(
            List(READER_TAP_ZONE_COUNT) { index ->
                val control = cells.getOrNull(index)
                when {
                    index == READER_TAP_ZONE_CENTER -> ReaderControl.MENU
                    control == null || !control.fitsTapZone -> DEFAULT_CELLS[index]
                    else -> control
                }
            }
        )
    }
}

/** Left and right tap columns keep the width of the built-in edge strips. */
const val READER_TAP_ZONE_EDGE_RATIO = 0.3f

/** Index of the tap cell under a point given as fractions of the reader width and height. */
fun resolveReaderTapCell(xRatio: Float, yRatio: Float): Int {
    val column = when {
        xRatio < READER_TAP_ZONE_EDGE_RATIO -> 0
        xRatio > 1f - READER_TAP_ZONE_EDGE_RATIO -> 2
        else -> 1
    }
    val row = (yRatio * 3f).toInt().coerceIn(0, 2)
    return row * 3 + column
}

/**
 * User customization of the reader menu and tap zones.
 *
 * [tapZones] is null until the user customizes them; the reader then keeps its built-in edge-tap
 * behaviour.
 */
data class ReaderControlSettings(
    val textTop: ReaderBarLayout = ReaderBarLayout.default(ReaderBar.TOP, ReaderKind.TEXT),
    val textBottom: ReaderBarLayout = ReaderBarLayout.default(ReaderBar.BOTTOM, ReaderKind.TEXT),
    val rasterTop: ReaderBarLayout = ReaderBarLayout.default(ReaderBar.TOP, ReaderKind.RASTER),
    val rasterBottom: ReaderBarLayout = ReaderBarLayout.default(ReaderBar.BOTTOM, ReaderKind.RASTER),
    val tapZones: ReaderTapZones? = null
) {
    fun layout(bar: ReaderBar, kind: ReaderKind): ReaderBarLayout = when (kind) {
        ReaderKind.TEXT -> if (bar == ReaderBar.TOP) textTop else textBottom
        ReaderKind.RASTER -> if (bar == ReaderBar.TOP) rasterTop else rasterBottom
    }

    fun withLayout(layout: ReaderBarLayout): ReaderControlSettings = when (layout.kind) {
        ReaderKind.TEXT ->
            if (layout.bar == ReaderBar.TOP) copy(textTop = layout) else copy(textBottom = layout)
        ReaderKind.RASTER ->
            if (layout.bar == ReaderBar.TOP) copy(rasterTop = layout) else copy(rasterBottom = layout)
    }
}
