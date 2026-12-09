package com.huangder.lumibooks.ui.bookshelf.tiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Dp
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.data.sync.BookDownloadState
import com.huangder.lumibooks.domain.model.LibraryFolder
import com.huangder.lumibooks.ui.bookshelf.CoverFlowBookActions

/**
 * The bookshelf controls the tile layout draws itself. Tiles are immersive: no fixed header and no
 * blur band, so the title scrolls with the tiles and the actions float in one solid capsule group.
 */
@Immutable
internal data class TileShelfChrome(
    val libraryBookCount: Int,
    val libraryFinishedBookCount: Int,
    /** Open folders from the root down; empty at the library root. */
    val folderPath: List<LibraryFolder>,
    val onNavigateToFolder: (String?) -> Unit,
    /** Label of the active filter, shown on the filter capsule. */
    val filterLabel: String,
    val filterActive: Boolean,
    val onBrowseFilters: (Rect) -> Unit,
    val onSearch: () -> Unit,
    /** Opens (or closes) the bookshelf "more" menu under the given anchor. */
    val onMoreMenu: (Rect) -> Unit,
    val isSyncing: Boolean,
    /** Sync failed or needs attention: the more button carries a dot. */
    val syncAttention: Boolean,
    val selectedCount: Int,
    val onEditToggle: () -> Unit,
    val onSelectAll: () -> Unit,
    val onMoveSelected: () -> Unit,
    val onTagSelected: () -> Unit,
    val onDeleteSelected: () -> Unit,
    val onHideSelected: () -> Unit,
    val onExportSelected: () -> Unit,
    val onRepairMetadata: () -> Unit,
    /** The shared sync status banner, placed under the title. */
    val syncBanner: @Composable () -> Unit
)

/** Everything the tile layout needs; callbacks end in BookshelfScreen's existing operations. */
@Immutable
internal data class TileShelfParams(
    val books: List<Book>,
    val folders: List<LibraryFolder>,
    val folderBookCounts: Map<String, Int>,
    val folderPreviewBooks: Map<String, List<Book?>>,
    val isLoading: Boolean,
    val isEditing: Boolean,
    val selectedBookIds: Set<String>,
    val deletingBookIds: Set<String>,
    val downloadStates: Map<String, BookDownloadState>,
    /** Room above the first tile (status bar) and below the last (tab bar and capsules). */
    val topPadding: Dp,
    val bottomPadding: Dp,
    val enabled: Boolean,
    /** Changes when another folder or filter is shown, so per-scene state starts fresh. */
    val sceneKey: String,
    val actions: CoverFlowBookActions,
    val onToggleReadStatus: (Book) -> Unit,
    val onSelectionToggle: (Book) -> Unit,
    val onHaptic: () -> Unit,
    /** True while the tile arrange mode or its menu is up; hides the tab bar like other menus. */
    val onMenuVisibleChange: (Boolean) -> Unit,
    val onFolderClick: (LibraryFolder) -> Unit,
    val onFolderRename: (LibraryFolder) -> Unit,
    val onFolderDelete: (LibraryFolder) -> Unit,
    val onFolderSetCover: (LibraryFolder) -> Unit,
    val onFolderRemoveCover: (LibraryFolder) -> Unit,
    val onFolderMove: (LibraryFolder) -> Unit,
    /** Commits a drag with the new order of [books]' ids; null turns dragging off. */
    val onReorder: ((List<String>) -> Unit)?,
    val onAddBook: () -> Unit,
    val chrome: TileShelfChrome
)
