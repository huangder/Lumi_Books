package com.huangder.lumibooks.ui.bookshelf

import com.huangder.lumibooks.ui.NewFeature

import com.huangder.lumibooks.ui.animation.pagePushToolbarItem
import com.huangder.lumibooks.ui.icons.ControlIcon

import com.huangder.lumibooks.ui.components.lumiCardSurface
import androidx.compose.ui.draw.shadow
import com.huangder.lumibooks.ui.animation.lumiPressable
import com.huangder.lumibooks.ui.components.lumiPressTint
import com.huangder.lumibooks.ui.theme.AppRadius
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.huangder.lumibooks.ui.components.LocalCollapsingPageTopInset
import com.huangder.lumibooks.ui.components.CollapsingPageScaffold

import com.huangder.lumibooks.ui.components.AppDialogAction
import com.huangder.lumibooks.ui.components.AppDialogActionRole
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import com.huangder.lumibooks.ui.icons.directionalIcon
import com.huangder.lumibooks.ui.icons.AppIcons

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import com.huangder.lumibooks.ui.animation.VisualMotion.tween
import com.huangder.lumibooks.ui.animation.VisualMotion.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.huangder.lumibooks.ui.theme.AppRoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.hilt.navigation.compose.hiltViewModel
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookDeleteMode
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.FolderMoveResult
import com.huangder.lumibooks.domain.model.LibraryTag
import com.huangder.lumibooks.domain.model.LibraryFolder
import com.huangder.lumibooks.ui.components.ConfigurableActivityBack
import com.huangder.lumibooks.ui.components.CloudAwareBookDeleteDialog
import com.huangder.lumibooks.ui.components.ConfigurableBackHandler
import com.huangder.lumibooks.ui.components.EditInputDialog
import com.huangder.lumibooks.ui.components.LiquidGlassAlertDialog
import com.huangder.lumibooks.ui.components.LiquidGlassButton
import com.huangder.lumibooks.ui.components.LiquidGlassDialog
import com.huangder.lumibooks.ui.components.LiquidGlassDialogHost
import com.huangder.lumibooks.ui.components.LiquidGlassIconButton
import com.huangder.lumibooks.ui.components.ProvideLiquidGlassBackdrop
import com.huangder.lumibooks.ui.home.HomeViewModel
import com.huangder.lumibooks.ui.theme.AppColors
import com.huangder.lumibooks.ui.theme.AppSpace
import com.huangder.lumibooks.ui.theme.AppType
import com.huangder.lumibooks.ui.theme.EBookReaderTheme
import com.huangder.lumibooks.ui.theme.rememberLiquidGlassCapability
import com.huangder.lumibooks.ui.theme.effectiveAppTheme
import com.huangder.lumibooks.ui.theme.KaiTi
import com.huangder.lumibooks.ui.theme.LocalAppTheme
import com.huangder.lumibooks.ui.theme.resolveAppFontFamily
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import com.huangder.lumibooks.ui.animation.finishWithPush

@AndroidEntryPoint
class BookshelfCategoriesActivity : ComponentActivity() {
    private var systemDarkMode by mutableStateOf(false)

