package com.huangder.lumibooks.ui.reader

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.LayoutDirection

// Equal black/white contrast occurs at sqrt(0.05 * 1.05) - 0.05.
internal fun readerOnFill(fill: Color): Color =
    if (fill.luminance() > 0.17913f) Color.Black else Color.White

internal fun readerFillBounds(size: Size, fraction: Float, vertical: Boolean, rtl: Boolean): Rect {
    val f = fraction.coerceIn(0f, 1f)
    val width = if (vertical) size.width else size.width * f
    val left = if (!vertical && rtl) size.width - width else 0f
    val top = if (vertical) size.height * (1f - f) else 0f
    return Rect(left, top, left + width, size.height)
}

// Isolate the glyphs from the capsule. Recolor only their covered pixels, then paint
// the same outline behind them so even a partially covered icon stays legible.
internal fun Modifier.readerProgressFill(
    fill: Color,
    vertical: Boolean = false,
    shape: Shape = RectangleShape,
    fraction: () -> Float
): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val bounds = readerFillBounds(size, fraction(), vertical, layoutDirection == LayoutDirection.Rtl)
        if (!bounds.isEmpty) {
            val outline = shape.createOutline(bounds.size, layoutDirection, this)
            translate(bounds.left, bounds.top) {
                drawOutline(outline, readerOnFill(fill), blendMode = BlendMode.SrcAtop)
                drawOutline(outline, fill, blendMode = BlendMode.DstOver)
            }
        }
    }
