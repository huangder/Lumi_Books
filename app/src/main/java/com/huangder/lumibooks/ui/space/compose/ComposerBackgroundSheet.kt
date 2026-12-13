package com.huangder.lumibooks.ui.space.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.LumiSegmentedControl
import com.huangder.lumibooks.ui.space.SpaceColors
import com.huangder.lumibooks.ui.space.wall.WallPaper
import com.huangder.lumibooks.ui.space.wall.WallSurface
import com.huangder.lumibooks.ui.space.wall.WallTone
import com.huangder.lumibooks.ui.space.wall.drawWallSurface
import com.huangder.lumibooks.ui.space.wall.rememberWallTexture
import com.huangder.lumibooks.ui.space.wall.wallSurface
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType

/**
 * Picks the wall's paper and whether it follows the app's light/dark. Same frame as the other
 * handbook sheets; the paper cards use the selection style of the reader's theme cards.
 */
@Composable
internal fun ComposerBackgroundSheet(
    visible: Boolean,
    paper: WallPaper,
    tone: WallTone,
    colors: SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onPaper: (WallPaper) -> Unit,
    onTone: (WallTone) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    SpaceSheetScaffold(
        visible = visible,
        title = stringResource(R.string.space_background),
        colors = colors,
        glass = glass,
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        val tones = WallTone.entries
        LumiSegmentedControl(
            labels = listOf(
                stringResource(R.string.dark_mode_system),
                stringResource(R.string.dark_mode_light),
                stringResource(R.string.dark_mode_dark)
            ),
            selectedIndex = tones.indexOf(tone),
            onSelect = { onTone(tones[it]) },
            modifier = Modifier.padding(horizontal = ComposerSidePad)
        )
        Spacer(Modifier.height(AppSpace.lg))
        val dark = when (tone) {
            WallTone.Auto -> colors.dark
            WallTone.Light -> false
            WallTone.Dark -> true
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = ComposerSidePad - 4.dp).padding(bottom = AppSpace.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpace.sm)
        ) {
            WallPaper.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppSpace.xs)) {
                    row.forEach { option ->
                        PaperCard(
                            surface = wallSurface(option, dark),
                            label = stringResource(paperLabel(option)),
                            selected = option == paper,
                            onClick = { onPaper(option) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

internal fun paperLabel(paper: WallPaper): Int = when (paper) {
    WallPaper.Grid -> R.string.space_paper_grid
    WallPaper.Dots -> R.string.space_paper_dots
    WallPaper.Lines -> R.string.space_paper_lines
    WallPaper.Kraft -> R.string.space_paper_kraft
    WallPaper.Cork -> R.string.space_paper_cork
    WallPaper.Chalk -> R.string.space_paper_chalk
}

@Composable
internal fun PaperCard(
    surface: WallSurface,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    aspect: Float = 0.82f
) {
    val texture by rememberWallTexture(surface)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .semantics { this.selected = selected }
                .then(if (selected) Modifier.border(2.dp, AppColors.Accent, AppRoundedCornerShape(18.dp)) else Modifier)
                .padding(4.dp)
                .clip(AppRoundedCornerShape(14.dp))
                .then(Modifier.border(0.5.dp, AppColors.Divider, AppRoundedCornerShape(14.dp)))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onClick
                )
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // A little zoomed in, so the pattern reads at card size.
                drawWallSurface(surface, texture, Offset(size.width / 2f, size.height / 2f), density * 0.9f)
            }
            Text(
                "Aa",
                color = surface.ink,
                fontSize = AppType.Section,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            fontSize = AppType.BodySmall,
            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
