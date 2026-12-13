package com.huangder.lumibooks.ui.space.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionButton
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import com.huangder.lumibooks.ui.components.LumiSegmentedControl
import com.huangder.lumibooks.ui.components.LumiSwitchRow
import com.huangder.lumibooks.ui.components.LumiTextField
import com.huangder.lumibooks.ui.reader.TextColorSwatch
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.wall.WALL_TEXT_MAX_EDGE
import com.huangder.lumibooks.ui.space.wall.WallNoteStickerContent
import com.huangder.lumibooks.ui.space.wall.WallPaperKeys
import com.huangder.lumibooks.ui.space.wall.WallTextColorKeys
import com.huangder.lumibooks.ui.space.wall.WallTextOutline
import com.huangder.lumibooks.ui.space.wall.WallTextStickerContent
import com.huangder.lumibooks.ui.space.wall.WallTextStyle
import com.huangder.lumibooks.ui.space.wall.isLightCustomTextColor
import com.huangder.lumibooks.ui.space.wall.measureWallTextFootprint
import com.huangder.lumibooks.ui.space.wall.parseWallStyle
import com.huangder.lumibooks.ui.space.wall.rememberSpaceFontOptions
import com.huangder.lumibooks.ui.space.wall.toJson
import com.huangder.lumibooks.ui.space.wall.wallPaperColor
import com.huangder.lumibooks.ui.space.wall.wallTextPaletteColor
import com.huangder.lumibooks.ui.theme.AppSpace
import kotlinx.coroutines.delay
import kotlin.math.min
import kotlin.math.roundToInt

private val TextPreviewHeight = 150.dp
private val NotePreviewHeight = 176.dp

/** Outline colours offered for text and photo stickers ("#RRGGBB" → label resource). */
internal val ComposerEdgeColors = listOf(
    "#FFFFFF" to R.string.space_composer_color_white,
    "#3A3A3A" to R.string.space_composer_color_dark,
    "#FF4F12" to R.string.space_composer_color_orange,
    "#F6E3A1" to R.string.space_composer_color_yellow,
    "#D8EBDC" to R.string.space_composer_color_mint,
    "#DCE7F3" to R.string.space_composer_color_sky,
    "#E6E1F0" to R.string.space_composer_color_lavender
)

internal const val DARK_EDGE = "#3A3A3A"
internal const val WHITE_EDGE = "#FFFFFF"
private const val DEFAULT_TEXT_HEX = "#1E1B18"

@Composable
internal fun composerEdgeSwatches(): List<ComposerSwatch> = ComposerEdgeColors.map { (hex, label) ->
    ComposerSwatch(hex, Color(android.graphics.Color.parseColor(hex)), stringResource(label))
}

/**
 * The text and the note sheets: a live preview on a piece of the wall, the input, and the
 * options of that kind. [editId] non-null rewrites an existing item ([onSave]); otherwise [onAdd].
 */