    @Inject
    lateinit var dataStoreManager: DataStoreManager

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.huangder.lumibooks.util.LocaleHelper.applyLanguage(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        systemDarkMode = resources.configuration.isNightModeEnabled()

        val launchTheme = com.huangder.lumibooks.util.LaunchThemeController.themeSnapshot(this)
        setContent {
            val appTheme by dataStoreManager.appTheme.collectAsState(initial = launchTheme.appTheme)
            val appAccentColor by dataStoreManager.appAccentColor.collectAsState(initial = launchTheme.appAccentColor)
            val appFontSize by dataStoreManager.appFontSize.collectAsState(initial = launchTheme.appFontSize)
            val globalFontMode by dataStoreManager.globalFontMode.collectAsState(initial = launchTheme.globalFontMode)
            val liquidGlassTransparency by dataStoreManager.liquidGlassTransparency.collectAsState(initial = launchTheme.liquidGlassTransparency)
            val liquidGlassHdrHighlightEnabled by dataStoreManager.liquidGlassHdrHighlightEnabled.collectAsState(initial = launchTheme.liquidGlassHdrHighlightEnabled)
            val darkMode by dataStoreManager.darkMode.collectAsState(initial = launchTheme.darkMode)
            val eInkMode by dataStoreManager.eInkModeEnabled.collectAsState(initial = launchTheme.eInkModeEnabled)
            val predictiveBackEnabled by dataStoreManager.predictiveBackEnabled.collectAsState(initial = launchTheme.predictiveBackEnabled)
            val isDark = if (eInkMode) false else when (darkMode) {
                "dark" -> true
                "light" -> false
                else -> systemDarkMode
            }
            val capability = rememberLiquidGlassCapability(eInkMode, LocalView.current)
            val effectiveTheme = effectiveAppTheme(appTheme, capability)
            val motion by dataStoreManager.motionPreference.collectAsState(initial = launchTheme.motionPreference)
            val menuAnimationStyleValue by dataStoreManager.menuAnimationStyle.collectAsState(initial = launchTheme.menuAnimationStyle)
            val liquidGlassStyle by dataStoreManager.liquidGlassStyle
                .collectAsState(initial = launchTheme.liquidGlassStyle)
            val liquidGlassSamplingQuality by dataStoreManager.liquidGlassSamplingQuality
                .collectAsState(initial = launchTheme.liquidGlassSamplingQuality)
            val reduceTransparencyEnabled by dataStoreManager.reduceTransparencyEnabled
                .collectAsState(initial = launchTheme.reduceTransparencyEnabled)
            EBookReaderTheme(
                liquidGlassStyle = liquidGlassStyle,
                liquidGlassSamplingQuality = liquidGlassSamplingQuality,
                reduceTransparencyEnabled = reduceTransparencyEnabled,
                menuAnimationStyle = com.huangder.lumibooks.domain.model.MenuAnimationStyle.fromStoredValue(menuAnimationStyleValue),
                motionPreference = com.huangder.lumibooks.ui.theme.MotionPreference.fromStoredValue(motion),
                darkTheme = isDark,
                dynamicColor = effectiveTheme == "material3",
                appTheme = appTheme,
                lumiBackgroundScene = com.huangder.lumibooks.ui.theme.LumiBackgroundScene.SECONDARY,
                themePageGroup = com.huangder.lumibooks.ui.theme.AppPageGroup.LIBRARY,
                appAccentColor = appAccentColor,
                liquidGlassTransparency = liquidGlassTransparency,
                liquidGlassHdrHighlightEnabled = liquidGlassHdrHighlightEnabled && !eInkMode,
                eInkMode = eInkMode,
                appFontSize = appFontSize,
                globalFontMode = globalFontMode
            ) {
                ConfigurableActivityBack(
                    predictiveBackEnabled = predictiveBackEnabled,
                    onBack = { finishWithPush() }
                )
                Surface(modifier = Modifier.fillMaxSize(), color = AppColors.PageBg) {
                    LiquidGlassDialogHost(modifier = Modifier.fillMaxSize()) {
                        BookshelfCategoriesScreen(
                            onTargetSelected = { target ->
                                startActivity(
                                    BookshelfCategoryBooksActivity.createIntent(
                                        this@BookshelfCategoriesActivity,
                                        target
                                    )
                                )
                            },
                            onFolderSelected = { folder ->
                                // Custom folders are part of the hierarchical main bookshelf.
                                // Return to that screen with the requested path instead of opening
                                // the flat category view used by built-in filters and tags.
                                startActivity(
                                    Intent(
                                        this@BookshelfCategoriesActivity,
                                        com.huangder.lumibooks.MainActivity::class.java
                                    )
                                        .putExtra(
                                            com.huangder.lumibooks.MainActivity.EXTRA_OPEN_DESTINATION,
                                            com.huangder.lumibooks.MainActivity.DESTINATION_BOOKSHELF
                                        )
                                        .putExtra(
                                            com.huangder.lumibooks.MainActivity.EXTRA_OPEN_FOLDER_ID,
                                            folder.id
                                        )
                                        .addFlags(
                                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        )
                                )
                                finish()
                            },
                            onBack = { finishWithPush() }
                        )
                    }
                }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        systemDarkMode = newConfig.isNightModeEnabled()
    }

    private fun Configuration.isNightModeEnabled(): Boolean =
        (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
}

internal sealed interface BookshelfCategoryTarget {
    val title: String

    data class All(override val title: String) : BookshelfCategoryTarget
    data class EpubMobi(override val title: String) : BookshelfCategoryTarget
    data class Pdf(override val title: String) : BookshelfCategoryTarget
    data class Markdown(override val title: String) : BookshelfCategoryTarget
    data class Txt(override val title: String) : BookshelfCategoryTarget
    data class Comic(override val title: String) : BookshelfCategoryTarget
    data class Favorites(override val title: String) : BookshelfCategoryTarget
    data class Tag(val id: String, override val title: String) : BookshelfCategoryTarget
    data class Folder(val id: String, override val title: String) : BookshelfCategoryTarget
}

private data class CategoryRowModel(
    val target: BookshelfCategoryTarget,
    val count: Int,
    val icon: ImageVector
)

@Composable
private fun BookshelfCategoriesScreen(
    onTargetSelected: (BookshelfCategoryTarget) -> Unit,
    onFolderSelected: (LibraryFolder) -> Unit,
    onBack: () -> Unit,
    compactPanel: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiState by viewModel.uiState.collectAsState()
    val tagsById = remember(uiState.tags) { uiState.tags.associateBy { it.id } }
    val visibleBookIds = remember(uiState.books) { uiState.books.mapTo(HashSet()) { it.id } }
    val tagIdsByBook = remember(uiState.bookTagLinks, tagsById, visibleBookIds) {
        uiState.bookTagLinks.filter { it.bookId in visibleBookIds }.groupBy { it.bookId }
            .mapValues { (_, links) -> links.flatMapTo(mutableSetOf()) { it.effectiveTagIds(tagsById) } }
    }
    var managedFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var renameFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var deleteFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var relocateFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var folderCoverTarget by remember { mutableStateOf<LibraryFolder?>(null) }
    val folderCoverPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val folder = folderCoverTarget
        folderCoverTarget = null
        if (uri != null && folder != null) viewModel.updateFolderCover(folder, uri)
    }
    val allTitle = stringResource(R.string.filter_all)
    val epubMobiTitle = stringResource(R.string.filter_epub_mobi)
    val favoritesTitle = stringResource(R.string.filter_favorites)
    val rows = buildList {
        add(CategoryRowModel(BookshelfCategoryTarget.All(allTitle), uiState.books.size, AppIcons.BookOpen))
        add(
            CategoryRowModel(
                BookshelfCategoryTarget.EpubMobi(epubMobiTitle),
                uiState.books.count(Book::isEpubMobi),
                AppIcons.FolderOpen
            )
        )
        add(CategoryRowModel(BookshelfCategoryTarget.Pdf("PDF"), uiState.books.count { it.format == BookFormat.PDF }, AppIcons.FileText))
        add(CategoryRowModel(BookshelfCategoryTarget.Markdown("Markdown"), uiState.books.count { it.format == BookFormat.MARKDOWN }, AppIcons.FileText))
        add(CategoryRowModel(BookshelfCategoryTarget.Txt("TXT"), uiState.books.count { it.format == BookFormat.TXT }, AppIcons.FileText))
        add(
            CategoryRowModel(
                BookshelfCategoryTarget.Comic(stringResource(R.string.format_cbz)),
                uiState.books.count { it.format == BookFormat.CBZ },
                AppIcons.FileText
            )
        )
        add(CategoryRowModel(BookshelfCategoryTarget.Favorites(favoritesTitle), uiState.books.count { it.isFavorite }, AppIcons.Heart.regular))
    }
    CategoryListPage(
        categories = rows,
        tags = uiState.tags,
        tagIdsByBook = tagIdsByBook,
        folders = uiState.folders,
        folderBookCounts = folderBookCounts(uiState.folders, uiState.bookFolderLinks.filter { it.bookId in visibleBookIds }),
        onBack = onBack,
        onTargetSelected = onTargetSelected,
        onFolderSelected = onFolderSelected,
        compactPanel = compactPanel,
        onFolderLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            managedFolder = it
        }
    )

    managedFolder?.let { folder ->
        FolderActionsSheet(
            folder = folder,
            onDismiss = { managedFolder = null },
            onRename = {
                managedFolder = null
                renameFolder = folder
            },
            onSetCover = {
                managedFolder = null
                folderCoverTarget = folder
                runCatching { folderCoverPicker.launch("image/*") }
                    .onFailure {
                        folderCoverTarget = null
                        Toast.makeText(
                            context,
                            it.message ?: context.getString(R.string.image_picker_open_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            },
            onRemoveCover = {
                managedFolder = null
                viewModel.removeFolderCover(folder)
            },
            onMove = {
                managedFolder = null
                relocateFolder = folder
            },
            onDelete = {
                managedFolder = null
                deleteFolder = folder
            }
        )
    }
    LaunchedEffect(uiState.folderMessage) {
        val message = uiState.folderMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearFolderMessage()
    }

    renameFolder?.let { folder ->
        FolderNameDialog(
            title = stringResource(R.string.rename_folder),
            initialName = folder.name,
            onDismiss = { renameFolder = null },
            onConfirm = { name ->
                viewModel.renameFolder(folder.id, name) { renamed ->
                    if (renamed) renameFolder = null
                }
            }
        )
    }

    relocateFolder?.let { folder ->
        FolderRelocationSheet(
            folders = uiState.folders,
            sourceFolder = folder,
            onDismiss = { relocateFolder = null },
            onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
            onMove = { targetParentId ->
                viewModel.moveFolder(folder.id, targetParentId) { result ->
                    if (result == FolderMoveResult.Success) relocateFolder = null
                }
            }
        )
    }

    deleteFolder?.let { folder ->
        val count = folderBookCounts(uiState.folders, uiState.bookFolderLinks)[folder.id] ?: 0
        LiquidGlassAlertDialog(
            onDismissRequest = { deleteFolder = null },
            titleText = stringResource(R.string.delete_folder_title, folder.name),
            text = { Text(stringResource(R.string.delete_folder_confirm, count)) },
            actions = listOf(
                AppDialogAction(
                    text = stringResource(R.string.delete),
                    onClick = {
                        viewModel.deleteFolder(folder.id)
                        deleteFolder = null
                    },
                    role = AppDialogActionRole.Destructive,
                    tintedColor = AppColors.Destructive
                ),
                AppDialogAction(
                    text = stringResource(R.string.cancel),
                    onClick = { deleteFolder = null },
                    role = AppDialogActionRole.Cancel
                )
            ))
    }
}

@Composable
internal fun BookshelfCategoriesMenuContent(
    viewModel: HomeViewModel,
    onDismiss: () -> Unit,
    onTargetSelected: (BookshelfCategoryTarget) -> Unit,
    onFolderSelected: (LibraryFolder) -> Unit
) {
    BookshelfCategoriesScreen(
        onTargetSelected = onTargetSelected,
        onFolderSelected = onFolderSelected,
        onBack = onDismiss,
        compactPanel = true,
        viewModel = viewModel
    )
}

@Composable
internal fun BookshelfCategoryBooksRoute(
    selectedTarget: BookshelfCategoryTarget,
    onBack: () -> Unit,
    onOpenBook: (Book) -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val tagsById = remember(uiState.tags) { uiState.tags.associateBy { it.id } }
    val visibleBookIds = remember(uiState.books) { uiState.books.mapTo(HashSet()) { it.id } }
    val tagIdsByBook = remember(uiState.bookTagLinks, tagsById, visibleBookIds) {
        uiState.bookTagLinks.filter { it.bookId in visibleBookIds }.groupBy { it.bookId }
            .mapValues { (_, links) -> links.flatMapTo(mutableSetOf()) { it.effectiveTagIds(tagsById) } }
    }
    val tagNamesByBook = remember(uiState.tags, uiState.bookTagLinks) {
        val names = uiState.tags.associate { it.id to it.name }
        uiState.bookTagLinks.groupBy { it.bookId }
            .mapValues { (_, links) -> links.mapNotNull { names[it.tagId] } }
    }
    val selectedBooks = remember(
        selectedTarget,
        uiState.books,
        uiState.folders,
        uiState.bookFolderLinks,
        tagIdsByBook
    ) {
        when (selectedTarget) {
            is BookshelfCategoryTarget.All -> uiState.books
            is BookshelfCategoryTarget.EpubMobi -> uiState.books.filter(Book::isEpubMobi)
            is BookshelfCategoryTarget.Pdf -> uiState.books.filter { it.format == BookFormat.PDF }
            is BookshelfCategoryTarget.Markdown -> uiState.books.filter { it.format == BookFormat.MARKDOWN }
            is BookshelfCategoryTarget.Txt -> uiState.books.filter { it.format == BookFormat.TXT }
            is BookshelfCategoryTarget.Comic -> uiState.books.filter { it.format == BookFormat.CBZ }
            is BookshelfCategoryTarget.Favorites -> uiState.books.filter { it.isFavorite }
            is BookshelfCategoryTarget.Tag -> uiState.books.filter {
                selectedTarget.id in tagIdsByBook[it.id].orEmpty()
            }
            is BookshelfCategoryTarget.Folder -> booksInFolderTree(
                books = uiState.books,
                links = uiState.bookFolderLinks,
                folders = uiState.folders,
                folderId = selectedTarget.id
            )
        }
    }
    LaunchedEffect(uiState.folderMessage) {
        val message = uiState.folderMessage ?: return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.clearFolderMessage()
    }

    CategoryBooksPage(
        title = selectedTarget.title,
        books = selectedBooks,
        tagNamesByBook = tagNamesByBook,
        syncedBookIds = uiState.syncedBookIds,
        layoutMode = com.huangder.lumibooks.domain.model.BookshelfLayout.conventional(uiState.bookshelfLayoutMode),
        isLoading = uiState.isLoading,
        tags = uiState.tags,
        tagIdsByBook = tagIdsByBook,
        onBack = onBack,
        onOpenBook = onOpenBook,
        viewModel = viewModel
    )
}

@Composable
private fun CategoryListPage(
    categories: List<CategoryRowModel>,
    tags: List<LibraryTag>,
    tagIdsByBook: Map<String, Set<String>>,
    folders: List<LibraryFolder>,
    folderBookCounts: Map<String, Int>,
    onBack: () -> Unit,
    onTargetSelected: (BookshelfCategoryTarget) -> Unit,
    onFolderSelected: (LibraryFolder) -> Unit,
    onFolderLongClick: (LibraryFolder) -> Unit,
    compactPanel: Boolean = false
) {
    var collapsedFolderIds by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val folderRows = remember(folders, collapsedFolderIds) {
        flattenFolderTree(folders, collapsedFolderIds.toSet())
    }
    val toggleFolderCollapse: (LibraryFolder) -> Unit = { folder ->
        collapsedFolderIds = if (folder.id in collapsedFolderIds) {
            collapsedFolderIds - folder.id
        } else {
            collapsedFolderIds + folder.id
        }
    }
    val listContent: @Composable () -> Unit = {
        LazyColumn(
            contentPadding = PaddingValues(start = AppSpace.lg, end = AppSpace.lg,
                top = (if (compactPanel) 0.dp else LocalCollapsingPageTopInset.current) + AppSpace.md, bottom = AppSpace.md),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (compactPanel) {
                item {
                    CategoryGroup(stringResource(R.string.bookshelf_builtin_categories)) {
                        categories.forEachIndexed { index, row ->
                            if (index > 0) CategoryRowDivider()
                            CategoryRow(row.target.title, row.count, row.icon, compact = true,
                                onClick = { onTargetSelected(row.target) })
                        }
                    }
                }
                item {
                    CategoryGroup(stringResource(R.string.bookshelf_custom_categories)) {
                        if (folderRows.isEmpty()) {
                            Text(stringResource(R.string.no_custom_categories), color = AppColors.TextSecondary,
                                fontSize = AppType.BodySmall, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                        } else folderRows.forEachIndexed { index, row ->
                            if (index > 0) CategoryRowDivider()
                            CategoryRow(
                                title = row.folder.name,
                                count = folderBookCounts[row.folder.id] ?: 0,
                                icon = AppIcons.Folder,
                                linked = row.folder.storageDocumentUri != null,
                                startIndent = (row.depth * 16).dp,
                                disclosure = if (row.hasChildren) CategoryDisclosure(
                                    expanded = row.folder.id !in collapsedFolderIds,
                                    onToggle = { toggleFolderCollapse(row.folder) }
                                ) else null,
                                reserveDisclosureSpace = true,
                                compact = true,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = spring(stiffness = 400f),
                                    placementSpec = spring(stiffness = 400f, visibilityThreshold = IntOffset(1, 1)),
                                    fadeOutSpec = spring(stiffness = 400f)
                                ),
                                onClick = { onFolderSelected(row.folder) },
                                onLongClick = { onFolderLongClick(row.folder) }
                            )
                        }
                    }
                }
                item {
                    CategoryGroup(stringResource(R.string.bookshelf_user_tags)) {
                        if (tags.isEmpty()) {
                            Text(stringResource(R.string.no_tags), color = AppColors.TextSecondary,
                                fontSize = AppType.BodySmall, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                        } else tags.forEachIndexed { index, tag ->
                            if (index > 0) CategoryRowDivider()
                            CategoryRow(
                                tag.name,
                                tagIdsByBook.values.count { tag.id in it },
                                AppIcons.Tag,
                                compact = true,
                                onClick = { onTargetSelected(BookshelfCategoryTarget.Tag(tag.id, tag.name)) }
                            )
                        }
                    }
                }
            } else {
            item {
                CategorySectionTitle(stringResource(R.string.bookshelf_builtin_categories))
            }
            items(categories, key = { "category_${it.target}" }) { row ->
                CategoryRow(
                    title = row.target.title,
                    count = row.count,
                    icon = row.icon,
                    onClick = { onTargetSelected(row.target) }
                )
            }
            item {
                CategorySectionTitle(
                    text = stringResource(R.string.bookshelf_custom_categories),
                    modifier = Modifier.padding(top = 18.dp)
                )
            }
            if (folderRows.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_custom_categories),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.BodySmall,
                        modifier = Modifier.padding(vertical = AppSpace.md)
                    )
                }
            } else {
                items(folderRows, key = { "folder_${it.folder.id}" }) { row ->
                    CategoryRow(
                        title = row.folder.name,
                        count = folderBookCounts[row.folder.id] ?: 0,
                        icon = AppIcons.Folder,
                        linked = row.folder.storageDocumentUri != null,
                        startIndent = (row.depth * 20).dp,
                        disclosure = if (row.hasChildren) {
                            CategoryDisclosure(
                                expanded = row.folder.id !in collapsedFolderIds,
                                onToggle = { toggleFolderCollapse(row.folder) }
                            )
                        } else {
                            null
                        },
                        reserveDisclosureSpace = true,
                        modifier = Modifier.animateItem(
                            fadeInSpec = spring(stiffness = 400f),
                            placementSpec = spring(stiffness = 400f, visibilityThreshold = IntOffset(1, 1)),
                            fadeOutSpec = spring(stiffness = 400f)
                        ),
                        onClick = { onFolderSelected(row.folder) },
                        onLongClick = { onFolderLongClick(row.folder) }
                    )
                }
            }
            item {
                CategorySectionTitle(
                    text = stringResource(R.string.bookshelf_user_tags),
                    modifier = Modifier.padding(top = 18.dp)
                )
            }
            if (tags.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.no_tags),
                        color = AppColors.TextSecondary,
                        fontSize = AppType.BodySmall,
                        modifier = Modifier.padding(vertical = AppSpace.md)
                    )
                }
            } else {
                items(tags, key = { "tag_${it.id}" }) { tag ->
                    CategoryRow(
                        title = tag.name,
                        count = tagIdsByBook.values.count { tag.id in it },
                        icon = AppIcons.Tag,
                        onClick = {
                            onTargetSelected(BookshelfCategoryTarget.Tag(tag.id, tag.name))
                        }
                    )
                }
            }
            }
        }
    }
    if (compactPanel) {
        Column(Modifier.fillMaxSize().background(AppColors.PageBg)) {
            CategoriesPageHeader(stringResource(R.string.bookshelf_categories_title), onBack,
                closeButton = true, compactPanel = true)
            listContent()
        }
    } else {
        CollapsingPageScaffold(
            drawContentBehindHeader = true,
            title = stringResource(R.string.bookshelf_categories_title),
            onBack = onBack,
            modifier = Modifier.background(AppColors.PageBg),
            actions = { com.huangder.lumibooks.edition.EditionTagManagementButton(com.huangder.lumibooks.domain.model.TagTypes.BOOK, toolbar = true) }
        ) { listContent() }
    }
}

