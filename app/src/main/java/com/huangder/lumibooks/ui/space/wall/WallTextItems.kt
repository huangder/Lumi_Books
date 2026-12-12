package com.huangder.lumibooks.ui.space.wall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import com.huangder.lumibooks.ui.space.SpaceColors
import org.json.JSONObject
import kotlin.math.floor
import kotlin.random.Random

/** Parsed styleJson of a text or note item. Unknown or missing keys fall back to defaults. */
internal data class WallTextStyle(
    val w: Float = 0f,
    val h: Float = 0f,
    val font: String = SPACE_DEFAULT_FONT,
    val color: String = "ink",
    val size: Float = 24f,
    val align: String = "center",
    val paper: String = "cream",
    val clip: Boolean = false,
    /** Outline colour of a text sticker as "#RRGGBB"; null keeps the die-cut edge of the theme. */
    val edge: String? = null,
    /** Outline width of a text sticker in dp; null keeps [WallTextOutline]. */
    val edgeW: Float? = null
)

/** Widest outline a text sticker may carry; [WallTextPad] leaves room for half of it on each side. */
internal const val WALL_TEXT_MAX_EDGE = 8f

internal val WallTextColorKeys = listOf("ink", "orange", "red", "blue", "green", "brown", "pink", "white")
internal val WallPaperKeys = listOf("cream", "pink", "mint", "sky", "kraft", "grid")

internal fun parseWallStyle(json: String): WallTextStyle {
    val d = WallTextStyle()
    if (json.isBlank()) return d
    val o = runCatching { JSONObject(json) }.getOrNull() ?: return d
    return WallTextStyle(
        w = o.optDouble("w", d.w.toDouble()).toFloat(),
        h = o.optDouble("h", d.h.toDouble()).toFloat(),
        font = o.optString("font", d.font).ifBlank { d.font },
        color = o.optString("color", d.color),
        size = o.optDouble("size", d.size.toDouble()).toFloat().coerceIn(16f, 48f),
        align = o.optString("align", d.align).let { if (it == "start" || it == "end") it else "center" },
        paper = o.optString("paper", d.paper),
        clip = o.optBoolean("clip", d.clip),
        edge = o.optString("edge", "").takeIf { parseHexColor(it) != null },
        edgeW = if (o.has("edgeW")) o.optDouble("edgeW", Double.NaN).toFloat().takeIf { !it.isNaN() }?.coerceIn(0f, WALL_TEXT_MAX_EDGE) else null
    )
}

/** "#RRGGBB" or "#AARRGGBB" → colour; anything else → null. */
internal fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    return runCatching { Color(android.graphics.Color.parseColor(hex.trim())) }.getOrNull()
}

/** "#RRGGBB" for an opaque colour. */
internal fun Color.toHexRgb(): String {
    val argb = android.graphics.Color.argb(
        (alpha * 255f).toInt(), (red * 255f).toInt(), (green * 255f).toInt(), (blue * 255f).toInt()
    )
    return String.format(java.util.Locale.ROOT, "#%06X", argb and 0xFFFFFF)
}

internal fun WallTextStyle.toJson(): String = JSONObject().apply {
    put("w", w.toDouble())
    put("h", h.toDouble())
    put("font", font)
    put("color", color)
    put("size", size.toDouble())
    put("align", align)
    put("paper", paper)
    put("clip", clip)
    edge?.let { put("edge", it) }
    edgeW?.let { put("edgeW", it.toDouble()) }
}.toString()

// ───────────── Text sticker ─────────────

/** Space between the footprint and the glyphs so the die-cut outline is not clipped. */
internal val WallTextPad = 8.dp
internal val WallTextOutline = 7.dp
internal val WallTextMaxWidth = 260.dp

private val InkText = Color(0xFF1E1B18)

/** Text colour: a palette key (see [WallTextColorKeys]) or a custom "#RRGGBB". */
internal fun wallTextPaletteColor(key: String, colors: SpaceColors): Color {
    parseHexColor(key.takeIf { it.startsWith("#") })?.let { custom ->
        if (colors.eInk) return if (custom.luminance() > 0.5f) Color.White else Color.Black
        return custom
    }
    if (colors.eInk) return if (key == "white") Color.White else Color.Black
    val base = when (key) {
        "orange" -> Color(0xFFFF4F12)
        "red" -> Color(0xFFD7263D)
        "blue" -> Color(0xFF2F6FDB)
        "green" -> Color(0xFF2E9E5B)
        "brown" -> Color(0xFF7A4B2A)
        "pink" -> Color(0xFFE8749A)
        "white" -> Color.White
        else -> return InkText
    }
    return if (colors.wallDark && key != "white") lerp(base, Color.White, 0.14f) else base
}

