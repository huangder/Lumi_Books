package com.huangder.lumibooks.ui.space.stickers

import android.content.Context
import org.json.JSONObject
import java.io.File

/** A bundled sticker described by `space_stickers/free.json` or `space_stickers/premium.json`. */
data class SpaceSticker(
    val id: String,
    val category: String,
    val assetPath: String,
    val widthPx: Int,
    val heightPx: Int,
    val premium: Boolean
)

/** A sticker the reader cut out of one of their own pictures. */
data class ImportedSticker(val id: String, val file: File, val widthPx: Int, val heightPx: Int)

/** What a pick or a drag out of the sticker drawer carries. */
sealed interface StickerPayload {
    data class Catalog(val sticker: SpaceSticker) : StickerPayload
    data class Imported(val sticker: ImportedSticker) : StickerPayload
}

object SpaceStickerCatalog {
    val CATEGORIES = listOf(
        "clips", "plants", "flowers", "animals", "stationery",
        "reading", "food", "weather", "doodles", "labels"
    )

    private const val FREE_INDEX = "space_stickers/free.json"
    // Only shipped with official builds; absent in OSS.
    private const val PREMIUM_INDEX = "space_stickers/premium.json"

    @Volatile
    private var cached: List<SpaceSticker>? = null

    @Volatile
    private var byIdCache: Map<String, SpaceSticker> = emptyMap()

    /** Blocking IO; call off the main thread. Cached after first load. Free first, then premium, each sorted by category order then id. */
    fun load(context: Context): List<SpaceSticker> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val app = context.applicationContext ?: context
            val list = sorted(readIndex(app, FREE_INDEX, premium = false)) +
                sorted(readIndex(app, PREMIUM_INDEX, premium = true))
            // A premium entry never overrides a free one with the same id.
            val map = LinkedHashMap<String, SpaceSticker>(list.size)
            list.forEach { map.putIfAbsent(it.id, it) }
            val result = map.values.toList()
            byIdCache = map
            cached = result
            return result
        }
    }

    fun byId(context: Context, id: String): SpaceSticker? {
        if (cached == null) load(context)
        return byIdCache[id]
    }

    private fun sorted(list: List<SpaceSticker>): List<SpaceSticker> =
        list.sortedWith(compareBy<SpaceSticker>({ categoryOrder(it.category) }, { it.id }))

    private fun categoryOrder(category: String): Int =
        CATEGORIES.indexOf(category).let { if (it < 0) CATEGORIES.size else it }

    private fun readIndex(context: Context, path: String, premium: Boolean): List<SpaceSticker> {
        val text = runCatching {
            context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONObject(text).optJSONArray("stickers") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val file = o.optString("file")
                    if (id.isBlank() || file.isBlank()) continue
                    add(
                        SpaceSticker(
                            id = id,
                            category = o.optString("category"),
                            assetPath = file,
                            widthPx = o.optInt("w"),
                            heightPx = o.optInt("h"),
                            premium = premium
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