@Composable
private fun CategoriesPageHeader(
    title: String,
    onBack: () -> Unit,
    closeButton: Boolean = false,
    compactPanel: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compactPanel) 24.dp else AppSpace.lg,
                vertical = if (compactPanel) 24.dp else 12.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassIconButton(
            imageVector = if (closeButton) AppIcons.X else directionalIcon(AppIcons.ArrowLeft, AppIcons.ArrowRight),
            contentDescription = stringResource(if (closeButton) R.string.close else R.string.back),
            onClick = onBack,
            modifier = Modifier.pagePushToolbarItem(),
            settingsBackButton = !compactPanel
        )
        Spacer(Modifier.width(20.dp))
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = AppType.Section,
            fontWeight = FontWeight.Bold,
            fontFamily = resolveAppFontFamily(KaiTi),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        com.huangder.lumibooks.edition.EditionTagManagementButton(com.huangder.lumibooks.domain.model.TagTypes.BOOK, modifier = Modifier.pagePushToolbarItem())
    }
}

@Composable
private fun CategorySectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = AppColors.TextSecondary,
        fontSize = AppType.Footnote,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(bottom = 4.dp)
    )
}

@Composable
private fun CategoryGroup(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    // Same card language as GroupedCard (radius, soft shadow, outline), sized for the side panel.
    val shape = AppRoundedCornerShape(AppRadius.lg)
    Column(
        modifier = Modifier.fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow)
            .clip(shape)
            .lumiCardSurface(shape = shape)
    ) {
        CategorySectionTitle(title, Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp))
        content()
    }
}

