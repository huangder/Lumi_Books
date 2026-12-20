package com.huangder.lumibooks.ui.space.wall

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.stickers.StickerPeelMesh
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException

/** Capture only the active note or cover, including any protruding clip. */
@Composable
internal fun paperPeelModifier(
    item: SpaceWallItemEntity, book: Book?, colors: SpaceColors,
    direction: Offset, amount: () -> Float
): Modifier {
    val layer = rememberGraphicsLayer()
    val mesh = remember { StickerPeelMesh() }
    // Room brings a drop to the front while the peel is settling. Position, rotation,
    // scale, z and timestamps don't change the pixels captured inside this layer.
    val recorded = remember(
        item.id, item.text, item.styleJson, item.clip, item.clipOffset,
        book?.coverPath, book?.title, book?.readingProgress, colors,
        androidx.compose.ui.platform.LocalDensity.current
    ) { CompletableDeferred<Unit>() }
    var image by remember(recorded) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(recorded) {
        recorded.await()
        try {
            image = layer.toImageBitmap()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Keep the live paper visible on devices without layer readback.
        }
    }
    return Modifier.drawWithContent {
        val pad = 24.dp.roundToPx()
        val w = size.width.toInt() + pad * 2
        val h = size.height.toInt() + pad * 2
        val bitmap = image
        val fraction = amount().coerceIn(0f, 1f)
        if (bitmap == null && !recorded.isCompleted) {
            layer.record(size = IntSize(w, h)) {
                translate(pad.toFloat(), pad.toFloat()) { this@drawWithContent.drawContent() }
            }
            translate(-pad.toFloat(), -pad.toFloat()) { drawLayer(layer) }
            recorded.complete(Unit)
        } else if (bitmap != null && fraction > .001f) {
            translate(-pad.toFloat(), -pad.toFloat()) {
                mesh.draw(drawContext.canvas.nativeCanvas, bitmap.asAndroidBitmap(), w.toFloat(), h.toFloat(), direction, fraction)
            }
        } else drawContent()
    }
}
