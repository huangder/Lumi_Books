package com.huangder.lumibooks.ui.space

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import com.huangder.lumibooks.ui.space.wall.EInkWallSurface
import com.huangder.lumibooks.ui.space.wall.WallPaper
import com.huangder.lumibooks.ui.space.wall.WallSurface
import com.huangder.lumibooks.ui.space.wall.WallTone
import com.huangder.lumibooks.ui.space.wall.wallSurface
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.LocalEInkMode
import com.huangder.lumibooks.ui.theme.LocalIsDarkTheme
import com.huangder.lumibooks.ui.theme.LocalUseMaterial3Theme

/** Colours of the handbook wall and its panel, resolved for the current theme. */
@Immutable
data class SpaceColors(
    val wall: Color,
    val grid: Color,
    val ink: Color,
    val inkSoft: Color,
    /** Die-cut border around stickers; warm grey at night so it does not glare. */
    val stickerEdge: Color,
    /** Veil laid over printed artwork at night. */
    val artworkVeil: Color,
    val accent: Color,
    val panel: Color,
    val card: Color,
    val cardInk: Color,
    val cardInkSoft: Color,
    val track: Color,
    /** The app theme is dark (panel, cards, sheets). */
    val dark: Boolean,
    val eInk: Boolean,
    /** The paper the wall is laid on, and its colours. */
    val surface: WallSurface = wallSurface(WallPaper.Grid, dark),
) {
    /** The wall itself reads as dark (a dark paper or a chalkboard); wall items follow this. */
    val wallDark: Boolean get() = surface.dark
    /** Ink for words and marks drawn straight on the wall. */
    val wallInk: Color get() = surface.ink
    val wallInkSoft: Color get() = surface.inkSoft
}

private val SpaceOrangeLight = Color(0xFFFF4F12)
private val SpaceOrangeDark = Color(0xFFFF7A45)

@Composable
fun rememberSpaceColors(paper: WallPaper = WallPaper.Grid, tone: WallTone = WallTone.Auto): SpaceColors {
    val dark = LocalIsDarkTheme.current
    val eInk = LocalEInkMode.current
    val material = LocalUseMaterial3Theme.current
    val scheme = MaterialTheme.colorScheme
    val panel = AppColors.WindowBg
    val card = AppColors.BgGray
    val cardInk = AppColors.TextPrimary
    val cardInkSoft = AppColors.TextSecondary
    val wallDark = when (tone) {
        WallTone.Auto -> dark
        WallTone.Light -> false
        WallTone.Dark -> true
    }
    val surface = when {
        eInk -> EInkWallSurface
        // Material You tints printed papers with the system palette (only when the wall follows the app).
        material && paper.printed && wallDark == dark ->
            wallSurface(paper, wallDark, scheme.surfaceContainerLow, scheme.outlineVariant.copy(alpha = 0.55f))
        else -> wallSurface(paper, wallDark)
    }
    // Textured papers print no pattern; things that borrow the grid colour get a tone just off the paper.
    val gridTone = surface.line.takeIf { it.alpha > 0f } ?: lerp(surface.base, surface.ink, 0.14f)
    // Die-cut borders turn warm grey on a dark wall so they do not glare.
    val edge = if (surface.dark) Color(0xFFD9D3CA) else Color.White
    val veil = if (surface.dark) Color.Black.copy(alpha = 0.08f) else Color.Transparent
    return when {
        eInk -> SpaceColors(
            wall = Color.White, grid = Color(0xFFCCCCCC), ink = Color.Black, inkSoft = Color(0xFF444444),
            stickerEdge = Color.White, artworkVeil = Color.Transparent, accent = Color.Black,
            panel = Color.White, card = Color(0xFFF2F2F2), cardInk = Color.Black, cardInkSoft = Color(0xFF444444),
            track = Color(0xFFD0D0D0), dark = false, eInk = true, surface = surface
        )
        material -> SpaceColors(
            wall = surface.base, grid = gridTone, ink = scheme.onSurface,
            inkSoft = scheme.onSurfaceVariant,
            stickerEdge = edge, artworkVeil = veil,
            accent = scheme.primary, panel = panel, card = card, cardInk = cardInk, cardInkSoft = cardInkSoft,
            track = scheme.outlineVariant, dark = dark, eInk = false, surface = surface
        )
        dark -> SpaceColors(
            wall = surface.base, grid = gridTone, ink = Color(0xFFF2ECE3), inkSoft = Color(0xFFB4ACA0),
            stickerEdge = edge, artworkVeil = veil, accent = SpaceOrangeDark,
            panel = panel, card = card, cardInk = cardInk, cardInkSoft = cardInkSoft,
            track = Color.White.copy(alpha = 0.10f).compositeOver(card), dark = true, eInk = false, surface = surface
        )
        else -> SpaceColors(
            wall = surface.base, grid = gridTone, ink = Color(0xFF1E1B18), inkSoft = Color(0xFF6E665C),
            stickerEdge = edge, artworkVeil = veil, accent = SpaceOrangeLight,
            panel = panel, card = card, cardInk = cardInk, cardInkSoft = cardInkSoft,
            track = Color.Black.copy(alpha = 0.07f).compositeOver(card), dark = false, eInk = false, surface = surface
        )
    }
}
