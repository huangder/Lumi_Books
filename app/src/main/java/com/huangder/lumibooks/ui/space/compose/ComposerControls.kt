package com.huangder.lumibooks.ui.space.compose

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.PillSlider
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.reader.TextColorSwatch
import com.huangder.lumibooks.ui.settings.ThemeColorDialog
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.wall.parseHexColor
import com.huangder.lumibooks.ui.space.wall.toHexRgb
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRadius
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.LocalEInkMode

/** Side margin of everything inside the add sheets (same as the reader's settings sheet). */
internal val ComposerSidePad = AppSpace.page
internal val PreviewShape = RoundedCornerShape(AppRadius.lg)

// ---------------------------------------------------------------------------------------------
// Option rows — the label style of the reader's settings sheet, then an existing control.

/** A setting: its label (and value at the end) in the reader settings sheet's style, then [content]. */
@Composable
internal fun ComposerSection(
    label: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth().padding(top = AppSpace.md)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad).heightIn(min = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label, fontSize = AppType.BodySmall, color = AppColors.TextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 4.dp)
            )
            if (value != null) {
                Text(value, fontSize = AppType.BodySmall, color = AppColors.TextSecondary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        Spacer(Modifier.height(AppSpace.sm))
        content()
    }
}

/** [ComposerSection] holding the app's [PillSlider] in the theme accent. */
@Composable
internal fun ComposerSliderSection(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    onChange: (Float) -> Unit
) {
    val eInk = LocalEInkMode.current
    ComposerSection(label, value = valueText) {
        PillSlider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            onDragValueChange = onChange,
            valueRange = range,
            step = step,
            activeColor = if (eInk) AppColors.ControlActive else AppColors.Accent,
            opaqueLiquidThumb = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad)
        )
    }
}

/** One colour choice for [ComposerSwatchRow]. */
internal data class ComposerSwatch(val key: String, val color: Color, val label: String)

/**
 * A sideways row of the reader's [TextColorSwatch]es; the last one is "custom" and opens the
 * app's colour dialog ([ThemeColorDialog]). Custom picks come back as "#RRGGBB" through [onSelect].
 */
@Composable
internal fun ComposerSwatchRow(
    swatches: List<ComposerSwatch>,
    selectedKey: String?,
    defaultCustomHex: String,
    onSelect: (String) -> Unit
) {
    var showCustom by remember { mutableStateOf(false) }
    val presetSelected = swatches.any { it.key.equals(selectedKey, ignoreCase = true) }
    val custom = selectedKey?.takeIf { !presetSelected && it.startsWith("#") }?.let { parseHexColor(it) }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = ComposerSidePad - 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { s ->
            TextColorSwatch(
                color = s.color,
                isSelected = s.key.equals(selectedKey, ignoreCase = true),
                contentDescription = s.label,
                onClick = { onSelect(s.key) }
            )
        }
        TextColorSwatch(
            color = custom ?: AppColors.BgGray,
            isSelected = custom != null,
            contentDescription = stringResource(R.string.highlight_rule_custom_color),
            onClick = { showCustom = true }
        ) {
            if (custom == null) {
                Icon(AppIcons.Plus, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(19.dp))
            }
        }
    }
    if (showCustom) {
        ThemeColorDialog(
            initialColorHex = custom?.toHexRgb() ?: defaultCustomHex,
            onDismiss = { showCustom = false },
            onConfirm = { hex ->
                showCustom = false
                onSelect(hex.uppercase())
            },
            dialogTitle = stringResource(R.string.highlight_rule_custom_color),
            resetText = stringResource(R.string.highlight_reset_default),
            resetColorHex = defaultCustomHex
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Preview

/**
 * A small piece of the wall — its paper colour and faint grid — behind a dashed outline, so a
 * sticker in the making looks the way it will once it is stuck up.
 */
@Composable
internal fun ComposerPreviewFrame(
    colors: SpaceColors,
    modifier: Modifier = Modifier,
    dashed: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val dash = if (colors.eInk) Color.Black else colors.inkSoft.copy(alpha = 0.42f)
    Box(
        modifier
            .clip(PreviewShape)
            .drawWithCache {
                val cell = 18.dp.toPx()
                val hair = (density * 0.8f).coerceAtLeast(1f)
                val stroke = Stroke(
                    width = 1.4f * density,
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6f * density, 5f * density)) else null
                )
                val inset = stroke.width / 2f
                val r = AppRadius.lg.toPx() - inset
                onDrawBehind {
                    drawRect(colors.wall)
                    // Grid lines centred on the frame, so the pattern is symmetric whatever its size.
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    var x = cx - (cx / cell).toInt() * cell
                    while (x < size.width) {
                        drawLine(colors.grid, Offset(x, 0f), Offset(x, size.height), hair)
                        x += cell
                    }
                    var y = cy - (cy / cell).toInt() * cell
                    while (y < size.height) {
                        drawLine(colors.grid, Offset(0f, y), Offset(size.width, y), hair)
                        y += cell
                    }
                    drawRoundRect(
                        color = dash,
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - inset * 2, size.height - inset * 2),
                        cornerRadius = CornerRadius(r, r),
                        style = stroke
                    )
                }
            },
        contentAlignment = Alignment.Center,
        content = content
    )
}