/** Outline colour: the die-cut edge, except white text which needs a dark edge to be seen. */
internal fun wallTextEdgeColor(key: String, colors: SpaceColors): Color = when {
    key == "white" || isLightCustomTextColor(key) -> if (colors.eInk) Color.Black else Color(0xFF3A3530)
    else -> colors.stickerEdge
}

/** A custom text colour pale enough that the default white edge would swallow it. */
internal fun isLightCustomTextColor(key: String): Boolean =
    key.startsWith("#") && (parseHexColor(key)?.luminance() ?: 0f) > 0.8f

/**
 * Outline colour of [style]: the chosen "edge" if any, else [wallTextEdgeColor]. A white edge
 * follows the theme's die-cut edge (warm grey at night); e-ink keeps only black or white.
 */
internal fun wallTextEdgeColor(style: WallTextStyle, colors: SpaceColors): Color =
    wallEdgeColor(style.edge, colors) ?: wallTextEdgeColor(style.color, colors)

/**
 * Theme-resolved colour of a stored "edge" ("#RRGGBB") on text or photo stickers; null when the
 * value is missing or malformed. White follows the theme's die-cut edge (warm grey at night) and
 * e-ink keeps only black or white.
 */
internal fun wallEdgeColor(hex: String?, colors: SpaceColors): Color? {
    val chosen = parseHexColor(hex) ?: return null
    if (colors.eInk) return if (chosen.luminance() > 0.5f) Color.White else Color.Black
    if (chosen.red >= 0.99f && chosen.green >= 0.99f && chosen.blue >= 0.99f) return colors.stickerEdge
    return if (colors.wallDark) lerp(chosen, Color.Black, 0.08f) else chosen
}

/** Outline width of [style]. */
internal fun wallTextEdgeWidth(style: WallTextStyle): Dp =
    (style.edgeW ?: WallTextOutline.value).coerceIn(0f, WALL_TEXT_MAX_EDGE).dp

internal fun wallTextLineHeight(sizeSp: Float): TextUnit = (sizeSp * 1.25f).sp

internal fun wallTextStyleOf(style: WallTextStyle, family: androidx.compose.ui.text.font.FontFamily, colors: SpaceColors): TextStyle =
    TextStyle(
        color = wallTextPaletteColor(style.color, colors),
        fontSize = style.size.sp,
        fontFamily = family,
        lineHeight = wallTextLineHeight(style.size),
        textAlign = when (style.align) {
            "start" -> TextAlign.Start
            "end" -> TextAlign.End
            else -> TextAlign.Center
        }
    )

@Composable
internal fun WallTextSticker(item: SpaceWallItemEntity, colors: SpaceColors, modifier: Modifier = Modifier) {
    val style = remember(item.styleJson) { parseWallStyle(item.styleJson) }
    WallTextStickerContent(item.text.orEmpty(), style, colors, modifier)
}

