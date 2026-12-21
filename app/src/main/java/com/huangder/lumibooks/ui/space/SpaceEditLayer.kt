package com.huangder.lumibooks.ui.space

import com.huangder.lumibooks.ui.FeatureMark
import com.huangder.lumibooks.ui.NewFeature
import com.huangder.lumibooks.ui.discovery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.space.stickers.drawerLiftScale
import com.huangder.lumibooks.ui.space.stickers.DieCutSticker
import com.huangder.lumibooks.ui.space.stickers.StickerPayload
import com.huangder.lumibooks.ui.space.stickers.stickerAssetModel
import com.huangder.lumibooks.ui.space.wall.WallNoteSticker
import com.huangder.lumibooks.ui.space.wall.WallPlacement
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalMotionEnabled

/** A message with a way back, shown for a few seconds at the bottom of the handbook. */
internal data class SpaceUndo(val message: String, val token: Long, val undo: () -> Unit)

/**
 * The + button at the bottom corner of the handbook. Tapped, the plus turns into a cross and a
 * capsule of the available ways to add something slides out to its left.
 */
@Composable
internal fun SpaceAddBar(
    expanded: Boolean,
    canImportPhoto: Boolean,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onToggle: () -> Unit,
    onSticker: () -> Unit,
    onText: () -> Unit,
    onNote: () -> Unit,
    onPhoto: () -> Unit,
    modifier: Modifier = Modifier,
    onBook: () -> Unit = {}
) {
    val motion = com.huangder.lumibooks.ui.theme.LocalMotionEnabled.current && !colors.eInk
    val turn by androidx.compose.animation.core.animateFloatAsState(
        if (expanded) 45f else 0f,
        if (motion) spring(dampingRatio = 0.6f, stiffness = 500f) else tween(0),
        label = "plus"
    )
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            modifier = Modifier.weight(1f, fill = false),
            visible = expanded,
            enter = fadeIn(tween(140)) + androidx.compose.animation.expandHorizontally(
                if (motion) spring(dampingRatio = 0.8f, stiffness = 520f) else tween(0), expandFrom = Alignment.End
            ),
            exit = fadeOut(tween(110)) + androidx.compose.animation.shrinkHorizontally(
                if (motion) spring(dampingRatio = 1f, stiffness = 700f) else tween(0), shrinkTowards = Alignment.End
            )
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassSurface(colors, glass, RoundedCornerShape(50), Modifier.weight(1f, fill = false).heightIn(min = 56.dp)) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AddChoice(stringResource(R.string.space_sticker), colors, onSticker) {
                            if (colors.eInk) Icon(AppIcons.Image, null, tint = colors.ink, modifier = Modifier.size(20.dp))
                            else DieCutSticker(stickerAssetModel("space_stickers/free/doodles_02.webp"), Modifier.size(22.dp), edgeWidth = 1.5.dp, decodeSize = 96)
                        }
                        AddChoice(stringResource(R.string.space_book), colors, onBook) {
                            Icon(AppIcons.BookOpen, null, tint = colors.ink, modifier = Modifier.size(20.dp))
                        }
                        AddChoice(stringResource(R.string.space_text), colors, onText) {
                            Icon(AppIcons.TextT, null, tint = colors.ink, modifier = Modifier.size(20.dp))
                        }
                        AddChoice(stringResource(R.string.space_note), colors, onNote) {
                            Icon(AppIcons.PencilSimple, null, tint = colors.ink, modifier = Modifier.size(20.dp))
                        }
                        if (canImportPhoto) AddChoice(stringResource(R.string.space_photo), colors, onPhoto, NewFeature.SPACE_PHOTO) {
                            Icon(AppIcons.Image, null, tint = colors.ink, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                Spacer(Modifier.width(AppSpace.sm))
            }
        }
        GlassSurface(colors, glass, CircleShape, Modifier.size(56.dp), onClick = onToggle) {
            Icon(
                AppIcons.Plus, contentDescription = stringResource(if (expanded) R.string.space_close else R.string.space_add),
                tint = colors.ink, modifier = Modifier.size(26.dp).graphicsLayer { rotationZ = turn }
            )
        }
    }
}

