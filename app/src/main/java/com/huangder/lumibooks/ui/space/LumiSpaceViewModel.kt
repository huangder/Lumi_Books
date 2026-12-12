package com.huangder.lumibooks.ui.space

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.dao.BookDao
import com.huangder.lumibooks.data.local.dao.NoteDao
import com.huangder.lumibooks.data.local.dao.SpaceReflectionDao
import com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

data class SpaceReunionDay(
    val date: LocalDate,
    val isToday: Boolean,
    val items: List<ReunionItem>,
    /** Latest reply the reader left under each highlight, keyed by [ReunionItem.key]. */
    val replies: Map<String, SpaceReflectionEntity>,
    val canGoBack: Boolean
)

@HiltViewModel
class LumiSpaceViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext context: android.content.Context,
    private val dataStoreManager: DataStoreManager,
    noteDao: NoteDao,
    private val bookDao: BookDao,
    private val reflectionDao: SpaceReflectionDao,
    private val wallDao: com.huangder.lumibooks.data.local.dao.SpaceWallDao,
    premiumAccess: com.huangder.lumibooks.edition.PremiumAccess,
    private val readingRepository: com.huangder.lumibooks.domain.repository.ReadingRepository,
    private val journalDao: com.huangder.lumibooks.data.local.dao.ReadingJournalDao
) : ViewModel() {
    private val appContext = context.applicationContext

    /** Premium unlocked; the open-source build reports true. */
    val unlocked: StateFlow<Boolean> = premiumAccess.unlocked

    private val _stickers = MutableStateFlow<List<com.huangder.lumibooks.ui.space.stickers.SpaceSticker>>(emptyList())
    val stickers: StateFlow<List<com.huangder.lumibooks.ui.space.stickers.SpaceSticker>> = _stickers.asStateFlow()

    private val importDir = java.io.File(appContext.filesDir, IMPORT_DIR)
    private val _imported = MutableStateFlow<List<com.huangder.lumibooks.ui.space.stickers.ImportedSticker>>(emptyList())
    val imported: StateFlow<List<com.huangder.lumibooks.ui.space.stickers.ImportedSticker>> = _imported.asStateFlow()

    private val _recentStickers = MutableStateFlow<List<String>>(emptyList())
    val recentStickers: StateFlow<List<String>> = _recentStickers.asStateFlow()
    private val prefs = context.getSharedPreferences("lumi_space", android.content.Context.MODE_PRIVATE)

    /** The wall's paper and whether it follows the app's light/dark or is pinned. */
    private val _wallPaper = MutableStateFlow(com.huangder.lumibooks.ui.space.wall.WallPaper.of(prefs.getString(KEY_WALL_PAPER, null)))
    val wallPaper: StateFlow<com.huangder.lumibooks.ui.space.wall.WallPaper> = _wallPaper.asStateFlow()
    private val _wallTone = MutableStateFlow(com.huangder.lumibooks.ui.space.wall.WallTone.of(prefs.getString(KEY_WALL_TONE, null)))
    val wallTone: StateFlow<com.huangder.lumibooks.ui.space.wall.WallTone> = _wallTone.asStateFlow()

    fun setWallPaper(paper: com.huangder.lumibooks.ui.space.wall.WallPaper) {
        _wallPaper.value = paper
        prefs.edit().putString(KEY_WALL_PAPER, paper.key).apply()
    }

    fun setWallTone(tone: com.huangder.lumibooks.ui.space.wall.WallTone) {
        _wallTone.value = tone
        prefs.edit().putString(KEY_WALL_TONE, tone.key).apply()
    }

    val nickname: StateFlow<String> = dataStoreManager.nickname
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    /** Live wall rows (deleted ones filtered out), in paint order. */
    val wallItems: StateFlow<List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>> =
        wallDao.observeAll().map { rows -> rows.filterNot { it.deleted } }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _slogan = MutableStateFlow<SloganPick?>(null)
    val slogan: StateFlow<SloganPick?> = _slogan.asStateFlow()
    private var sloganSlotKey: String? = null
    /** The previous visit, read once per process so "welcome back" survives this session. */
    private val previousOpen: java.time.LocalDateTime? = prefs.getLong(KEY_LAST_OPEN, 0L)
        .takeIf { it > 0L }
        ?.let { java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(it), java.time.ZoneId.systemDefault()) }
    private val wallMutex = kotlinx.coroutines.sync.Mutex()

    init {
        _recentStickers.value = prefs.getString(KEY_RECENT_STICKERS, "").orEmpty().split(',').filter { it.isNotBlank() }
        viewModelScope.launch(Dispatchers.IO) {
            _stickers.value = com.huangder.lumibooks.ui.space.stickers.SpaceStickerCatalog.load(appContext)
            refreshImported()
        }
        refreshSlogan()
        prefs.edit().putLong(KEY_LAST_OPEN, System.currentTimeMillis()).apply()
        viewModelScope.launch(Dispatchers.Default) {
            combine(wallDao.observeAll(), bookDao.observeVisibleBooks()) { rows, books -> rows to books }
                .collect { (rows, books) -> pinNewCovers(rows, books) }
        }
    }

    /** Re-picks the home line when the part of the day has changed since it was chosen. */
    fun refreshSlogan() {
        val now = java.time.LocalDateTime.now()
        val slot = sloganSlot(now, previousOpen)
        if (slot == sloganSlotKey && _slogan.value != null) return
        val firstVisit = !prefs.getBoolean(KEY_FIRST_VISIT_DONE, false)
        val stored = prefs.getString(KEY_SLOGAN_SLOT, null)?.split('|')
        val pick = if (!firstVisit && stored?.size == 2 && stored[0] == slot) SloganPick.parse(stored[1]) else null
        val chosen = pick ?: run {
            val recent = prefs.getString(KEY_SLOGAN_RECENT, "").orEmpty().split(',').filter { it.isNotBlank() }
            val next = pickSlogan(now, previousOpen, firstVisit, recent)
            prefs.edit()
                .putString(KEY_SLOGAN_SLOT, "$slot|${next.key}")
                .putString(KEY_SLOGAN_RECENT, (listOf(next.key) + recent).take(SLOGAN_RECENT_LIMIT).joinToString(","))
                .putBoolean(KEY_FIRST_VISIT_DONE, true)
                .apply()
            next
        }
        sloganSlotKey = slot
        _slogan.value = chosen
    }

    /**
     * Pins covers of books the reader has started. The first time the wall is set up only the
     * six most recent go up; afterwards any book opened since then joins. A cover once
     * taken down keeps its deleted row and is never pinned again.
     */
    private suspend fun pinNewCovers(
        rows: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>,
        books: List<com.huangder.lumibooks.data.local.entity.BookEntity>
    ) = wallMutex.withLock {
        if (prefs.getInt(KEY_WALL_LAYOUT, 0) < WALL_LAYOUT_VERSION) {
            // Earlier builds pinned too many covers too tightly; nothing on the wall was placed
            // by hand yet, so start over and let the next emission seed the new layout.
            prefs.edit().putInt(KEY_WALL_LAYOUT, WALL_LAYOUT_VERSION).remove(KEY_WALL_SEEDED_AT).commit()
            if (rows.isNotEmpty()) {
                wallDao.deleteAll()
                return@withLock
            }
        }
        val pinned = rows.mapNotNullTo(HashSet()) { it.refId }
        val seededAt = prefs.getLong(KEY_WALL_SEEDED_AT, 0L)
        val started = books.filter { it.lastReadTime > 0L && it.id !in pinned }
        val fresh = if (seededAt == 0L) {
            started.sortedByDescending { it.lastReadTime }.take(INITIAL_COVERS).reversed()
        } else {
            started.filter { it.lastReadTime > seededAt }.sortedBy { it.lastReadTime }
        }
        if (seededAt == 0L) prefs.edit().putLong(KEY_WALL_SEEDED_AT, System.currentTimeMillis()).apply()
        if (fresh.isEmpty()) return@withLock
        val boxes = rows.filterNot { it.deleted }.map { row ->
            com.huangder.lumibooks.ui.space.wall.WallBox(
                row.x, row.y, com.huangder.lumibooks.ui.space.wall.WallPlacement.COVER_WIDTH * row.scale, com.huangder.lumibooks.ui.space.wall.WallPlacement.COVER_HEIGHT * row.scale
            )
        }.toMutableList()
        var z = (rows.maxOfOrNull { it.z } ?: 0) + 1
        val now = System.currentTimeMillis()
        val added = fresh.map { book ->
            val id = "cover-${book.id}"
            val pose = com.huangder.lumibooks.ui.space.wall.WallPlacement.coverPose(id)
            val w = com.huangder.lumibooks.ui.space.wall.WallPlacement.COVER_WIDTH * pose.scale
            val h = com.huangder.lumibooks.ui.space.wall.WallPlacement.COVER_HEIGHT * pose.scale
            val (x, y) = com.huangder.lumibooks.ui.space.wall.WallPlacement.place(boxes, w, h, com.huangder.lumibooks.ui.space.wall.WallPlacement.seedOf(id))
            boxes += com.huangder.lumibooks.ui.space.wall.WallBox(x, y, w, h)
            com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity(
                id = id, type = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK, refId = book.id, x = x, y = y,
                rotation = pose.rotation, scale = pose.scale, z = z++,
                clip = pose.clip, clipOffset = pose.clipOffset, createdAt = now
            )
        }
        wallDao.upsertAll(added)
    }

    /**
     * Pins a book's cover to a free spot on the wall (from the bookshelf menu). Reports false
     * when it is already up there.
     */
    fun pinBookToWall(bookId: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val added = wallMutex.withLock {
                val rows = wallDao.getAll()
                val id = "cover-$bookId"
                val existing = rows.firstOrNull { it.id == id }
                if (existing != null && !existing.deleted) return@withLock false
                val placement = com.huangder.lumibooks.ui.space.wall.WallPlacement
                val boxes = rows.filterNot { it.deleted }.map { row ->
                    com.huangder.lumibooks.ui.space.wall.WallBox(
                        row.x, row.y, placement.COVER_WIDTH * row.scale, placement.COVER_HEIGHT * row.scale
                    )
                }
                val pose = placement.coverPose(id)
                val w = placement.COVER_WIDTH * pose.scale
                val h = placement.COVER_HEIGHT * pose.scale
                val (x, y) = placement.place(boxes, w, h, placement.seedOf(id))
                val row = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity(
                    id = id, type = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK, refId = bookId,
                    x = x, y = y, rotation = pose.rotation, scale = pose.scale,
                    z = (rows.filterNot { it.deleted }.maxOfOrNull { it.z } ?: 0) + 1,
                    clip = pose.clip, clipOffset = pose.clipOffset, createdAt = System.currentTimeMillis()
                )
                record(existing, row)
                wallDao.upsert(row)
                true
            }
            onResult(added)
        }
    }

    // ── Editing the wall ──

    private fun nextZ(): Int = (wallItems.value.maxOfOrNull { it.z } ?: 0) + 1

    private fun rememberRecent(id: String) {
        val next = (listOf(id) + _recentStickers.value.filter { it != id }).take(RECENT_STICKER_LIMIT)
        _recentStickers.value = next
        prefs.edit().putString(KEY_RECENT_STICKERS, next.joinToString(",")).apply()
    }

    private fun jitterRotation(seed: String, range: Float): Float =
        (kotlin.random.Random(seed.hashCode().toLong() xor System.nanoTime()).nextFloat() * 2f - 1f) * range

    /** Pins a sticker at [x],[y] (wall units) and returns the new row's id. */
    // ── History (撤销 / 重做) ──
    // Each step keeps the affected rows before and after; a row that didn't exist is kept as a
    // soft-deleted copy, so restoring a side is always a plain upsert.
    private class HistoryStep(val before: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>, val after: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>)
    private val undoSteps = ArrayDeque<HistoryStep>()
    private val redoSteps = ArrayDeque<HistoryStep>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private fun record(before: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>, after: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>) {
        if (before.isEmpty() && after.isEmpty()) return
        undoSteps.addLast(HistoryStep(before, after))
        while (undoSteps.size > HISTORY_LIMIT) undoSteps.removeFirst()
        redoSteps.clear()
        _canUndo.value = true
        _canRedo.value = false
    }

    private fun record(before: com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity?, after: com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity) =
        record(listOf(before ?: after.copy(deleted = true)), listOf(after))

    fun undo() {
        val step = undoSteps.removeLastOrNull() ?: return
        redoSteps.addLast(step)
        _canUndo.value = undoSteps.isNotEmpty()
        _canRedo.value = true
        val now = System.currentTimeMillis()
        viewModelScope.launch { wallDao.upsertAll(step.before.map { it.copy(updatedAt = now) }) }
    }

    fun redo() {
        val step = redoSteps.removeLastOrNull() ?: return
        undoSteps.addLast(step)
        _canUndo.value = true
        _canRedo.value = redoSteps.isNotEmpty()
        val now = System.currentTimeMillis()
        viewModelScope.launch { wallDao.upsertAll(step.after.map { it.copy(updatedAt = now) }) }
    }

    /** One step down the pile: swaps places with the item just below it. */
    fun sendBackward(id: String) {
        val rows = wallItems.value.sortedBy { it.z }
        val i = rows.indexOfFirst { it.id == id }
        if (i <= 0) return
        val row = rows[i]
        val below = rows[i - 1]
        val now = System.currentTimeMillis()
        val after = listOf(row.copy(z = below.z, updatedAt = now), below.copy(z = row.z, updatedAt = now))
        // Equal z values: nudge so the order really changes.
        val fixed = if (row.z == below.z) listOf(row.copy(z = below.z - 1, updatedAt = now), below) else after
        record(listOf(row, below), fixed)
        viewModelScope.launch { wallDao.upsertAll(fixed) }
    }

    fun toggleLock(id: String) {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return
        val after = row.copy(locked = !row.locked, updatedAt = System.currentTimeMillis())
        record(row, after)
        viewModelScope.launch { wallDao.upsert(after) }
    }

    /** Swaps a cover's clip for the next one in the tin. */
    fun cycleClip(id: String) {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return
        val clips = com.huangder.lumibooks.ui.space.wall.WallPlacement.CLIPS
        val next = clips[(clips.indexOf(row.clip) + 1).mod(clips.size)]
        val after = row.copy(clip = next, updatedAt = System.currentTimeMillis())
        record(row, after)
        viewModelScope.launch { wallDao.upsert(after) }
    }

    fun addSticker(payload: com.huangder.lumibooks.ui.space.stickers.StickerPayload, x: Float, y: Float, extraStyle: String = ""): String {
        val id = "sticker-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val (refId, style) = when (payload) {
            is com.huangder.lumibooks.ui.space.stickers.StickerPayload.Catalog -> {
                val st = payload.sticker
                val (w, h) = com.huangder.lumibooks.ui.space.wall.WallPlacement.stickerFootprint(st.widthPx, st.heightPx)
                rememberRecent(st.id)
                st.id to org.json.JSONObject().put("w", w.toDouble()).put("h", h.toDouble()).put("src", st.assetPath).toString()
            }
            is com.huangder.lumibooks.ui.space.stickers.StickerPayload.Imported -> {
                val file = payload.sticker.file
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(file.absolutePath, opts)
                val (w, h) = com.huangder.lumibooks.ui.space.wall.WallPlacement.stickerFootprint(opts.outWidth, opts.outHeight)
                rememberRecent(payload.sticker.id)
                // Photos get a little more room than die-cut art.
                val style = org.json.JSONObject().put("w", w * 1.25).put("h", h * 1.25).put("file", "$IMPORT_DIR/${file.name}")
                // Edge colour and width chosen in the photo sheet.
                runCatching { org.json.JSONObject(extraStyle) }.getOrNull()?.let { extra ->
                    extra.keys().forEach { key -> style.put(key, extra.get(key)) }
                }
                "${com.huangder.lumibooks.ui.space.wall.IMPORTED_PREFIX}${payload.sticker.id}" to style.toString()
            }
        }
        val row = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity(
            id = id, type = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_STICKER, refId = refId,
            x = x, y = y, rotation = jitterRotation(id, 15f), scale = 1f, z = nextZ(), styleJson = style, createdAt = now
        )
        record(null, row)
        viewModelScope.launch { wallDao.upsert(row) }
        return id
    }

    /**
     * Pins a book's cover at ([x], [y]) on top of everything. A cover taken down earlier comes back
     * under its old id; one already up just moves here.
     */
    fun addBook(bookId: String, x: Float, y: Float): String {
        val id = "cover-$bookId"
        val pose = com.huangder.lumibooks.ui.space.wall.WallPlacement.coverPose(id)
        val row = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity(
            id = id, type = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK, refId = bookId,
            x = x, y = y, rotation = pose.rotation, scale = pose.scale, z = nextZ(),
            clip = pose.clip, clipOffset = pose.clipOffset, createdAt = System.currentTimeMillis()
        )
        record(wallItems.value.firstOrNull { it.id == id }, row)
        viewModelScope.launch { wallDao.upsert(row) }
        return id
    }

    fun addTextItem(kind: String, text: String, styleJson: String, x: Float, y: Float): String {
        val id = "$kind-${UUID.randomUUID()}"
        val row = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity(
            id = id, type = kind, text = text.take(MAX_REFLECTION_LENGTH), x = x, y = y,
            rotation = jitterRotation(id, if (kind == com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_NOTE) 6f else 4f),
            z = nextZ(), styleJson = styleJson, createdAt = System.currentTimeMillis()
        )
        record(null, row)
        viewModelScope.launch { wallDao.upsert(row) }
        return id
    }

    fun updateTextItem(id: String, text: String, styleJson: String) {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return
        val after = row.copy(text = text.take(MAX_REFLECTION_LENGTH), styleJson = styleJson, updatedAt = System.currentTimeMillis())
        record(row, after)
        viewModelScope.launch { wallDao.upsert(after) }
    }

    /** Saves where a dropped item landed and brings it to the front. */
    fun commitTransform(id: String, t: com.huangder.lumibooks.ui.space.wall.WallTransform) {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return
        val z = if (row.z == wallItems.value.maxOfOrNull { it.z }) row.z else nextZ()
        val after = row.copy(x = t.x, y = t.y, rotation = t.rotation, scale = t.scale, z = z, updatedAt = System.currentTimeMillis())
        record(row, after)
        viewModelScope.launch { wallDao.upsert(after) }
    }

    fun bringToFront(id: String) {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return
        val after = row.copy(z = nextZ(), updatedAt = System.currentTimeMillis())
        record(row, after)
        viewModelScope.launch { wallDao.upsert(after) }
    }

    fun duplicate(id: String): String? {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return null
        if (row.type == com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK) return null
        val copyId = "${row.type}-${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        val copy = row.copy(id = copyId, x = row.x + 18f, y = row.y + 18f, rotation = row.rotation + jitterRotation(copyId, 6f), z = nextZ(), createdAt = now, updatedAt = now)
        record(null, copy)
        viewModelScope.launch { wallDao.upsert(copy) }
        return copyId
    }

    /** Takes an item off the wall and returns it so the caller can offer an undo. */
    fun deleteItem(id: String): com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity? {
        val row = wallItems.value.firstOrNull { it.id == id } ?: return null
        record(listOf(row), listOf(row.copy(deleted = true)))
        viewModelScope.launch { wallDao.softDelete(id, System.currentTimeMillis()) }
        return row
    }

    fun restoreItem(row: com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity) {
        viewModelScope.launch { wallDao.upsert(row.copy(deleted = false, updatedAt = System.currentTimeMillis())) }
    }

    /** 撒一把: throws everything that isn't locked back onto the wall in a fresh loose pile. */
    fun scatter(): List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity> {
        val before = wallItems.value
        val movable = before.filterNot { it.locked }.shuffled()
        if (movable.isEmpty()) return before
        val boxes = mutableListOf<com.huangder.lumibooks.ui.space.wall.WallBox>()
        val now = System.currentTimeMillis()
        val seed = System.nanoTime()
        val moved = movable.mapIndexed { i, row ->
            val (w, h) = com.huangder.lumibooks.ui.space.wall.WallPlacement.footprint(row.type, row.styleJson)
            val (x, y) = com.huangder.lumibooks.ui.space.wall.WallPlacement.place(boxes, w * row.scale, h * row.scale, seed + i * 7919L)
            boxes += com.huangder.lumibooks.ui.space.wall.WallBox(x, y, w * row.scale, h * row.scale)
            val range = if (row.type == com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK) 7f else 15f
            row.copy(x = x, y = y, rotation = jitterRotation(row.id, range), z = i + 1, updatedAt = now)
        }
        record(movable, moved)
        viewModelScope.launch { wallDao.upsertAll(moved) }
        return before
    }

    /** Puts rows back exactly as they were (undo for 撒一把). */
    fun restoreLayout(rows: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>) {
        val now = System.currentTimeMillis()
        viewModelScope.launch { wallDao.upsertAll(rows.map { it.copy(updatedAt = now) }) }
    }

    /** Non-members may keep a few photo stickers; members and builds without a paywall have no cap. */
    fun canImportMore(): Boolean = unlocked.value || _imported.value.size < FREE_IMPORT_LIMIT

    /** Copies a picked photo into app storage as a sticker (longest side 1024px). */
    suspend fun importSticker(uri: android.net.Uri, ratio: String = "original"): com.huangder.lumibooks.ui.space.stickers.ImportedSticker? =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            runCatching {
                importDir.mkdirs()
                val resolver = appContext.contentResolver
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= IMPORT_MAX_SIDE) sample *= 2
                val decoded = resolver.openInputStream(uri)?.use {
                    android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@runCatching null
                val scale = minOf(1f, IMPORT_MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
                val bitmap = if (scale < 1f) {
                    android.graphics.Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true)
                } else decoded
                val oriented = cropToRatio(rotateByExif(bitmap, uri), ratio)
                val id = UUID.randomUUID().toString()
                val file = java.io.File(importDir, "$id.webp")
                file.outputStream().use { out ->
                    @Suppress("DEPRECATION")
                    val format = if (android.os.Build.VERSION.SDK_INT >= 30) android.graphics.Bitmap.CompressFormat.WEBP_LOSSY else android.graphics.Bitmap.CompressFormat.WEBP
                    oriented.compress(format, 88, out)
                }
                refreshImported()
                com.huangder.lumibooks.ui.space.stickers.ImportedSticker(id, file)
            }.getOrNull()
        }

    /** Centre crop to "1:1", "3:4" or "4:3" (width:height); "original" keeps the photo as is. */
    private fun cropToRatio(bitmap: android.graphics.Bitmap, ratio: String): android.graphics.Bitmap {
        val parts = ratio.split(':').mapNotNull { it.toFloatOrNull() }
        if (parts.size != 2 || parts[0] <= 0f || parts[1] <= 0f) return bitmap
        val target = parts[0] / parts[1]
        val current = bitmap.width.toFloat() / bitmap.height
        return if (current > target) {
            val w = (bitmap.height * target).toInt().coerceAtLeast(1)
            android.graphics.Bitmap.createBitmap(bitmap, (bitmap.width - w) / 2, 0, w, bitmap.height)
        } else {
            val h = (bitmap.width / target).toInt().coerceAtLeast(1)
            android.graphics.Bitmap.createBitmap(bitmap, 0, (bitmap.height - h) / 2, bitmap.width, h)
        }
    }

    private fun rotateByExif(bitmap: android.graphics.Bitmap, uri: android.net.Uri): android.graphics.Bitmap {
        val degrees = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL
                )) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        if (degrees == 0f) return bitmap
        val m = android.graphics.Matrix().apply { postRotate(degrees) }
        return android.graphics.Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun refreshImported() {
        _imported.value = importDir.listFiles { f -> f.extension == "webp" }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { com.huangder.lumibooks.ui.space.stickers.ImportedSticker(it.nameWithoutExtension, it) }
    }

    /** Null until the stored choice is known, so the wrong home never flashes. */
    val spaceHomeEnabled: StateFlow<Boolean?> = dataStoreManager.spaceHomeEnabled
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val today = MutableStateFlow(LocalDate.now())
    private val selectedDate = MutableStateFlow(today.value)

    val reflections: StateFlow<List<SpaceReflectionEntity>> = reflectionDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val highlights = noteDao.observeTextNotes().map { notes ->
        notes.asSequence()
            .filter { it.origin != "highlight_rule" && it.selectedText.isNotBlank() }
            .map { note ->
                ReunionHighlight(
                    key = note.syncId.ifBlank { "note:${note.id}" },
                    bookId = note.bookId,
                    text = note.selectedText,
                    note = note.note,
                    createdAt = note.createdAt
                )
            }
            .toList()
    }.distinctUntilChanged()

    private val books = bookDao.observeVisibleBooks().map { entities ->
        entities.map { book ->
            ReunionBook(
                id = book.id,
                title = book.title,
                finished = book.isManuallyMarkedRead ||
                    (book.readingProgress.isFinite() && book.readingProgress >= 1f),
                lastReadTime = book.lastReadTime
            )
        }
    }.distinctUntilChanged()

    val reunionDay: StateFlow<SpaceReunionDay?> = combine(
        highlights, reflections, books, selectedDate, today
    ) { highlights, reflections, books, date, today ->
        val words = reflections.map { ReunionWords(it.id, it.text, it.bookId, it.createdAt) }
        val items = selectDailyReunions(date, highlights, words, books)
        val replies = reflections
            .filter { it.kind == SpaceReflectionEntity.KIND_REUNION_REPLY && it.noteSyncId != null }
            .groupBy { it.noteSyncId!! }
            .mapValues { (_, list) -> list.maxBy { it.createdAt } }
        val earliest = highlights.minOfOrNull { it.createdAt }
        val canGoBack = earliest != null &&
            date.minusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() > earliest
        SpaceReunionDay(date, date == today, items, replies, canGoBack)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * The reunion pile: one card per day, today first, then up to six earlier days that have
     * something to bring back. Each day's pick is the same fixed selection as [reunionDay].
     */
    val reunionDays: StateFlow<List<SpaceReunionDay>> = combine(
        highlights, reflections, books, today
    ) { highlights, reflections, books, today ->
        val words = reflections.map { ReunionWords(it.id, it.text, it.bookId, it.createdAt) }
        val replies = reflections
            .filter { it.kind == SpaceReflectionEntity.KIND_REUNION_REPLY && it.noteSyncId != null }
            .groupBy { it.noteSyncId!! }
            .mapValues { (_, list) -> list.maxBy { it.createdAt } }
        val earliest = (highlights.map { it.createdAt } + words.map { it.createdAt }).minOrNull()
        reunionWindow(today, earliest, java.time.ZoneId.systemDefault()).mapNotNull { date ->
            val items = selectDailyReunions(date, highlights, words, books)
            if (items.isEmpty() && date != today) null
            else SpaceReunionDay(date, date == today, items, replies, canGoBack = false)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Counts and the newest entry for the panel's drawer card (the cross-book feed's default view). */
    val drawerSummary: StateFlow<SpaceDrawerSummary> = combine(highlights, reflections, books) { highlights, reflections, books ->
        val notes = highlights.count { it.note.isNotBlank() }
        val newestMark = highlights.maxByOrNull { it.createdAt }
        val newestWords = reflections.maxByOrNull { it.createdAt }
        val wordsWin = newestWords != null && (newestMark == null || newestWords.createdAt > newestMark.createdAt)
        val bookId = if (wordsWin) newestWords?.bookId else newestMark?.bookId
        SpaceDrawerSummary(
            highlights = highlights.size - notes,
            notes = notes,
            words = reflections.size,
            latestText = (if (wordsWin) newestWords?.text else newestMark?.text)?.trim()?.take(120),
            latestBookTitle = bookId?.let { id -> books.firstOrNull { it.id == id }?.title }
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SpaceDrawerSummary())

    val selectedDay: StateFlow<LocalDate> = selectedDate.asStateFlow()

    /** Called when the screen resumes, so a page left open overnight turns to the new day. */
    fun refreshToday() {
        val now = LocalDate.now()
        if (now != today.value) {
            val wasOnToday = selectedDate.value == today.value
            today.value = now
            if (wasOnToday) selectedDate.value = now
        }
    }

    fun previousDay() {
        if (reunionDay.value?.canGoBack == false) return
        selectedDate.value = selectedDate.value.minusDays(1)
    }

    fun nextDay() {
        if (selectedDate.value < today.value) selectedDate.value = selectedDate.value.plusDays(1)
    }

    fun backToToday() {
        selectedDate.value = today.value
    }

    fun setSpaceHomeEnabled(enabled: Boolean) {
        viewModelScope.launch { dataStoreManager.saveSpaceHomeEnabled(enabled) }
    }

    fun saveReply(item: ReunionItem, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || !item.isHighlight) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            reflectionDao.upsert(
                SpaceReflectionEntity(
                    id = UUID.randomUUID().toString(),
                    kind = SpaceReflectionEntity.KIND_REUNION_REPLY,
                    text = trimmed.take(MAX_REFLECTION_LENGTH),
                    noteSyncId = item.key,
                    bookId = item.bookId,
                    createdAt = now
                )
            )
        }
    }

    fun deleteReflection(id: String) {
        viewModelScope.launch { reflectionDao.softDelete(id, System.currentTimeMillis()) }
    }

    // ── 回忆卡: the back of a cover ──

    /**
     * What the memory card of [bookId] shows, live: reading days and time from the daily
     * reading records, the finish moment from the reading journal (when it was on), the
     * book's highlights and notes, and the words written about it in Space.
     */
    fun memoryCard(bookId: String): kotlinx.coroutines.flow.Flow<MemoryCardData> = combine(
        readingRepository.getBookDailyActivity(bookId),
        readingRepository.getActivityDurationByBookId(bookId),
        readingRepository.getNotesByBookId(bookId),
        journalDao.observeForBook(bookId),
        reflectionDao.observeActive().map { rows -> rows.filter { it.bookId == bookId } }
    ) { days, duration, notes, events, words ->
        val active = days.filter { it.totalDuration > 0L }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .sorted()
        val marks = notes.filterNot { it.isInkStroke }
        MemoryCardData(
            firstReadDate = active.firstOrNull(),
            lastReadDate = active.lastOrNull(),
            finishedAt = events.filter { it.type == com.huangder.lumibooks.data.local.entity.ReadingJournalEventEntity.TYPE_FINISHED }
                .maxOfOrNull { it.startedAt },
            totalMs = duration.totalDuration,
            readDays = active.size,
            lines = marks.filter { it.selectedText.isNotBlank() && !it.isGeneratedByHighlightRule }
                .map { MemoryLine(it.syncId.ifBlank { "note:${it.id}" }, it.selectedText.trim(), it.note.trim()) },
            highlightCount = marks.count { !it.isNoteEntry },
            noteCount = marks.count { it.isNoteEntry },
            words = words.sortedBy { it.createdAt }
        )
    }.flowOn(Dispatchers.Default)

    /** Keeps a line the reader wrote on the back of a book's cover. */
    fun saveBookWords(bookId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            reflectionDao.upsert(
                SpaceReflectionEntity(
                    id = UUID.randomUUID().toString(),
                    kind = SpaceReflectionEntity.KIND_BOOK_WORDS,
                    text = trimmed.take(MAX_REFLECTION_LENGTH),
                    bookId = bookId,
                    createdAt = now
                )
            )
        }
    }

    companion object {
        const val MAX_REFLECTION_LENGTH = 500
        private const val INITIAL_COVERS = 6
        const val FREE_IMPORT_LIMIT = 3
        private const val IMPORT_MAX_SIDE = 1024
        private const val IMPORT_DIR = "space_stickers_imported"
        private const val RECENT_STICKER_LIMIT = 24
        private const val KEY_RECENT_STICKERS = "recent_stickers"
        private const val KEY_WALL_PAPER = "wall_paper"
        private const val HISTORY_LIMIT = 50
        private const val KEY_WALL_TONE = "wall_tone"
        private const val KEY_LAST_OPEN = "last_open_at"
        private const val KEY_FIRST_VISIT_DONE = "first_visit_done"
        private const val KEY_SLOGAN_SLOT = "slogan_slot"
        private const val KEY_SLOGAN_RECENT = "slogan_recent"
        private const val KEY_WALL_SEEDED_AT = "wall_seeded_at"
        private const val KEY_WALL_LAYOUT = "wall_layout"
        private const val WALL_LAYOUT_VERSION = 2
    }
}
