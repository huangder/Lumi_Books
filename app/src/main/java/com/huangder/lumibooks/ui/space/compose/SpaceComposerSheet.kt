package com.huangder.lumibooks.ui.space.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.stickers.ImportedSticker
import com.huangder.lumibooks.ui.space.stickers.SpaceSticker
import com.huangder.lumibooks.ui.space.stickers.StickerPayload
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled

/** The four ways to add something to the handbook; each opens its own sheet. */
enum class ComposerMode { Sticker, Text, Note, Photo, Book }

/** An existing text or note being rewritten. [kind] is [SpaceWallItemEntity.TYPE_TEXT] or [SpaceWallItemEntity.TYPE_NOTE]. */
data class ComposerEdit(val id: String, val kind: String, val text: String, val styleJson: String)

/**
 * Shows the add sheet for [mode] (null hides it with its exit motion). The four sheets — 贴纸,
 * 文字, 便签, 图片 — are separate (no switching between them inside) but share one look through
 * [SpaceSheetScaffold]. Fills its parent, scrim included; handles back, scrim taps, dragging the
 * header down, and the navigation-bar and keyboard insets itself.
 *
 * When [editing] is non-null the text or note sheet (chosen by its kind) opens prefilled and its
 * button saves through [onSaveEdit]. Without [canImportPhoto] (OSS) the photo sheet and the
 * 我的 sticker tab are not offered. [importsLeft] is null when imports are unlimited.
 *
 * Text and note styleJson carry the measured footprint ("w", "h" in dp) plus font/colour/size/
 * align/paper/clip and, for text, an optional outline ("edge" "#RRGGBB", "edgeW" dp). Photos get
 * {"edge":"#RRGGBB","edgeW":dp}.
 */
@Composable
internal fun SpaceComposerSheet(
    mode: ComposerMode?,
    editing: ComposerEdit?,
    stickers: List<SpaceSticker>,
    unlocked: Boolean,
    recentIds: List<String>,
    imported: List<ImportedSticker>,
    canImportPhoto: Boolean,
    importsLeft: Int?,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onPickSticker: (StickerPayload) -> Unit,
    onLockedPick: (SpaceSticker) -> Unit,
    onDragOutStart: (StickerPayload, Offset, ImageBitmap?) -> Unit,
    onDragOut: (Offset) -> Unit,
    onDragOutEnd: (Offset) -> Unit,
    onAddText: (text: String, styleJson: String) -> Unit,
    onAddNote: (text: String, styleJson: String) -> Unit,
    onSaveEdit: (id: String, text: String, styleJson: String) -> Unit,
    onAddPhoto: (photo: android.graphics.Bitmap, ratio: String, cutout: Boolean, styleJson: String) -> Unit,
    onImportBlocked: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    books: List<com.huangder.lumibooks.domain.model.Book> = emptyList(),
    booksOnWall: Set<String> = emptySet(),
    onPickBook: (com.huangder.lumibooks.domain.model.Book) -> Unit = {}
) {
    val requested: ComposerMode? = when {
        mode == null -> null
        editing != null -> if (editing.kind == SpaceWallItemEntity.TYPE_NOTE) ComposerMode.Note else ComposerMode.Text
        mode == ComposerMode.Photo && !canImportPhoto -> null
        else -> mode
    }
    val requestedEdit = if (requested != null) editing else null

    // One "session" per opening: the sheet that is closing keeps its content while it slides out,
    // and reopening (even the same kind) starts afresh.
    val session = remember { ComposerSession() }
    if (requested != null &&
        (session.closed || requested != session.mode || requestedEdit?.id != session.edit?.id)
    ) {
        session.id++
        session.mode = requested
        session.edit = requestedEdit
    }
    session.closed = requested == null
    val shownMode = session.mode ?: return
    val shownEdit = session.edit
    val visible = requested == shownMode && requestedEdit?.id == shownEdit?.id

    val eInk = colors.eInk || LocalEInkMode.current
    val motion = LocalMotionEnabled.current && !eInk

    Box(modifier.fillMaxSize()) {
        key(session.id) {
            when (shownMode) {
                ComposerMode.Sticker -> ComposerStickerSheet(
                    visible = visible,
                    title = stringResource(R.string.space_sticker),
                    stickers = stickers,
                    unlocked = unlocked,
                    recentIds = recentIds,
                    imported = imported,
                    showMine = canImportPhoto,
                    colors = colors,
                    glass = glass,
                    motion = motion,
                    onPick = onPickSticker,
                    onLockedPick = onLockedPick,
                    onDragOutStart = onDragOutStart,
                    onDragOut = onDragOut,
                    onDragOutEnd = onDragOutEnd,
                    onDismiss = onDismiss
                )
                ComposerMode.Text, ComposerMode.Note -> {
                    val isNote = shownMode == ComposerMode.Note
                    ComposerTextSheet(
                        visible = visible,
                        isNote = isNote,
                        title = stringResource(
                            when {
                                shownEdit != null && isNote -> R.string.space_composer_title_edit_note
                                shownEdit != null -> R.string.space_composer_title_edit_text
                                isNote -> R.string.space_note
                                else -> R.string.space_text
                            }
                        ),
                        initialText = shownEdit?.text.orEmpty(),
                        initialStyleJson = shownEdit?.styleJson.orEmpty(),
                        editId = shownEdit?.id,
                        colors = colors,
                        glass = glass,
                        onAdd = if (isNote) onAddNote else onAddText,
                        onSave = onSaveEdit,
                        onDismiss = onDismiss
                    )
                }
                ComposerMode.Book -> ComposerBookSheet(
                    visible = visible,
                    books = books,
                    onWall = booksOnWall,
                    colors = colors,
                    glass = glass,
                    onPick = onPickBook,
                    onDismiss = onDismiss
                )
                ComposerMode.Photo -> ComposerPhotoSheet(
                    visible = visible,
                    title = stringResource(R.string.space_photo),
                    importsLeft = importsLeft,
                    colors = colors,
                    glass = glass,
                    onAdd = onAddPhoto,
                    onImportBlocked = onImportBlocked,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

/** Plain holder: read and written only during composition of [SpaceComposerSheet]. */
private class ComposerSession {
    var id = 0
    var mode: ComposerMode? = null
    var edit: ComposerEdit? = null
    var closed = true
}