@Composable
internal fun ComposerTextSheet(
    visible: Boolean,
    isNote: Boolean,
    title: String,
    initialText: String,
    initialStyleJson: String,
    editId: String?,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onAdd: (text: String, styleJson: String) -> Unit,
    onSave: (id: String, text: String, styleJson: String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialText) }
    var style by remember { mutableStateOf(parseWallStyle(initialStyleJson)) }
    val fonts = rememberSpaceFontOptions()
    val family = fonts.firstOrNull { it.key == style.font }?.family ?: com.huangder.lumibooks.ui.theme.KaiTi
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val text = value.trim()
    val canSubmit = text.isNotBlank()
    val hint = stringResource(if (isNote) R.string.space_text_hint_note else R.string.space_text_hint_text)
    val shown = text.ifBlank { hint }

    // Footprint as it will sit on the wall, and the one of what the preview currently shows.
    val footprint = remember(text, style, family, density, isNote, colors) {
        measureWallTextFootprint(isNote, text, style, family, colors, density, measurer)
    }
    val previewFootprint = remember(shown, style, family, density, isNote, colors) {
        measureWallTextFootprint(isNote, shown, style, family, colors, density, measurer)
    }

    LaunchedEffect(visible) { if (!visible) keyboard?.hide() }

    val submit = {
        if (canSubmit) {
            val json = style.copy(w = footprint.first, h = footprint.second).toJson()
            keyboard?.hide()
            if (editId != null) onSave(editId, text, json) else onAdd(text, json)
        }
    }

    SpaceSheetScaffold(
        visible = visible,
        title = title,
        colors = colors,
        glass = glass,
        onDismiss = onDismiss,
        bottomBar = {
            AppDialogActionButton(
                AppDialogAction(
                    text = stringResource(if (editId != null) R.string.space_composer_save else R.string.space_composer_place),
                    onClick = submit,
                    role = AppDialogActionRole.Primary,
                    enabled = canSubmit
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    ) {
        // Focus the field once the sheet is on screen, so typing can start at once.
        LaunchedEffect(Unit) {
            delay(220)
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
        // Keep options reachable even with the keyboard open in a short window.
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            ComposerPreviewFrame(
                colors = colors,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ComposerSidePad)
                    .height(if (isNote) NotePreviewHeight else TextPreviewHeight)
            ) {
                PreviewSticker(
                    isNote = isNote,
                    text = shown,
                    placeholder = text.isBlank(),
                    style = style.copy(w = previewFootprint.first, h = previewFootprint.second),
                    colors = colors
                )
            }
            Spacer(Modifier.height(AppSpace.md - 4.dp))
            LumiTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text(hint) },
                maxLines = if (isNote) 5 else 3,
                modifier = Modifier.padding(horizontal = ComposerSidePad).focusRequester(focus)
            )
            Column(Modifier.fillMaxWidth().padding(bottom = AppSpace.sm)) {
                if (isNote) {
                    NoteOptions(style, colors) { style = it }
                } else {
                    TextOptions(style, colors) { style = it }
                }
            }
        }
    }
}

/** The sticker at its wall size, scaled down only when it would not fit the preview. */
@Composable
private fun PreviewSticker(isNote: Boolean, text: String, placeholder: Boolean, style: WallTextStyle, colors: SpaceColors) {
    BoxWithConstraints(Modifier.padding(AppSpace.md), contentAlignment = Alignment.Center) {
        val w = style.w.coerceAtLeast(1f)
        val h = style.h.coerceAtLeast(1f)
        // Notes carry a paperclip that pokes above their top edge; leave room for it.
        val roomH = maxHeight.value - if (isNote && style.clip) 12f else 0f
        val scale = min(1f, min(maxWidth.value / w, roomH / h))
        Box(
            Modifier
                .requiredSize(w.dp, h.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    if (isNote) rotationZ = -1.5f
                }
        ) {
            val alpha = if (placeholder) 0.45f else 1f
            if (isNote) {
                WallNoteStickerContent(text, style, "composer", colors, textAlpha = alpha)
            } else {
                WallTextStickerContent(text, style, colors, textAlpha = alpha)
            }
        }
    }
}

