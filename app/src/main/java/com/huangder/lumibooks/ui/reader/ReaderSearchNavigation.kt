package com.huangder.lumibooks.ui.reader

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.components.LiquidGlassSurface
import com.huangder.lumibooks.ui.icons.AppIcons
import com.huangder.lumibooks.ui.icons.ControlIcon
import com.huangder.lumibooks.ui.theme.AppType
import com.kyant.backdrop.Backdrop

@Stable
internal class ReaderSearchResults {
    var matches by mutableStateOf<List<ReaderViewModel.SearchResult>>(emptyList())
        private set
    var selectedIndex by mutableIntStateOf(-1)
        private set

    val previousIndex get() = (selectedIndex - 1).takeIf { it in matches.indices }
    val nextIndex get() = (selectedIndex + 1).takeIf { selectedIndex >= 0 && it in matches.indices }

    fun replace(results: List<ReaderViewModel.SearchResult> = emptyList()) {
        matches = results
        selectedIndex = -1
    }

    fun open(index: Int, jump: (ReaderViewModel.SearchResult) -> Boolean) {
        val match = matches.getOrNull(index) ?: return
        if (jump(match)) selectedIndex = index
    }
}

@Composable
internal fun ReaderSearchNavigation(
    results: ReaderSearchResults,
    backgroundColor: Color,
    contentColor: Color,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
    contentScrimColor: Color = Color.Transparent,
    forceSolid: Boolean = false,
    navigationEnabled: Boolean = true,
    onShowResults: () -> Unit,
    onResultClick: (Int) -> Unit,
    onClose: () -> Unit
) {
    if (results.selectedIndex < 0) return

    ConfigurableBackHandler(enabled = navigationEnabled, onBack = onClose)
    LiquidGlassSurface(
        shape = CircleShape,
        fallbackColor = backgroundColor,
        backdrop = backdrop,
        contentScrimColor = contentScrimColor,
        forceFallback = forceSolid,
        controlEdge = true,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 16.dp, vertical = 18.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchNavigationButton(
                AppIcons.MagnifyingGlass, stringResource(R.string.reader_search_results),
                contentColor, onClick = onShowResults
            )
            val previous = results.previousIndex
            SearchNavigationButton(
                AppIcons.ArrowLeft, stringResource(R.string.reader_search_previous_result),
                contentColor, enabled = navigationEnabled && previous != null,
                onClick = { previous?.let(onResultClick) }
            )
            Text(
                text = stringResource(R.string.reader_search_result_position, results.selectedIndex + 1, results.matches.size),
                color = contentColor,
                fontSize = AppType.Footnote,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
            val next = results.nextIndex
            SearchNavigationButton(
                AppIcons.ArrowRight, stringResource(R.string.reader_search_next_result),
                contentColor, enabled = navigationEnabled && next != null,
                onClick = { next?.let(onResultClick) }
            )
            SearchNavigationButton(
                AppIcons.X, stringResource(R.string.reader_search_close_results),
                contentColor, onClick = onClose
            )
        }
    }
}

@Composable
private fun SearchNavigationButton(
    icon: ImageVector,
    label: String,
    color: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        ControlIcon(icon, contentDescription = label, tint = color.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.size(20.dp))
    }
}