@Composable
private fun CategoryRowDivider() {
    com.huangder.lumibooks.ui.components.GroupedRowDivider(startInset = 40.dp)
}

@Composable
private fun CategoryRow(
    title: String,
    count: Int,
    icon: ImageVector,
    linked: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    startIndent: Dp = 0.dp,
    disclosure: CategoryDisclosure? = null,
    reserveDisclosureSpace: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val compactRowHeight = maxOf(46f, 42f * androidx.compose.ui.platform.LocalDensity.current.fontScale).dp
    val interaction = remember { MutableInteractionSource() }
    if (compact) {
        val rowModifier = modifier
            .padding(start = startIndent)
            .fillMaxWidth()
            .height(compactRowHeight)
            .lumiPressTint(interaction)
            .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick)
        CategoryRowContent(title, count, icon, linked, disclosure, reserveDisclosureSpace, rowModifier, compact)
    } else {
        // One light content card per row (no per-row glass: cheap with many folders), with the
        // shared press tint and a slight press scale.
        val shape = AppRoundedCornerShape(AppRadius.lg)
        Box(
            modifier
                .padding(start = startIndent)
                .fillMaxWidth()
                .height(maxOf(60f, 56f * androidx.compose.ui.platform.LocalDensity.current.fontScale).dp)
                .lumiPressable(interaction, pressedScale = .98f, pressedAlpha = 1f)
                .shadow(6.dp, shape, ambientColor = AppColors.CardShadow, spotColor = AppColors.CardShadow)
                .clip(shape)
                .lumiCardSurface(shape = shape)
                .lumiPressTint(interaction)
                .combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick)
        ) {
            CategoryRowContent(title, count, icon, linked, disclosure, reserveDisclosureSpace, Modifier.fillMaxSize(), compact)
        }
    }
}