@Composable
private fun AddChoice(label: String, colors: SpaceColors, onClick: () -> Unit, newFeature: NewFeature? = null,
    icon: @Composable () -> Unit) {
    val discovery = newFeature?.let { discovery() }
    Column(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button) {
                newFeature?.let { discovery?.read(it) }
                onClick()
            }
            .widthIn(min = 44.dp).heightIn(min = 44.dp)
            .padding(horizontal = AppSpace.sm, vertical = AppSpace.xs),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            icon()
            newFeature?.let { FeatureMark(it, Modifier.align(Alignment.TopEnd), dot = true) }
        }
        Text(label, color = colors.ink, fontSize = AppType.Caption2, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** A control floating over the wall: liquid glass in that theme, paper with a soft shadow elsewhere. */
@Composable
internal fun GlassSurface(
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier,
    onClick: (() -> Unit)? = null,
    fallback: Color = colors.panel,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit
) {
    if (glass != null) {
        com.huangder.lumibooks.ui.components.LiquidGlassSurface(
            shape = shape,
            fallbackColor = colors.panel,
            backdrop = glass,
            onClick = onClick,
            controlEdge = true,
            role = com.huangder.lumibooks.ui.theme.AppSurfaceRole.Control,
            modifier = modifier,
            content = content
        )
    } else {
        Box(
            modifier
                .then(if (colors.eInk) Modifier else Modifier.shadow(10.dp, shape, spotColor = Color.Black.copy(alpha = 0.2f)))
                .clip(shape)
                .background(fallback)
                .then(if (colors.eInk) Modifier.border(1.dp, colors.ink, shape) else Modifier)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

/** Actions for the selected item, or the paper and scatter controls when nothing is selected. */
@Composable
internal fun SpaceEditToolbar(
    visible: Boolean,
    selected: SpaceWallItemEntity?,
    colors: SpaceColors,
    onEdit: () -> Unit,
    onFront: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onScatter: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the paper picker; null hides the button (e-ink has one paper only). */
    onBackground: (() -> Unit)? = null,
    glass: com.kyant.backdrop.Backdrop? = null,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onBackward: () -> Unit = {},
    onLock: () -> Unit = {},
    onClip: () -> Unit = {}
) {
    val motion = LocalMotionEnabled.current && !colors.eInk
    AnimatedVisibility(
        visible = visible,
        enter = if (motion) fadeIn() + slideInVertically { it / 2 } else EnterTransition.None,
        exit = if (motion) fadeOut() + slideOutVertically { it / 2 } else ExitTransition.None,
        modifier = modifier
    ) {
        GlassSurface(colors, glass, RoundedCornerShape(50), Modifier) {
            val scroll = androidx.compose.runtime.key(selected?.id, selected?.locked) { rememberScrollState() }
            Row(
                Modifier.horizontalScroll(scroll).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HistoryButton(AppIcons.ArrowCounterClockwise, stringResource(R.string.space_undo_step), canUndo, colors, onUndo)
                HistoryButton(AppIcons.ArrowClockwise, stringResource(R.string.space_redo_step), canRedo, colors, onRedo)
                Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(20.dp).background(colors.cardInkSoft.copy(alpha = 0.25f)))
                if (selected == null) {
                    onBackground?.let { ToolbarButton(stringResource(R.string.space_background), colors, it) }
                    ToolbarButton(stringResource(R.string.space_scatter), colors, onScatter, accent = true)
                } else {
                    if (selected.locked) {
                        ToolbarButton(stringResource(R.string.space_unlock), colors, onLock, accent = true)
                    } else {
                        val editable = selected.type == SpaceWallItemEntity.TYPE_TEXT || selected.type == SpaceWallItemEntity.TYPE_NOTE
                        if (editable) ToolbarButton(stringResource(R.string.space_edit), colors, onEdit)
                        ToolbarButton(stringResource(R.string.space_front), colors, onFront)
                        ToolbarButton(stringResource(R.string.space_backward), colors, onBackward)
                        if (selected.clip != null) ToolbarButton(stringResource(R.string.space_change_clip), colors, onClip)
                        ToolbarButton(stringResource(R.string.space_lock), colors, onLock)
                        if (selected.type != SpaceWallItemEntity.TYPE_BOOK) ToolbarButton(stringResource(R.string.space_copy), colors, onCopy)
                        ToolbarButton(stringResource(R.string.space_delete), colors, onDelete, danger = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    colors: SpaceColors,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = label,
            tint = colors.cardInk.copy(alpha = if (enabled) 1f else 0.3f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ToolbarButton(label: String, colors: SpaceColors, onClick: () -> Unit, accent: Boolean = false, danger: Boolean = false) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .then(if (accent) Modifier.background(colors.accent) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).widthIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = AppSpace.sm),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = when {
            danger -> AppColors.Destructive
            accent -> Color.White
            else -> colors.cardInk
        },
            fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun SpaceUndoBar(undo: SpaceUndo?, colors: SpaceColors, onUndo: () -> Unit, modifier: Modifier = Modifier,
    glass: com.kyant.backdrop.Backdrop? = null
) {
    val motion = LocalMotionEnabled.current
    AnimatedVisibility(
        visible = undo != null,
        enter = when {
            colors.eInk -> EnterTransition.None
            motion -> fadeIn() + slideInVertically { it }
            else -> fadeIn(tween(100))
        },
        exit = when {
            colors.eInk -> ExitTransition.None
            motion -> fadeOut() + slideOutVertically { it }
            else -> fadeOut(tween(100))
        },
        modifier = modifier
    ) {
        // Retain the label through the exit animation, without retaining the action.
        val lastMessage = remember { mutableStateOf(undo?.message.orEmpty()) }
        if (undo != null) SideEffect { lastMessage.value = undo.message }
        val foreground = if (glass == null) colors.card else colors.cardInk
        GlassSurface(colors, glass, RoundedCornerShape(50), Modifier, fallback = colors.cardInk) {
            Row(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(start = 18.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    undo?.message ?: lastMessage.value, color = foreground, fontSize = AppType.BodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onUndo)
                        .heightIn(min = 44.dp).widthIn(min = 44.dp).padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(stringResource(R.string.space_undo), color = foreground, fontSize = AppType.BodySmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A note lifted off the wall and held up close enough to read. */
@Composable
internal fun SpaceNoteViewer(note: SpaceWallItemEntity?, colors: SpaceColors, glass: com.kyant.backdrop.Backdrop?, onEdit: () -> Unit, onClose: () -> Unit) {
    if (note != null) BackHandler(onBack = onClose)
    AnimatedVisibility(visible = note != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(160))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClose)
        )
    }
    AnimatedVisibility(
        visible = note != null,
        enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 420f), initialScale = 0.6f),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f),
        modifier = Modifier.fillMaxSize()
    ) {
        val item = remember(note?.id) { note } ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val (w, h) = WallPlacement.footprint(item.type, item.styleJson)
                Box(
                    Modifier
                        .size((w * 1.8f).dp, (h * 1.8f).dp)
                        .graphicsLayer { rotationZ = item.rotation * 0.3f },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(w.dp, h.dp).graphicsLayer { scaleX = 1.8f; scaleY = 1.8f }) {
                        WallNoteSticker(item, colors, Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(28.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ToolbarPill(stringResource(R.string.space_edit), colors, glass, onEdit)
                    ToolbarPill(stringResource(R.string.space_close), colors, glass, onClose)
                }
            }
        }
    }
}

@Composable
private fun ToolbarPill(label: String, colors: SpaceColors, glass: com.kyant.backdrop.Backdrop?, onClick: () -> Unit) {
    GlassSurface(colors, glass, RoundedCornerShape(50), Modifier.heightIn(min = 44.dp), onClick) {
        Text(label, color = colors.cardInk, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = AppSpace.md, vertical = AppSpace.sm))
    }
}

/**
 * The sticker travelling under the finger from the drawer to the wall: lifted, tilted a touch,
 * already at the size it will have once it lands.
 */
@Composable
internal fun StickerGhost(payload: StickerPayload?, position: () -> Offset, pixelsPerUnit: Float, colors: SpaceColors,
    preview: androidx.compose.ui.graphics.ImageBitmap?, bend: () -> Float) {
    payload ?: return
    val (model, wUnits, hUnits) = when (payload) {
        is StickerPayload.Catalog -> {
            val (w, h) = WallPlacement.stickerFootprint(payload.sticker.widthPx, payload.sticker.heightPx)
            Triple<Any, Float, Float>(stickerAssetModel(payload.sticker.assetPath), w, h)
        }
        is StickerPayload.Imported -> {
            val (w, h) = WallPlacement.stickerFootprint(payload.sticker.widthPx, payload.sticker.heightPx)
            Triple<Any, Float, Float>(payload.sticker.file, w * 1.25f, h * 1.25f)
        }
    }
    val motion = LocalMotionEnabled.current && !colors.eInk
    // Use exactly the wall's raster size and border. Zoom and lift only transform its layer.
    Box(
        Modifier.size(wUnits.coerceAtLeast(16f).dp, hUnits.coerceAtLeast(16f).dp)
            .graphicsLayer {
                val at = position()
                translationX = at.x - size.width / 2f
                translationY = at.y - size.height / 2f
                scaleX = pixelsPerUnit / density * if (motion) drawerLiftScale(bend()) else 1f
                scaleY = scaleX
            }
    ) {
        DieCutSticker(
            model = model,
            modifier = Modifier.fillMaxSize(),
            edgeColor = colors.stickerEdge,
            dim = if (colors.wallDark) 0.08f else 0f,
            preview = preview,
            decodeSize = if (payload is StickerPayload.Imported) 1024 else 512,
            shadowColor = if (colors.eInk) Color.Transparent else Color.Black.copy(alpha = .18f),
            photoVeil = if (payload is StickerPayload.Imported && !payload.sticker.id.startsWith("cut-")) colors.artworkVeil else null,
            edgeWidth = if (payload is StickerPayload.Imported) 5.dp else 3.dp,
            peelAmount = if (motion) bend else null,
            shadowOffset = 1.5.dp
        )
    }
}
