package com.huangder.lumibooks.ui.bookshelf

import androidx.compose.animation.core.animate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import com.huangder.lumibooks.ui.components.CollapsingPageState
import com.huangder.lumibooks.ui.theme.AppSpace

private val ActionTop = HorizontalAlignmentLine(::minOf)

/** Keep the actual title baseline and trailing space even with large fonts or a folder path. */
@Composable
private fun TitleActionSlot() {
    Spacer(
        Modifier
            .size(width = BookshelfTitleActionSize * 2 + 12.dp, height = BookshelfTitleActionSize)
            .layout { measurable, constraints ->
                val slot = measurable.measure(constraints)
                layout(slot.width, slot.height, mapOf(ActionTop to 0)) { slot.place(0, 0) }
            }
    )
}

@Composable
internal fun BookshelfHeaderLayout(
    collapseState: CollapsingPageState?,
    title: @Composable (actionSlot: @Composable () -> Unit) -> Unit,
    actions: @Composable () -> Unit,
    controls: @Composable () -> Unit,
    selection: @Composable () -> Unit
) {
    // Keep the collapsing title out of the status bar without cutting off the lower halo.
    val crop = if (LocalAppTheme.current == "liquid_glass") {
        Modifier.drawWithContent {
            clipRect(bottom = size.height + 20.dp.toPx()) { this@drawWithContent.drawContent() }
        }
    } else Modifier.clipToBounds()
    Layout(
        modifier = Modifier.fillMaxWidth().then(crop),
        content = {
            Column { title { TitleActionSlot() } }
            Row { actions() }
            Box { controls() }
            Box { selection() }
        }
    ) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val heading = children[0].measure(loose)
        val buttons = children[1].measure(loose)
        val capsules = children[2].measure(loose)
        val selectionRow = children[3].measure(loose)
        val pinnedTop = 6.dp.roundToPx()
        val travel = (heading.height - pinnedTop).coerceAtLeast(0)
        collapseState?.updateTitleHeight(travel.toFloat())
        val progress = collapseState?.progress ?: 0f
        val capsuleTop = lerp(heading.height, pinnedTop, progress)
        val capsuleBottom = capsuleTop + capsules.height
        // Match the 48 dp touch target and the two 8 dp insets of the Select All row.
        val dockHeight = 48.dp.roundToPx() + 2 * 8.dp.roundToPx()
        val below = maxOf(selectionRow.height, lerp(0, dockHeight, progress))
        layout(constraints.maxWidth, capsuleBottom + below) {
            heading.placeRelative(0, capsuleTop - heading.height)
            if (buttons.width > 0) {
                val dockTop = pinnedTop + capsules.height + (dockHeight - buttons.height) / 2
                val y = lerp(heading[ActionTop], dockTop, progress)
                buttons.placeRelative(constraints.maxWidth - AppSpace.lg.roundToPx() - buttons.width, y)
            }
            // The filter passes in front of the same two buttons in both scroll directions.
            capsules.placeRelative(0, capsuleTop)
            selectionRow.placeRelative(0, capsuleBottom)
        }
    }
}

/** A short drag must not leave the actions parked behind the filter. */
internal suspend fun CollapsingPageState.settleBookshelfHeader(motionEnabled: Boolean) {
    if (progress <= 0f || progress >= 1f) return
    val target = if (progress < .5f) 0f else 1f
    if (!motionEnabled) {
        consumeDelta((progress - target) * titleHeightPx)
        return
    }
    animate(progress, target, animationSpec = tween(150)) { value, _ ->
        consumeDelta((progress - value) * titleHeightPx)
    }
}
