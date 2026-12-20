package com.huangder.lumibooks.debug

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.BookshelfLayout
import com.huangder.lumibooks.ui.bookshelf.BookshelfCapsuleHeader
import com.huangder.lumibooks.ui.bookshelf.BookshelfFilter
import com.huangder.lumibooks.ui.components.LocalLiquidGlassBackdrop
import com.huangder.lumibooks.ui.navigation.HomeBottomBar
import com.huangder.lumibooks.ui.navigation.rememberHomeBarCollapseState
import com.huangder.lumibooks.ui.settings.SettingsSwitchRow
import com.huangder.lumibooks.ui.theme.LocalShowBottomBarLabels
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/** Standalone optics fixture. Tap the switch without changing the app's preferences. */
@Composable
internal fun FusionSamples(dark: Boolean, labels: Boolean) {
    val backdrop = rememberLayerBackdrop()
    var show by remember { mutableStateOf(labels) }
    var selected by remember { mutableIntStateOf(1) }
    CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdrop, LocalShowBottomBarLabels provides show) {
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                val w = size.width
                val h = size.height
                val sky = if (dark) listOf(Color(0xff18213c), Color(0xff51456d), Color(0xffd1908d))
                    else listOf(Color(0xffe1ebfc), Color(0xffffeee3), Color(0xffffbb92))
                drawRect(Brush.verticalGradient(sky, endY = h * .62f))
                drawCircle(Color(0xfffff6df), w * .11f, Offset(w * .68f, h * .41f))
                val hills = if (dark) listOf(0xff564767, 0xff403b5d, 0xff343956, 0xff232942, 0xff10162b)
                    else listOf(0xffdeb4b1, 0xffb4a6c5, 0xff9aabcc, 0xff7994bb, 0xff546c99)
                hills.forEachIndexed { i, color ->
                    val y = h * (.45f + .115f * i)
                    val slope = if (i % 2 == 0) 1f else -1f
                    val path = Path().apply {
                        moveTo(0f, y - slope * w * .14f)
                        cubicTo(w * .42f, y - slope * w * .28f, w * .62f, y + slope * w * .34f, w, y + slope * w * .09f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()
                    }
                    drawPath(path, Color(color))
                }
            }
            BookshelfCapsuleHeader(
                allSelected = false, filterTabs = emptyList(), selectedFilter = BookshelfFilter.All,
                isEditing = false, selectedCount = 0, libraryBookCount = 33, libraryFinishedBookCount = 3,
                onFilterSelected = {}, onEditToggle = {}, onDeleteSelected = {}, onTagSelected = {},
                onMoveSelected = {}, onHideSelected = {}, onRepairMetadata = {}, onExportSelected = {},
                folderPath = emptyList(), onNavigateToFolder = {}, onCreateFolder = {}, onBrowseFilters = {},
                onSearchClick = {}, onSyncClick = {}, onRefreshClick = {}, onSelectAll = {},
                layoutMode = BookshelfLayout.Grid, isWebdavSyncing = false, onLayoutModeChange = {},
                onSearchBoundsChanged = {}, collapseState = null
            )
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 128.dp)
                .padding(horizontal = 24.dp).background(
                    (if (dark) Color(0xff202030) else Color.White).copy(alpha = .88f),
                    androidx.compose.foundation.shape.RoundedCornerShape(22.dp)
                )) {
                SettingsSwitchRow(label = stringResource(R.string.show_bottom_bar_labels),
                    checked = show, onCheckedChange = { show = it })
            }
            HomeBottomBar(
                selectedTab = selected, onTabSelected = { selected = it }, onImportClick = {},
                collapseState = rememberHomeBarCollapseState(), player = null, onOpenPlayer = {},
                onTogglePlay = {}, onClosePlayer = {}, hazeState = null, liquidGlassBackdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
