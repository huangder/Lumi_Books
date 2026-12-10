package com.huangder.lumibooks.ui.animation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.ui.bookshelf.CoverFlowCover
import com.huangder.lumibooks.ui.reader.readerTransitionPaperColor
import com.huangder.lumibooks.ui.theme.AppColors

/** One progress controls side departure, cover dissolve and the incoming text page. */
internal object CoverFlowReaderMotion {
    private fun smooth(value: Float): Float {
        val t = value.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    fun sideExit(progress: Float): Float = smooth(progress / 0.34f)
    fun readerAlpha(progress: Float): Float = smooth((progress - 0.34f) / 0.66f)
    fun readerScale(progress: Float): Float = 0.94f + 0.06f * readerAlpha(progress)

    fun windowBounds(source: androidx.compose.ui.geometry.Rect, target: androidx.compose.ui.geometry.Rect, progress: Float): androidx.compose.ui.geometry.Rect {
        val fraction = smooth(progress)
        return androidx.compose.ui.geometry.Rect(
            left = source.left + (target.left - source.left) * fraction,
            top = source.top + (target.top - source.top) * fraction,
            right = source.right + (target.right - source.right) * fraction,
            bottom = source.bottom + (target.bottom - source.bottom) * fraction
        )
    }

}

@Composable
internal fun CoverFlowReaderOverlay(transition: BookReaderTransitionState, modifier: Modifier) {
    if (transition.phase == BookReaderTransitionPhase.Library || transition.phase == BookReaderTransitionPhase.Reader) return
    val source = transition.sourceBounds ?: return
    val book = transition.coverBook ?: return
    val density = LocalDensity.current
    val paper = transition.readerPaperColorArgb?.let { Color(readerTransitionPaperColor(it)) }
        ?: AppColors.PageBg
    val page = transition.transitionPage
    val fadeOverReader = page != null && transition.phase == BookReaderTransitionPhase.Ready
    BoxWithConstraints(
        modifier.fillMaxSize().bookReaderWindowClip(transition)
            .then(if (fadeOverReader) Modifier else Modifier.graphicsLayer { alpha = transition.overlayAlpha })
    ) {
        val target = Rect(0f, 0f, constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        if (!fadeOverReader) {
            Box(Modifier.fillMaxSize().drawBehind {
                val alpha = transition.coverFadeSnapshot.value
                if (alpha > 0f) drawRect(paper, alpha = alpha)
            })
        }
        if (page != null) BookTransitionPage(page, transition, source, target, fadeOverReader)
        if (transition.phase != BookReaderTransitionPhase.Ready || !transition.windowMotionComplete ||
            transition.retainsOpeningCover) {
            CoverFlowCover(book, Modifier.bookTransitionCover(transition, source, target, density, clipCover = false))
        }
        if (rememberBookLoadingIndicatorVisible(transition)) {
            val retainsCover = transition.retainsOpeningCover
            com.huangder.lumibooks.ui.components.AppLoadingIndicator(
                Modifier.align(if (retainsCover) Alignment.BottomCenter else Alignment.Center)
                    .padding(bottom = if (retainsCover) 56.dp else 0.dp).graphicsLayer {
                    alpha = 1f - transition.readerRevealSnapshot.value.coerceIn(0f, 1f)
                },
                size = 32.dp
            )
        }
    }
}
