package com.huangder.lumibooks.edition

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.huangder.lumibooks.ui.settings.SettingsSearchEntry
import com.huangder.lumibooks.ui.statistics.report.ReadingReportPeriod

@Composable
internal fun EditionMembershipEntry() = Unit

@Composable
internal fun EditionTagManagementSettingsEntry() = Unit

@Composable
internal fun editionSettingsSearchEntries(): List<SettingsSearchEntry> = emptyList()

@Composable
internal fun EditionReadingReviewEntry(period: ReadingReportPeriod, compact: Boolean = false) = Unit

/** The base edition records nothing and shows no reading journal. */
internal const val editionHasReadingJournal: Boolean = false

@Composable
internal fun EditionReadingJournalCard() = Unit

@Composable
internal fun EditionBookJournalEntry(bookId: String) = Unit

/** Opens the to-read list from the home header; the base edition has no such page. */
@Composable
internal fun rememberToReadHomeAction(): (() -> Unit)? = null

@Composable
internal fun EditionTagManagementButton(type: String, modifier: Modifier = Modifier, toolbar: Boolean = false) = Unit

@Composable
internal fun rememberRemoteSourcePermission(sourceCount: Int): () -> Boolean = { true }

@Composable
internal fun rememberBookNotesExportAction(
    book: com.huangder.lumibooks.domain.model.Book?,
    notes: List<com.huangder.lumibooks.domain.model.Note>,
    bookmarks: List<com.huangder.lumibooks.domain.model.Bookmark>,
    onExportTxt: () -> Unit
): () -> Unit = onExportTxt

@Composable
internal fun EditionAnnotationFeedExportButton(
    entries: List<com.huangder.lumibooks.ui.bookshelf.AnnotationFeedEntry>,
    enabled: Boolean,
    modifier: Modifier = Modifier
) = Unit

internal fun canOpenBookNotesExport(hasAnnotations: Boolean): Boolean = hasAnnotations

/** The OSS build keeps the original last welcome page (thanks and sponsorship). */
@Composable
internal fun EditionWelcomeFinalPage(
    isDark: Boolean,
    isLiquidGlass: Boolean,
    onFinished: () -> Unit,
    default: @Composable () -> Unit
) = default()

@Composable
internal fun EditionLaunchNotice() = Unit

/** Foreign-language mode and the vocabulary book are Premium features; the base edition hides them. */
internal const val editionHasForeignLanguageMode: Boolean = false

/** Runs the action when foreign-language mode may be used. Never reached in the base edition. */
@Composable
internal fun rememberForeignLanguageModeGate(): ((() -> Unit) -> Unit) = { }

@Composable
internal fun EditionVocabularyStatisticsCard() = Unit

@Composable
internal fun rememberEditionStatisticsShortcuts(period: () -> ReadingReportPeriod):
    List<com.huangder.lumibooks.ui.components.LiquidGlassMenuItem> = emptyList()

@Composable
internal fun EditionBookVocabularyEntry(bookId: String) = Unit

internal fun openEditionVocabulary(context: android.content.Context, bookId: String?) = Unit

/** The tile bookshelf is a Premium layout; the base edition hides it and shows saved tiles as a grid. */
internal const val editionHasTileBookshelf: Boolean = false

/** Whether tiles may be shown now. Never true in the base edition. */
@Composable
internal fun rememberTileBookshelfAvailable(): Boolean = false

/** Runs the action when the tile layout may be chosen. Never reached in the base edition. */
@Composable
internal fun rememberTileBookshelfGate(): ((() -> Unit) -> Unit) = { }

/** Tile-only rows for the bookshelf "more" menu. */
@Composable
internal fun rememberTileBookshelfMenuItems(): List<com.huangder.lumibooks.ui.components.LiquidGlassMenuItem> = emptyList()

@Composable
internal fun EditionTileBookshelf(
    params: com.huangder.lumibooks.ui.bookshelf.tiles.TileShelfParams,
    modifier: Modifier = Modifier
) = Unit

/** Advanced customization is official-only; the public build keeps the app's own surfaces. */
@Composable
internal fun EditionProvideAppCustomization(content: @Composable () -> Unit) = content()

@Composable
internal fun EditionCustomThemeEntry() = Unit

/** The open-source build offers the bundled free stickers only; photo stickers need the official app. */
internal const val editionHasSpaceStickerImport: Boolean = false

@Composable
internal fun rememberSpaceStickerGate(): ((() -> Unit) -> Unit) = { }

internal suspend fun spacePhotoSubject(context: android.content.Context, source: android.graphics.Bitmap): android.graphics.Bitmap? =
    null

internal const val editionHasSpaceExport = false

@Composable
internal fun EditionSpaceExport(
    visible: Boolean,
    items: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>,
    books: Map<String, com.huangder.lumibooks.domain.model.Book>,
    colors: com.huangder.lumibooks.ui.space.SpaceColors,
    glass: com.kyant.backdrop.Backdrop?,
    onDismiss: () -> Unit
) = Unit
