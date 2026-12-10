package com.huangder.lumibooks.ui.animation

import android.os.Build
import android.view.RoundedCorner
import android.view.View

internal data class ScreenCornerRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float
) {
    fun map(transform: (Float) -> Float) = ScreenCornerRadii(
        topLeft = transform(topLeft),
        topRight = transform(topRight),
        bottomRight = transform(bottomRight),
        bottomLeft = transform(bottomLeft)
    )

    companion object {
        fun uniform(radius: Float) = ScreenCornerRadii(radius, radius, radius, radius)
    }
}

/** Radius in px for a reported physical display corner, or null when unavailable. */
internal fun reportedScreenCornerPx(view: View, position: Int): Float? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        view.rootView.rootWindowInsets?.getRoundedCorner(position)?.radius?.toFloat()
    } else null

/** Returns null until Android has attached the root window insets to this view. */
internal fun screenCornerRadiiPx(view: View): ScreenCornerRadii? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return ScreenCornerRadii.uniform(0f)
    val insets = view.rootView.rootWindowInsets ?: return null

    fun radius(position: Int): Float = insets.getRoundedCorner(position)?.radius?.toFloat() ?: 0f

    return ScreenCornerRadii(
        topLeft = radius(RoundedCorner.POSITION_TOP_LEFT),
        topRight = radius(RoundedCorner.POSITION_TOP_RIGHT),
        bottomRight = radius(RoundedCorner.POSITION_BOTTOM_RIGHT),
        bottomLeft = radius(RoundedCorner.POSITION_BOTTOM_LEFT)
    )
}