/** A text sticker drawn from its text and style (also used by live previews). */
@Composable
internal fun WallTextStickerContent(
    text: String,
    style: WallTextStyle,
    colors: SpaceColors,
    modifier: Modifier = Modifier,
    textAlpha: Float = 1f
) {
    val family = spaceFontFamily(style.font)
    val fill = wallTextStyleOf(style, family, colors)
    val outlinePx = with(LocalDensity.current) { wallTextEdgeWidth(style).toPx() }
    val stroke = if (outlinePx > 0f) {
        fill.copy(
            color = wallTextEdgeColor(style, colors),
            drawStyle = Stroke(width = outlinePx, join = StrokeJoin.Round)
        )
    } else null
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxWidth().padding(WallTextPad).then(if (textAlpha < 1f) Modifier.alpha(textAlpha) else Modifier)) {
            if (stroke != null) Text(text, style = stroke, modifier = Modifier.fillMaxWidth())
            Text(text, style = fill, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * Footprint (w, h) in dp of a text or note sticker as it will sit on the wall. Text keeps
 * [WallTextPad] on every side, which always covers half of the outline (at most [WALL_TEXT_MAX_EDGE]).
 */
internal fun measureWallTextFootprint(
    isNote: Boolean,
    text: String,
    style: WallTextStyle,
    family: androidx.compose.ui.text.font.FontFamily,
    colors: SpaceColors,
    density: Density,
    measurer: androidx.compose.ui.text.TextMeasurer
): Pair<Float, Float> = with(density) {
    if (isNote) {
        val textStyle = wallNoteTextStyle(family, density)
        val areaW = (WallNoteMetrics.width - WallNoteMetrics.side * 2).roundToPx()
        val r = measurer.measure(text.ifEmpty { " " }, textStyle, constraints = androidx.compose.ui.unit.Constraints(maxWidth = areaW))
        val h = (r.size.height.toDp() + WallNoteMetrics.top + WallNoteMetrics.bottom)
            .coerceIn(WallNoteMetrics.minHeight, WallNoteMetrics.maxHeight)
        WallNoteMetrics.width.value to h.value
    } else {
        val fill = wallTextStyleOf(style, family, colors)
        val maxW = (WallTextMaxWidth - WallTextPad * 2).roundToPx()
        val r = measurer.measure(text.ifEmpty { "  " }, fill, constraints = androidx.compose.ui.unit.Constraints(maxWidth = maxW))
        val pad = maxOf(WallTextPad, wallTextEdgeWidth(style) / 2)
        // A little slack so the live text never wraps earlier than the measurement did.
        val w = (r.size.width.toDp() + pad * 2 + 3.dp).coerceAtLeast(56.dp).coerceAtMost(WallTextMaxWidth + 3.dp)
        val h = r.size.height.toDp() + pad * 2
        kotlin.math.ceil(w.value) to kotlin.math.ceil(h.value)
    }
}

// ───────────── Note sticker ─────────────

internal object WallNoteMetrics {
    val width = 150.dp
    val minHeight = 150.dp
    val maxHeight = 240.dp
    val top = 24.dp
    val bottom = 14.dp
    val side = 14.dp
    val line = 22.dp
    val fontSize = 15.sp
}

private val NoteInk = Color(0xFF2B2622)

internal fun wallPaperColor(key: String, colors: SpaceColors): Color {
    val base = when (key) {
        "pink" -> Color(0xFFFFD6DF)
        "mint" -> Color(0xFFCDEBD8)
        "sky" -> Color(0xFFCFE3F5)
        "kraft" -> Color(0xFFD9B88A)
        "grid" -> Color(0xFFFBFAF4)
        else -> Color(0xFFFFF0C4)
    }
    if (colors.eInk) return Color.White
    return if (colors.wallDark) Color(base.red * 0.92f, base.green * 0.92f, base.blue * 0.92f, 1f) else base
}

internal fun wallNoteTextStyle(family: androidx.compose.ui.text.font.FontFamily, density: Density): TextStyle =
    TextStyle(
        color = NoteInk,
        fontSize = WallNoteMetrics.fontSize,
        fontFamily = family,
        lineHeight = with(density) { WallNoteMetrics.line.toSp() },
        textAlign = TextAlign.Start
    )

/** Paper outline with a torn, zigzag top edge; the tear is stable for a given [seed]. */
private class NoteShape(private val seed: Int) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val amp = with(density) { 4.dp.toPx() }
        val step = with(density) { 8.dp.toPx() }
        val rnd = Random(seed)
        val path = Path()
        path.moveTo(0f, amp)
        var x = 0f
        var up = false
        while (x < size.width) {
            x = (x + step * (0.75f + rnd.nextFloat() * 0.5f)).coerceAtMost(size.width)
            val y = if (x >= size.width) amp * 0.6f else if (up) amp * (0.1f + rnd.nextFloat() * 0.3f) else amp * (0.8f + rnd.nextFloat() * 0.2f)
            path.lineTo(x, y)
            up = !up
        }
        val r = with(density) { 3.dp.toPx() }
        path.lineTo(size.width, size.height - r)
        path.quadraticBezierTo(size.width, size.height, size.width - r, size.height)
        path.lineTo(r, size.height)
        path.quadraticBezierTo(0f, size.height, 0f, size.height - r)
        path.close()
        return Outline.Generic(path)
    }
}

/**
 * Note paper: torn top, shadow, paper colour, ruled lines or grid, optional paperclip.
 * [content] is laid out inside the padded writing area.
 */
