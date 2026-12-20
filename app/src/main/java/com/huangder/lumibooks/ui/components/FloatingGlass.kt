package com.huangder.lumibooks.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.shadow.Shadow
import com.huangder.lumibooks.ui.theme.AppSurfaceRole

/** Single tint pass over the sampled page. The extremes still follow the user's opacity setting. */
enum class FloatingGlass(
    private val tint: Float,
    private val blur: Float,
    radius: Int
) {
    Action(0.34f, 6f, 7),
    Filter(0.38f, 6f, 9),
    Search(0.44f, 6f, 9),
    Navigation(0.46f, 7f, 14);

    // Width of the refractive band and maximum sampling displacement are independent.
    val lensHeight = 12.dp
    val lensAmount = 24.dp

    val shadow = Shadow(radius = radius.dp, color = Color.Black.copy(alpha = if (radius > 10) 0.065f else 0.05f))

    fun blurRadius(transparency: Float) = (blur * (1f - transparency.coerceIn(0f, 1f))).dp

    fun opacity(transparency: Float, dark: Boolean): Float {
        val t = transparency.coerceIn(0f, 1f)
        val middle = tint + if (dark) 0.075f else 0f
        return if (t < 0.55f) 0.96f + (middle - 0.96f) * (t / 0.55f)
        else middle + (middle - 0.22f) * (0.55f - t) / 0.45f
    }

    fun wash(transparency: Float, dark: Boolean): Brush {
        val alpha = opacity(transparency, dark)
        val base = if (dark) Color(0xFF252528) else Color.White
        return Brush.verticalGradient(
            0f to (if (dark) Color(0xFF38383C) else base).copy(alpha = (alpha + 0.055f).coerceAtMost(1f)),
            0.42f to base.copy(alpha = alpha),
            1f to base.copy(alpha = alpha + 0.025f)
        )
    }
}

/** Preserve selected, destructive and reader-specific surfaces with their own ink polarity. */
internal fun resolveFloatingGlass(
    requested: FloatingGlass?,
    role: AppSurfaceRole,
    controlEdge: Boolean,
    roundButton: Boolean,
    fallback: Color,
    scrim: Color,
    dark: Boolean,
    protectedSurface: Boolean
): FloatingGlass? {
    if (protectedSurface || role != AppSurfaceRole.Control) return null
    if (requested != null) return requested
    if (!controlEdge) return null
    fun neutral(color: Color): Boolean {
        if (color.alpha == 0f) return true
        val high = maxOf(color.red, color.green, color.blue)
        val low = minOf(color.red, color.green, color.blue)
        return high - low <= 0.08f && (if (dark) high < 0.5f else low > 0.5f)
    }
    if (!neutral(fallback) || !neutral(scrim)) return null
    return if (roundButton) FloatingGlass.Action else FloatingGlass.Filter
}