@Composable
private fun CategoryRowContent(
    title: String,
    count: Int,
    icon: ImageVector,
    linked: Boolean,
    disclosure: CategoryDisclosure?,
    reserveDisclosureSpace: Boolean,
    modifier: Modifier,
    compact: Boolean
) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = if (compact) 12.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                disclosure != null -> CategoryDisclosureButton(disclosure)
                reserveDisclosureSpace -> Spacer(Modifier.width(CategoryDisclosureSlot))
            }
            Icon(icon, null, tint = AppColors.TextSecondary, modifier = Modifier.size(if (compact) 18.dp else 22.dp))
            Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = if (compact) AppType.BodySmall else AppType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (linked) {
                Icon(
                    imageVector = AppIcons.Link,
                    contentDescription = stringResource(R.string.folder_storage_linked),
                    tint = AppColors.Accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = stringResource(R.string.bookshelf_category_book_count, count),
                color = AppColors.TextSecondary,
                fontSize = AppType.Caption,
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                directionalIcon(AppIcons.CaretRight, AppIcons.CaretLeft),
                null,
                tint = AppColors.TextSecondary,
                modifier = Modifier.size(if (compact) 17.dp else 20.dp)
            )
        }
}

/** 自定义分类里父文件夹的折叠开关状态。 */
private data class CategoryDisclosure(
    val expanded: Boolean,
    val onToggle: () -> Unit
)

