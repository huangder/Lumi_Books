package com.huangder.lumibooks.ui.space.wall

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** An item's footprint on the wall, axis-aligned, in wall units around its centre. */
data class WallBox(val cx: Float, val cy: Float, val w: Float, val h: Float) {
    val area: Float get() = w * h
    fun overlap(other: WallBox): Float {
        val ox = min(cx + w / 2, other.cx + other.w / 2) - max(cx - w / 2, other.cx - other.w / 2)
        val oy = min(cy + h / 2, other.cy + other.h / 2) - max(cy - h / 2, other.cy - other.h / 2)
        return if (ox <= 0f || oy <= 0f) 0f else ox * oy
    }
}

/** How a cover sits on the wall: never square, sometimes clipped. */
data class CoverPose(val rotation: Float, val scale: Float, val clip: String?, val clipOffset: Float)

object WallPlacement {
    const val COVER_WIDTH = 124f
    const val COVER_ASPECT = 0.70f
    val COVER_HEIGHT = COVER_WIDTH / COVER_ASPECT

    /** Largest share of a new item that may hide under (or over) any single neighbour. */
    const val MAX_OVERLAP = 0.08f

    /** Largest share of a new item covered by all neighbours together. */
    const val MAX_TOTAL_OVERLAP = 0.12f

    internal val CLIPS = listOf("binder", "pink", "mint", "paper", "bear", "washi_pink", "washi_blue", "kraft")

    /** Bundled clip art for each clip key; old rows saying "tape" get the pink washi strip. */
    fun clipAsset(key: String): String? = when (key) {
        "binder" -> "space_stickers/free/clips_01.webp"
        "pink" -> "space_stickers/free/clips_02.webp"
        "mint" -> "space_stickers/free/clips_03.webp"
        "paper" -> "space_stickers/free/clips_04.webp"
        "bear" -> "space_stickers/free/clips_05.webp"
        "washi_pink", "tape" -> "space_stickers/free/clips_10.webp"
        "washi_blue" -> "space_stickers/free/clips_11.webp"
        "kraft" -> "space_stickers/free/clips_12.webp"
        else -> null
    }

    fun isTapeClip(key: String): Boolean = key == "tape" || key.startsWith("washi") || key == "kraft"

    /** Longest side of a freshly placed sticker, in wall units. */
    const val STICKER_SIZE = 92f

    /** Sticker footprint for artwork of [widthPx]×[heightPx], longest side [STICKER_SIZE]. */
    fun stickerFootprint(widthPx: Int, heightPx: Int): Pair<Float, Float> {
        val m = max(widthPx, heightPx).coerceAtLeast(1).toFloat()
        return STICKER_SIZE * widthPx / m to STICKER_SIZE * heightPx / m
    }

    private val footprintCache = object : LinkedHashMap<String, Pair<Float, Float>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Float, Float>>?) = size > 256
    }

    /** Unscaled footprint of any wall item, in wall units: covers are fixed, the rest carry "w"/"h". */
    fun footprint(type: String, styleJson: String): Pair<Float, Float> {
        if (type == com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity.TYPE_BOOK || styleJson.isBlank()) {
            return COVER_WIDTH to COVER_HEIGHT
        }
        synchronized(footprintCache) { footprintCache[styleJson]?.let { return it } }
        val parsed = runCatching {
            val o = org.json.JSONObject(styleJson)
            o.optDouble("w", COVER_WIDTH.toDouble()).toFloat().coerceIn(16f, 800f) to
                o.optDouble("h", COVER_HEIGHT.toDouble()).toFloat().coerceIn(16f, 800f)
        }.getOrDefault(COVER_WIDTH to COVER_HEIGHT)
        synchronized(footprintCache) { footprintCache[styleJson] = parsed }
        return parsed
    }

    fun seedOf(id: String): Long = id.hashCode().toLong() * 2654435761L

    /** Stable per id: the same cover always tilts the same way. */
    fun coverPose(id: String): CoverPose {
        val r = Random(seedOf(id))
        val rotation = (r.nextFloat() * 2f - 1f) * 7f
        val scale = 0.92f + r.nextFloat() * 0.16f
        val clip = if (r.nextFloat() < 0.7f) CLIPS[r.nextInt(CLIPS.size)] else null
        val clipOffset = (r.nextFloat() * 2f - 1f) * 0.45f
        return CoverPose(rotation, scale, clip, clipOffset)
    }

    /**
     * Finds a spot near the existing cluster for an item of [w]×[h]. Rings grow outward from
     * the cluster centre with jittered angles; the first spot whose overlap with every
     * neighbour stays within [MAX_OVERLAP] wins, so the wall reads as a loose pile.
     */
    fun place(existing: List<WallBox>, w: Float, h: Float, seed: Long): Pair<Float, Float> {
        if (existing.isEmpty()) return 0f to 0f
        val r = Random(seed)
        val ax = existing.map { it.cx }.average().toFloat()
        val ay = existing.map { it.cy }.average().toFloat()
        val step = min(w, h) * 0.5f
        for (ring in 1..80) {
            val radius = ring * step
            val samples = 10 + ring * 2
            val start = r.nextFloat() * 2f * PI.toFloat()
            for (i in 0 until samples) {
                val angle = start + i * (2f * PI.toFloat() / samples) + (r.nextFloat() - 0.5f) * 0.4f
                val jitter = 1f + (r.nextFloat() - 0.5f) * 0.3f
                // Spread wider than tall: phones scroll the wall sideways less than people expect.
                val x = ax + cos(angle) * radius * jitter * 1.1f
                val y = ay + sin(angle) * radius * jitter
                val box = WallBox(x, y, w, h)
                var total = 0f
                val fits = existing.all {
                    val o = it.overlap(box)
                    total += o
                    o <= MAX_OVERLAP * min(box.area, it.area)
                }
                if (fits && total <= MAX_TOTAL_OVERLAP * box.area) return x to y
            }
        }
        val right = existing.maxOf { it.cx + it.w / 2 }
        return (right + w) to ay
    }

    /** Bounds of everything on the wall, for "fit all". */
    fun bounds(boxes: List<WallBox>): WallBox? {
        if (boxes.isEmpty()) return null
        val left = boxes.minOf { it.cx - it.w / 2 }
        val right = boxes.maxOf { it.cx + it.w / 2 }
        val top = boxes.minOf { it.cy - it.h / 2 }
        val bottom = boxes.maxOf { it.cy + it.h / 2 }
        return WallBox((left + right) / 2, (top + bottom) / 2, abs(right - left), abs(bottom - top))
    }
}
