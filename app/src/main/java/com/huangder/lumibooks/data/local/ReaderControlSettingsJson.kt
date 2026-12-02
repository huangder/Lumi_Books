package com.huangder.lumibooks.data.local

import com.huangder.lumibooks.domain.model.ReaderBar
import com.huangder.lumibooks.domain.model.ReaderBarLayout
import com.huangder.lumibooks.domain.model.ReaderControl
import com.huangder.lumibooks.domain.model.ReaderControlSettings
import com.huangder.lumibooks.domain.model.ReaderControlSize
import com.huangder.lumibooks.domain.model.ReaderControlSlot
import com.huangder.lumibooks.domain.model.ReaderKind
import com.huangder.lumibooks.domain.model.ReaderTapZones
import org.json.JSONArray
import org.json.JSONObject

/*
 * Persisted form of the reader menu customization (DataStore key "reader_control_settings").
 *
 * {
 *   "textTop":      [{"id": "s1", "control": "listen", "size": "1x1"}, ...],
 *   "textBottom":   [...],
 *   "rasterTop":    [...],
 *   "rasterBottom": [...],
 *   "tapZones":     ["previous_page", "none", "next_page", ...]   // 9 cells, absent = not customized
 * }
 */

private const val VERSION_FIELD = "v"

/** 2: the top bar holds the back button and the title; older layouts are replaced by defaults. */
private const val VERSION = 2
private const val TEXT_TOP_FIELD = "textTop"
private const val TEXT_BOTTOM_FIELD = "textBottom"
private const val RASTER_TOP_FIELD = "rasterTop"
private const val RASTER_BOTTOM_FIELD = "rasterBottom"
private const val TAP_ZONES_FIELD = "tapZones"
private const val ID_FIELD = "id"
private const val CONTROL_FIELD = "control"
private const val SIZE_FIELD = "size"

fun encodeReaderControlSettings(settings: ReaderControlSettings): String {
    val root = JSONObject()
        .put(VERSION_FIELD, VERSION)
        .put(TEXT_TOP_FIELD, encodeLayout(settings.textTop))
        .put(TEXT_BOTTOM_FIELD, encodeLayout(settings.textBottom))
        .put(RASTER_TOP_FIELD, encodeLayout(settings.rasterTop))
        .put(RASTER_BOTTOM_FIELD, encodeLayout(settings.rasterBottom))
    settings.tapZones?.let { zones ->
        root.put(TAP_ZONES_FIELD, JSONArray(zones.cells.map(ReaderControl::storageKey)))
    }
    return root.toString()
}

/** Never throws: missing, empty or unreadable data yields the default for that part. */
fun decodeReaderControlSettings(raw: String?): ReaderControlSettings {
    if (raw.isNullOrBlank()) return ReaderControlSettings()
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return ReaderControlSettings()
    if (root.optInt(VERSION_FIELD, 1) < VERSION) return ReaderControlSettings()
    return ReaderControlSettings(
        textTop = decodeLayout(root, TEXT_TOP_FIELD, ReaderBar.TOP, ReaderKind.TEXT),
        textBottom = decodeLayout(root, TEXT_BOTTOM_FIELD, ReaderBar.BOTTOM, ReaderKind.TEXT),
        rasterTop = decodeLayout(root, RASTER_TOP_FIELD, ReaderBar.TOP, ReaderKind.RASTER),
        rasterBottom = decodeLayout(root, RASTER_BOTTOM_FIELD, ReaderBar.BOTTOM, ReaderKind.RASTER),
        tapZones = root.optJSONArray(TAP_ZONES_FIELD)?.let(::decodeTapZones)
    )
}

private fun encodeLayout(layout: ReaderBarLayout): JSONArray = JSONArray(
    layout.slots.map { slot ->
        JSONObject()
            .put(ID_FIELD, slot.id)
            .put(CONTROL_FIELD, slot.control.storageKey)
            .put(SIZE_FIELD, slot.size.storageKey)
    }
)

/** Slots with an unknown control are skipped; an unknown size becomes 1x1; the model repairs ids and required slots. */
private fun decodeLayout(root: JSONObject, field: String, bar: ReaderBar, kind: ReaderKind): ReaderBarLayout {
    val array = root.optJSONArray(field) ?: return ReaderBarLayout.default(bar, kind)
    val slots = (0 until array.length()).mapNotNull { index ->
        val item = array.optJSONObject(index) ?: return@mapNotNull null
        val control = ReaderControl.fromStorageKey(item.optString(CONTROL_FIELD)) ?: return@mapNotNull null
        ReaderControlSlot(
            id = item.optString(ID_FIELD),
            control = control,
            size = ReaderControlSize.fromStorageKey(item.optString(SIZE_FIELD)) ?: ReaderControlSize.SMALL
        )
    }
    return ReaderBarLayout.create(bar, kind, slots)
}

private fun decodeTapZones(array: JSONArray): ReaderTapZones = ReaderTapZones.create(
    (0 until array.length()).map { index ->
        (array.opt(index) as? String)?.let(ReaderControl::fromStorageKey)
    }
)