private val CategoryDisclosureSlot = 44.dp

@Composable
private fun CategoryDisclosureButton(disclosure: CategoryDisclosure) {
    val rotation by animateFloatAsState(
        targetValue = if (disclosure.expanded) 0f else -90f,
        animationSpec = tween(160),
        label = "categoryFolderArrow"
    )
    Box(
        modifier = Modifier
            .size(CategoryDisclosureSlot)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = disclosure.onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        ControlIcon(
            imageVector = AppIcons.CaretDown,
            contentDescription = stringResource(
                if (disclosure.expanded) R.string.category_folder_collapse
                else R.string.category_folder_expand
            ),
            tint = AppColors.TextSecondary,
            modifier = Modifier
                .size(19.dp)
                .graphicsLayer { rotationZ = rotation }
        )
    }
}

@Composable
private fun CategoryBooksPage(
    title: String,
    books: List<Book>,
    tagNamesByBook: Map<String, List<String>>,
    syncedBookIds: Set<String>,
    layoutMode: Int,
    isLoading: Boolean,
    tags: List<LibraryTag>,
    tagIdsByBook: Map<String, Set<String>>,
    onBack: () -> Unit,
    onOpenBook: (Book) -> Unit,
    viewModel: HomeViewModel
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val contextMenuState = rememberBookContextMenuState()
    val exportBooks = rememberBookExportAction()
    var isEditing by remember { mutableStateOf(false) }
    var selectedBookIds by remember { mutableStateOf(emptySet<String>()) }
    var expandedListBookId by remember { mutableStateOf<String?>(null) }
    var deletingBookIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingDeleteBooks by remember { mutableStateOf(emptyList<Book>()) }
    var pendingDeleteMode by remember { mutableStateOf(BookDeleteMode.LOCAL_ONLY) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchTagSheet by remember { mutableStateOf(false) }
    var metadataRepairBookIds by remember { mutableStateOf<Set<String>?>(null) }
    var showBatchMoveSheet by remember { mutableStateOf(false) }
    var tagTargetBook by remember { mutableStateOf<Book?>(null) }
    var editingBook by remember { mutableStateOf<Book?>(null) }
    var coverTargetBook by remember { mutableStateOf<Book?>(null) }
    var coverSourceBook by remember { mutableStateOf<Book?>(null) }
    var moveTargetBook by remember { mutableStateOf<Book?>(null) }
    var pendingCrossStorageMove by remember { mutableStateOf<PendingCrossStorageBookMove?>(null) }
    var pendingArchiveBookId by remember { mutableStateOf<String?>(null) }
    val operationState by viewModel.uiState.collectAsState()
    LaunchedEffect(operationState.importMessage, operationState.error) {
        val message = operationState.error ?: operationState.importMessage
        if (message != null) {
            val text = if (operationState.error == null && operationState.archiveNoticePending) {
                message + "\n" + context.getString(R.string.archive_book_location_hint)
            } else {
                message
            }
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            if (operationState.error != null) viewModel.clearError() else viewModel.clearImportMessage()
        }
    }
    LaunchedEffect(pendingArchiveBookId) {
        val id = pendingArchiveBookId ?: return@LaunchedEffect
        if (contextMenuState.phase != ContextMenuPhase.Idle) {
            snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
        }
        viewModel.archiveBook(id)
        pendingArchiveBookId = null
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val book = coverTargetBook
        coverTargetBook = null
        if (uri != null && book != null) viewModel.updateCustomCover(book, uri)
    }

    LaunchedEffect(deletingBookIds) {
        if (deletingBookIds.isNotEmpty()) {
            kotlinx.coroutines.delay(350)
            if (contextMenuState.phase != ContextMenuPhase.Idle) {
                snapshotFlow { contextMenuState.phase }.first { it == ContextMenuPhase.Idle }
            }
            viewModel.deleteBooks(pendingDeleteBooks, pendingDeleteMode)
            deletingBookIds = emptySet()
            pendingDeleteBooks = emptyList()
            pendingDeleteMode = BookDeleteMode.LOCAL_ONLY
            selectedBookIds = emptySet()
            isEditing = false
        }
    }
    LaunchedEffect(books) {
        val ids = books.mapTo(mutableSetOf()) { it.id }
        selectedBookIds = selectedBookIds.intersect(ids)
    }
    ConfigurableBackHandler(enabled = isEditing) {
        isEditing = false
        selectedBookIds = emptySet()
    }

    fun completeBookMove(request: PendingCrossStorageBookMove, allowCrossStorageMove: Boolean) {
        viewModel.moveBooksToFolder(
            bookIds = request.bookIds,
            targetFolderId = request.targetFolderId,
            allowCrossStorageMove = allowCrossStorageMove
        ) { success ->
            if (!success) return@moveBooksToFolder
            if (request.isBatch) {
                showBatchMoveSheet = false
                selectedBookIds = emptySet()
                isEditing = false
            } else {
                moveTargetBook = null
            }
            Toast.makeText(
                context,
                context.getString(R.string.folder_move_success, request.bookIds.size, request.targetName),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun requestBookMove(bookIds: Set<String>, targetFolderId: String?, isBatch: Boolean) {
        val targetName = targetFolderId
            ?.let { id -> viewModel.uiState.value.folders.firstOrNull { it.id == id }?.name }
            ?: context.getString(R.string.library_root)
        val request = PendingCrossStorageBookMove(bookIds, targetFolderId, isBatch, targetName)
        if (viewModel.requiresCrossStorageMoveConfirmation(bookIds, targetFolderId)) {
            pendingCrossStorageMove = request
        } else {
            completeBookMove(request, allowCrossStorageMove = false)
        }
    }

    ProvideLiquidGlassBackdrop(null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.PageBg)
        ) {
            CollapsingPageScaffold(
                drawContentBehindHeader = true,
                bottomBarOverlay = true,
                title = title,
                onBack = {
                    if (isEditing) {
                        isEditing = false
                        selectedBookIds = emptySet()
                    } else onBack()
                },
                pinnedContent = {
                    CategoryBooksHeader(
                        bookCount = books.size,
                        isEditing = isEditing,
                        selectedCount = selectedBookIds.size,
                        allSelected = books.isNotEmpty() && books.all { it.id in selectedBookIds },
                        onEditToggle = {
                            isEditing = !isEditing
                            if (!isEditing) selectedBookIds = emptySet()
                        },
                        onSelectAll = {
                            selectedBookIds = if (books.all { it.id in selectedBookIds }) emptySet()
                                else books.mapTo(LinkedHashSet()) { it.id }
                        },
                        modifier = Modifier
                    )
                },
                bottomBar = {
                    com.huangder.lumibooks.ui.components.SelectionActionBar(
                        visible = isEditing,
                        enabled = selectedBookIds.isNotEmpty(),
                        actions = listOf(
                            com.huangder.lumibooks.ui.components.SelectionAction(AppIcons.FolderSimple, stringResource(R.string.move_books)) {
                                showBatchMoveSheet = true
                            },
                            com.huangder.lumibooks.ui.components.SelectionAction(AppIcons.Tag, stringResource(R.string.tag_sheet_title)) {
                                showBatchTagSheet = true
                            },
                            com.huangder.lumibooks.ui.components.SelectionAction(AppIcons.TextT, stringResource(R.string.book_metadata_repair_action)) {
                                metadataRepairBookIds = selectedBookIds.toSet()
                            },
                            com.huangder.lumibooks.ui.components.SelectionAction(AppIcons.DownloadSimple,
                                stringResource(R.string.book_export_action), newFeature = NewFeature.BOOK_EXPORT) {
                                exportBooks(books.filter { it.id in selectedBookIds })
                            },
                            com.huangder.lumibooks.ui.components.SelectionAction(AppIcons.Trash, stringResource(R.string.delete), destructive = true) {
                                pendingDeleteBooks = books.filter { it.id in selectedBookIds }
                                showDeleteConfirm = true
                            }
                        )
                    )
                }
            ) {
                BookshelfCollection(
                    layoutMode = layoutMode,
                    books = books,
                    tagNamesByBook = tagNamesByBook,
                    isLoading = isLoading,
                    deletingBookIds = deletingBookIds,
                    isEditing = isEditing,
                    selectedBookIds = selectedBookIds,
                    contextMenuState = contextMenuState,
                    syncedBookIds = syncedBookIds,
                    downloadStates = viewModel.uiState.value.downloadStates,
                    expandedListBookId = expandedListBookId,
                    topPadding = LocalCollapsingPageTopInset.current + 12.dp,
                    bottomPadding = com.huangder.lumibooks.ui.components.LocalCollapsingPageBottomInset.current + 32.dp,
                    onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onSelectionToggle = { book ->
                        selectedBookIds = if (book.id in selectedBookIds) {
                            selectedBookIds - book.id
                        } else {
                            selectedBookIds + book.id
                        }
                    },
                    onArchive = { viewModel.archiveBook(it.id) },
                    onExpandedBookChange = { expandedListBookId = it },
                    onBookClick = { book, _ -> onOpenBook(book) },
                    onAddBook = {},
                    onEditInfo = { editingBook = it },
                    onBookDetails = { book -> BookDetailsActivity.start(context, book.id) },
                    onMoveToFolder = { book -> moveTargetBook = book },
                    onDelete = {
                        pendingDeleteBooks = listOf(it)
                        showDeleteConfirm = true
                    },
                    onFavorite = { viewModel.updateBook(it.copy(isFavorite = !it.isFavorite)) },
                    onCustomCover = { coverSourceBook = it },
                    onRemoveCustomCover = viewModel::removeCustomCover,
                    onTags = { tagTargetBook = it },
                    onBookmarksNotes = {
                        context.startActivity(
                            Intent(context, BookNotesActivity::class.java).putExtra("bookId", it.id)
                        )
                    },
                    onExportBook = { book ->
                        expandedListBookId = null
                        exportBooks(listOf(book))
                    },
                    showAddBook = false,
                    modifier = Modifier.fillMaxSize()
                )

            }

            BookContextMenuOverlay(
                state = contextMenuState,
                onArchive = { pendingArchiveBookId = it.id },
                onExportBook = { exportBooks(listOf(it)) },
                onDelete = {
                    pendingDeleteBooks = listOf(it)
                    showDeleteConfirm = true
                },
                onFavorite = { viewModel.updateBook(it.copy(isFavorite = !it.isFavorite)) },
                onPin = { viewModel.updateBook(it.copy(isPinned = !it.isPinned)) },
                onCustomCover = { coverSourceBook = it },
                onRemoveCustomCover = viewModel::removeCustomCover,
                onBookmarksNotes = {
                    context.startActivity(
                        Intent(context, BookNotesActivity::class.java).putExtra("bookId", it.id)
                    )
                },
                onTags = { tagTargetBook = it },
                onEditInfo = { editingBook = it },
                onBookDetails = { book -> BookDetailsActivity.start(context, book.id) },
                onToggleReadStatus = { book ->
                    viewModel.updateBook(book.toggleReadStatus())
                },
                onMoveToFolder = { book -> moveTargetBook = book }
            )
        }
    }

    // ── 自定义封面来源选择（选择图片 / 网络搜索） ──
    coverSourceBook?.let { sourceBook ->
        CustomCoverSourceSheet(
            book = sourceBook,
            onDismiss = { coverSourceBook = null },
            onPickImage = {
                coverSourceBook = null
                coverTargetBook = sourceBook
                runCatching { coverPicker.launch("image/*") }
            },
            onWebSearch = {
                coverSourceBook = null
                runCatching {
                    CoverSearchActivity.start(context, sourceBook.id, sourceBook.title)
                }
            }
        )
    }

    tagTargetBook?.let { book ->
        BookTagBottomSheet(
            bookId = book.id,
            tags = tags,
            selectedTagIds = tagIdsByBook[book.id].orEmpty(),
            onDismiss = { tagTargetBook = null },
            onTagCheckedChange = { tag, checked -> viewModel.setBookTag(book.id, tag.id, checked) },
            onCreateTag = { name, parentId ->
                viewModel.createAndAssignTag(book.id, name, parentId)
            },
            onDeleteTag = { tag, deleteChildren ->
                viewModel.deleteTag(tag.id, deleteChildren)
            }
        )
    }
    metadataRepairBookIds?.let { bookIds ->
        BookMetadataRepairSheet(bookIds, viewModel, onDismiss = { metadataRepairBookIds = null })
    }

    if (showBatchTagSheet) {
        BatchBookTagSheet(
            bookIds = selectedBookIds,
            tags = tags,
            selectedBookCount = selectedBookIds.size,
            onDismiss = { showBatchTagSheet = false },
            onCreateTag = { name ->
                viewModel.createAndAssignTagToBooks(selectedBookIds, name)
            },
            onApply = { tagIds ->
                tagIds.forEach { viewModel.addTagToBooks(selectedBookIds, it) }
                showBatchTagSheet = false
            }
        )
    }
    if (showBatchMoveSheet) {
        FolderMoveSheet(
            folders = viewModel.uiState.value.folders,
            selectedBookCount = selectedBookIds.size,
            sourceFolderId = "__mixed_category__",
            onDismiss = { showBatchMoveSheet = false },
            onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
            onMove = { targetFolderId ->
                requestBookMove(selectedBookIds, targetFolderId, isBatch = true)
            }
        )
    }
    moveTargetBook?.let { targetBook ->
        val sourceFolderId = viewModel.uiState.value.bookFolderLinks
            .firstOrNull { it.bookId == targetBook.id }?.folderId
        FolderMoveSheet(
            folders = viewModel.uiState.value.folders,
            selectedBookCount = 1,
            sourceFolderId = sourceFolderId,
            onDismiss = { moveTargetBook = null },
            onCreateFolder = { name, parentId -> viewModel.createFolder(name, parentId) },
            onMove = { targetFolderId ->
                requestBookMove(setOf(targetBook.id), targetFolderId, isBatch = false)
            }
        )
    }
    pendingCrossStorageMove?.let { request ->
        LiquidGlassAlertDialog(
            onDismissRequest = { pendingCrossStorageMove = null },
            titleText = stringResource(R.string.folder_cross_storage_confirmation_title),
            text = { Text(stringResource(R.string.folder_cross_storage_confirmation_message)) },
            actions = listOf(
                AppDialogAction(
                    text = stringResource(R.string.confirm),
                    onClick = {
                        pendingCrossStorageMove = null
                        completeBookMove(request, allowCrossStorageMove = true)
                    },
                    role = AppDialogActionRole.Primary
                ),
                AppDialogAction(
                    text = stringResource(R.string.cancel),
                    onClick = { pendingCrossStorageMove = null },
                    role = AppDialogActionRole.Cancel
                )
            ))
    }
    editingBook?.let { book ->
        LiquidGlassDialog(
            onDismissRequest = { editingBook = null },
            backgroundScrimColor = Color.Transparent,
            fallbackBlurRadius = 18.dp,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            EditInputDialog(
                title = stringResource(R.string.edit_book_info),
                fields = listOf(
                    Triple(stringResource(R.string.book_title_label), "", book.title),
                    Triple(stringResource(R.string.book_author_label), "", book.author)
                ),
                onBack = { editingBook = null },
                onConfirm = { values ->
                    viewModel.updateBook(
                        book.copy(
                            title = values.getOrElse(0) { book.title },
                            author = values.getOrElse(1) { book.author }
                        )
                    )
                    editingBook = null
                }
            )
        }
    }
    if (showDeleteConfirm) {
        val targets = pendingDeleteBooks.ifEmpty {
            books.filter { it.id in selectedBookIds }
        }
        CloudAwareBookDeleteDialog(
            bookCount = targets.size,
            hasRemoteBooks = targets.any { it.remoteFileName != null },
            hasLocalCopies = targets.any { !it.isCloudOnly },
            onDismiss = {
                showDeleteConfirm = false
                pendingDeleteBooks = emptyList()
            },
            onDelete = { mode ->
                if (mode == BookDeleteMode.CLOUD_ONLY) {
                    // The books stay in the category, so nothing fades out.
                    viewModel.deleteBooks(targets, mode)
                    pendingDeleteBooks = emptyList()
                    selectedBookIds = emptySet()
                    isEditing = false
                } else {
                    pendingDeleteMode = mode
                    pendingDeleteBooks = targets
                    deletingBookIds = targets.mapTo(mutableSetOf()) { it.id }
                }
                showDeleteConfirm = false
            }
        )
    }
}

@Composable
private fun CategoryBooksHeader(
    bookCount: Int,
    isEditing: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    onEditToggle: () -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    com.huangder.lumibooks.ui.components.SelectionHeader(
        summary = stringResource(R.string.bookshelf_category_book_count, bookCount),
        isEditing = isEditing,
        selectedCount = selectedCount,
        allSelected = allSelected,
        onEditToggle = onEditToggle,
        onSelectAll = onSelectAll,
        modifier = modifier,
        showEdit = bookCount > 0
    )
}