@Composable
internal fun NotePaper(
    paper: String,
    clip: Boolean,
    seed: String,
    colors: SpaceColors,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = remember(seed) { NoteShape(seed.hashCode()) }
    val paperColor = wallPaperColor(paper, colors)
    val lineColor = if (colors.eInk) Color(0xFF888888) else Color(0xFF6B5E4F).copy(alpha = 0.16f)
    val gridColor = if (colors.eInk) Color(0xFFBBBBBB) else Color(0xFF4F7A9E).copy(alpha = 0.20f)
    Box(
        modifier
            .then(
                if (colors.eInk) Modifier else Modifier.shadow(
                    elevation = 5.dp, shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.32f)
                )
            )
            .background(paperColor, shape)
            .drawBehind {
                val top = WallNoteMetrics.top.toPx()
                val line = WallNoteMetrics.line.toPx()
                val side = WallNoteMetrics.side.toPx()
                val sw = (density * 0.8f).coerceAtLeast(1f)
                if (paper == "cream" || paper == "sky") {
                    var y = top + line - 3.dp.toPx()
                    while (y < size.height - 6.dp.toPx()) {
                        drawLine(lineColor, Offset(side * 0.6f, y), Offset(size.width - side * 0.6f, y), sw)
                        y += line
                    }
                } else if (paper == "grid") {
                    val cell = 14.dp.toPx()
                    var x = side * 0.6f
                    while (x <= size.width - side * 0.6f + 1f) {
                        drawLine(gridColor, Offset(x, top - 4.dp.toPx()), Offset(x, size.height - 8.dp.toPx()), sw)
                        x += cell
                    }
                    var y = top - 4.dp.toPx()
                    while (y <= size.height - 8.dp.toPx()) {
                        drawLine(gridColor, Offset(side * 0.6f, y), Offset(size.width - side * 0.6f, y), sw)
                        y += cell
                    }
                }
            }
            .drawWithContent {
                drawContent()
                if (clip) drawPaperclip(colors)
            }
            .padding(
                start = WallNoteMetrics.side, end = WallNoteMetrics.side,
                top = WallNoteMetrics.top, bottom = WallNoteMetrics.bottom
            ),
        content = content
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPaperclip(colors: SpaceColors) {
    val metal = when {
        colors.eInk -> Color.Black
        colors.wallDark -> Color(0xFFB59A45)
        else -> Color(0xFFC9A94B)
    }
    val w = 16.dp.toPx()
    val h = 38.dp.toPx()
    val left = size.width * 0.68f
    val top = -12.dp.toPx()
    val s = Stroke(w * 0.14f, cap = StrokeCap.Round)
    drawRoundRect(metal, Offset(left, top), Size(w, h), androidx.compose.ui.geometry.CornerRadius(w / 2), style = s)
    drawRoundRect(
        metal, Offset(left + w * 0.25f, top + h * 0.2f), Size(w * 0.5f, h * 0.62f),
        androidx.compose.ui.geometry.CornerRadius(w / 4), style = s
    )
}

@Composable
internal fun WallNoteSticker(item: SpaceWallItemEntity, colors: SpaceColors, modifier: Modifier = Modifier) {
    val style = remember(item.styleJson) { parseWallStyle(item.styleJson) }
    WallNoteStickerContent(item.text.orEmpty(), style, item.id, colors, modifier)
}

/** A note drawn from its text and style; [seed] keeps the torn edge stable (also used by previews). */
@Composable
internal fun WallNoteStickerContent(
    text: String,
    style: WallTextStyle,
    seed: String,
    colors: SpaceColors,
    modifier: Modifier = Modifier,
    textAlpha: Float = 1f
) {
    val family = spaceFontFamily(style.font)
    val density = LocalDensity.current
    val textStyle = remember(family, density) { wallNoteTextStyle(family, density) }
    NotePaper(style.paper, style.clip, seed, colors, modifier.fillMaxSize()) {
        // Fit whole lines into the writing area; the rest is cut with an ellipsis.
        val areaHeight = style.h.takeIf { it > 0f }?.dp ?: WallNoteMetrics.minHeight
        val usable = areaHeight - WallNoteMetrics.top - WallNoteMetrics.bottom
        val lines = floor(usable / WallNoteMetrics.line).toInt().coerceAtLeast(1)
        Text(
            text, style = if (textAlpha < 1f) textStyle.copy(color = textStyle.color.copy(alpha = textAlpha)) else textStyle,
            maxLines = lines, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxSize()
        )
    }
}