/** Reader font buttons, with the label set in the actual face. */
@Composable
private fun FontSection(style: WallTextStyle, onStyle: (WallTextStyle) -> Unit) {
    val fonts = rememberSpaceFontOptions()
    ComposerSection(stringResource(R.string.space_composer_font)) {
        val selected = fonts.firstOrNull { it.key == style.font } ?: fonts.firstOrNull()
        Column(Modifier.padding(horizontal = ComposerSidePad), verticalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
            fonts.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpace.sm)) {
                    pair.forEach { font ->
                        com.huangder.lumibooks.ui.reader.FontButton(
                            font.label, selected == font, { onStyle(style.copy(font = font.key)) },
                            font.family, Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TextOptions(style: WallTextStyle, colors: SpaceColors, onStyle: (WallTextStyle) -> Unit) {
    FontSection(style, onStyle)

    val textSwatches = WallTextColorKeys.map { key ->
        ComposerSwatch(key, wallTextPaletteColor(key, colors), stringResource(textColorLabel(key)))
    }
    ComposerSection(stringResource(R.string.space_composer_text_color)) {
        ComposerSwatchRow(textSwatches, style.color, DEFAULT_TEXT_HEX) { key ->
            // Pale letters on a white outline would vanish: give them a dark outline.
            val pale = key == "white" || isLightCustomTextColor(key)
            val edge = if (pale && style.edge.equals(WHITE_EDGE, ignoreCase = true)) DARK_EDGE else style.edge
            onStyle(style.copy(color = key, edge = edge))
        }
    }

    ComposerSliderSection(
        label = stringResource(R.string.space_text_size),
        valueText = style.size.roundToInt().toString(),
        value = style.size,
        range = 16f..48f,
        step = 1f
    ) { onStyle(style.copy(size = it.coerceIn(16f, 48f))) }

    val aligns = listOf("start", "center", "end")
    ComposerSection(stringResource(R.string.space_composer_align)) {
        LumiSegmentedControl(
            labels = listOf(
                stringResource(R.string.space_text_align_start),
                stringResource(R.string.space_text_align_center),
                stringResource(R.string.space_composer_align_end)
            ),
            selectedIndex = aligns.indexOf(style.align).coerceAtLeast(0),
            onSelect = { onStyle(style.copy(align = aligns[it])) },
            modifier = Modifier.padding(horizontal = ComposerSidePad)
        )
    }

    // Without a chosen edge the wall keeps its own die-cut edge: white, or dark around pale text.
    val paleText = style.color == "white" || isLightCustomTextColor(style.color)
    val effectiveEdge = style.edge ?: if (paleText) DARK_EDGE else WHITE_EDGE
    ComposerSection(stringResource(R.string.space_composer_edge_color)) {
        ComposerSwatchRow(composerEdgeSwatches(), effectiveEdge, WHITE_EDGE) { onStyle(style.copy(edge = it)) }
    }
    val edgeW = style.edgeW ?: WallTextOutline.value
    ComposerSliderSection(
        label = stringResource(R.string.space_composer_edge_width),
        valueText = formatDp(edgeW),
        value = edgeW,
        range = 0f..WALL_TEXT_MAX_EDGE,
        step = 0.5f
    ) { onStyle(style.copy(edgeW = it.coerceIn(0f, WALL_TEXT_MAX_EDGE))) }
}

@Composable
private fun NoteOptions(style: WallTextStyle, colors: SpaceColors, onStyle: (WallTextStyle) -> Unit) {
    ComposerSection(stringResource(R.string.space_text_paper_desc)) {
        // Papers are fixed stocks, so no custom colour here.
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ComposerSidePad - 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WallPaperKeys.forEach { key ->
                TextColorSwatch(
                    color = wallPaperColor(key, colors),
                    isSelected = style.paper == key,
                    contentDescription = stringResource(paperLabel(key)),
                    onClick = { onStyle(style.copy(paper = key)) }
                )
            }
        }
    }
    FontSection(style, onStyle)
    Spacer(Modifier.height(AppSpace.sm))
    LumiSwitchRow(
        title = stringResource(R.string.space_text_clip),
        subtitle = stringResource(R.string.space_composer_clip_desc),
        checked = style.clip,
        onCheckedChange = { onStyle(style.copy(clip = it)) },
        modifier = Modifier.padding(horizontal = ComposerSidePad - AppSpace.md)
    )
}

internal fun formatDp(v: Float): String {
    val r = (v * 2f).roundToInt() / 2f
    return if (r % 1f == 0f) "${r.toInt()} dp" else "$r dp"
}

private fun textColorLabel(key: String): Int = when (key) {
    "orange" -> R.string.space_composer_color_orange
    "red" -> R.string.space_composer_color_red
    "blue" -> R.string.space_composer_color_blue
    "green" -> R.string.space_composer_color_green
    "brown" -> R.string.space_composer_color_brown
    "pink" -> R.string.space_composer_color_pink
    "white" -> R.string.space_composer_color_white
    else -> R.string.space_composer_color_ink
}

private fun paperLabel(key: String): Int = when (key) {
    "pink" -> R.string.space_composer_color_pink
    "mint" -> R.string.space_composer_color_mint
    "sky" -> R.string.space_composer_color_sky
    "kraft" -> R.string.space_composer_paper_kraft
    "grid" -> R.string.space_composer_paper_grid
    else -> R.string.space_composer_paper_cream
}
