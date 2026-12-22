package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.domain.model.NotePhotos
import android.content.Context
import androidx.room.withTransaction
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.data.local.database.AppDatabase
import com.huangder.lumibooks.data.local.entity.BookEntity
import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.data.local.entity.ReadingJournalEventEntity
import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity
import com.huangder.lumibooks.data.local.entity.AnnotationTagEntity
import com.huangder.lumibooks.domain.model.AnnotationTags
import com.huangder.lumibooks.data.sync.SyncIdentityStore
import com.huangder.lumibooks.edition.EditionActivityObserver
import com.huangder.lumibooks.mineru.MineruTokenStore
import com.huangder.lumibooks.tts.ExternalTtsTokenStore
import com.huangder.lumibooks.util.BookFileAccess
import com.huangder.lumibooks.util.FileUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class PortableAssetSource(
    val asset: PortableAsset,
    val openStream: () -> InputStream
)

data class PortableSnapshotBundle(
    val snapshot: PortableSnapshot,
    val assetSources: Map<String, PortableAssetSource>,
    val originalPreferences: List<PortablePreference> = emptyList(),
    val localThemeAssetIdsByPath: Map<String, String> = emptyMap()
)

@Singleton
class PortableSnapshotManager internal constructor(
    @ApplicationContext private val context: Context,
    private val database: AppDatabase,
    private val dataStoreManager: DataStoreManager,
    private val syncIdentityStore: SyncIdentityStore,
    private val mineruTokenStore: MineruTokenStore,
    private val externalTtsTokenStore: ExternalTtsTokenStore,
    private val translationTokenStore: com.huangder.lumibooks.translation.TranslationTokenStore,
    private val beforeApply: suspend () -> Unit = {}
) {
    @Inject constructor(
        @ApplicationContext context: Context,
        database: AppDatabase,
        dataStoreManager: DataStoreManager,
        syncIdentityStore: SyncIdentityStore,
        mineruTokenStore: MineruTokenStore,
        externalTtsTokenStore: ExternalTtsTokenStore,
        translationTokenStore: com.huangder.lumibooks.translation.TranslationTokenStore,
        activityObserver: EditionActivityObserver
    ) : this(context, database, dataStoreManager, syncIdentityStore, mineruTokenStore,
        externalTtsTokenStore, translationTokenStore, beforeApply = activityObserver::prepare)

    internal suspend fun capturePersonalDictionary() = database.personalDictionaryDao().getAll()

    internal suspend fun mergePersonalDictionary(entries: List<PersonalDictionaryEntryEntity>) {
        database.personalDictionaryDao().applySnapshot(entries, replace = false)
    }

    internal suspend fun backupCatalog(): BackupCatalog {
        val sync = database.syncStateDao()
        val groups = BackupGroups(sync.getAllFolders(), sync.getAllBookFolderLinks())
        val books = database.bookDao().getAllBooksSnapshot().filter { it.hasLocalBody() }
            .map { groups.book(context, it, measure = true) }
        // Count metadata and referenced assets without reading book bodies or hashing large files.
        val bytes = mutableMapOf<String, Pair<String, Long>>()
        val snapshot = capture(includeBookFiles = false, includeSpacePhotoLibrary = true,
            archiveScope = BackupScope(books = false), measureFile = { kind, file ->
                bytes[file.absolutePath] = kind to file.length()
            }).snapshot
        val reading = snapshot.forArchive(BackupScope(books = false, settings = false))
        val settings = snapshot.forArchive(BackupScope(reading = false, books = false))
        val (readingFiles, settingsFiles) = bytes.values.partition {
            it.first in setOf(NotePhotos.KIND, "book_cover", "folder_cover")
        }
        val themes = AppThemeBackup.directory(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return BackupCatalog(books, groups.names(),
            reading.toJson().toByteArray().size + readingFiles.sumOf { it.second },
            settings.toJson().toByteArray().size + settingsFiles.sumOf { it.second } + themes)
    }

    suspend fun capture(
        includeBookFiles: Boolean = true,
        includePreferences: Boolean = true,
        includePersonalDictionary: Boolean = true,
        includeSpacePhotoLibrary: Boolean = false,
        appThemeFiles: Map<String, File> = emptyMap(),
        archiveScope: BackupScope? = null,
        measureFile: ((String, File) -> Unit)? = null,
        includeCovers: Boolean = true
    ): PortableSnapshotBundle = withContext(Dispatchers.IO) {
        val deviceId = syncIdentityStore.deviceId()
        val bookDao = database.bookDao()
        val syncDao = database.syncStateDao()
        val books = if (archiveScope?.reading == false && !archiveScope.books) emptyList() else bookDao.getAllBooksSnapshot()
        val folders = if (archiveScope?.reading == false && !archiveScope.books) emptyList() else syncDao.getAllFolders()
        val links = syncDao.getAllBookFolderLinks()
        val groups = BackupGroups(folders, links)
        val sources = linkedMapOf<String, PortableAssetSource>()
        val pathAssets = mutableMapOf<String, String>()

        fun addSource(kind: String, ownerId: String, displayName: String, opener: () -> InputStream): String? {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            val valid = runCatching {
                opener().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                        size += count
                    }
                }
            }.isSuccess
            if (!valid || size <= 0L) return null
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            val extension = displayName.substringAfterLast('.', "bin")
                .lowercase().takeIf { it.matches(Regex("[a-z0-9]{1,10}")) } ?: "bin"
            val id = "$sha-${stableSuffix("$kind\u0000$ownerId")}"
            val asset = PortableAsset(id, kind, ownerId, "$sha.$extension", sha, size).withStableReaderThemeId()
            sources.putIfAbsent(asset.id, PortableAssetSource(asset, opener))
            return asset.id
        }

        fun addFile(kind: String, ownerId: String, file: File): String? {
            if (!file.isFile || file.length() <= 0L) return null
            if (measureFile != null) {
                measureFile(kind, file)
                return stableSuffix(file.absolutePath)
            }
            val id = addSource(kind, ownerId, file.name) { file.inputStream().buffered() }
            if (id != null) pathAssets[file.absolutePath] = id
            return id
        }

        for ((entry, file) in appThemeFiles) {
            check(addFile(AppThemeBackup.KIND, entry, file) != null) { "Unable to back up app theme file: $entry" }
        }

        val portableBooks = books.map { book ->
            val bodyId = if (includeBookFiles && !book.isCloudOnly && book.filePath.isNotBlank() &&
                (archiveScope == null || (book.hasLocalBody() && archiveScope.selects(groups.book(context, book, false))))
            ) {
                addSource(
                    "book",
                    book.id,
                    if (book.format == "MARKDOWN") "${book.id}.mdpack" else BookFileAccess.displayName(context, book.filePath) ?: "${book.id}.${book.format.lowercase()}"
                ) { if (book.format == "MARKDOWN") com.huangder.lumibooks.util.markdown.MarkdownSnapshotStore.packageFile(File(book.filePath)).inputStream().buffered()
                    else BookFileAccess.openInputStream(context, book.filePath) }
            } else null
            val coverId = if (includeCovers) {
                book.coverPath?.takeIf { path ->
                    archiveScope == null || (archiveScope.reading && File(path).name.startsWith("custom_"))
                }?.let(::File)?.let { addFile("book_cover", book.id, it) }
            } else null
            val portable = book.toPortable(bodyId, coverId)
            if (archiveScope == null || measureFile != null || !archiveScope.reading) portable else {
                val hash = book.sourceSha256?.takeIf { it.isNotBlank() }
                    ?: sources[bodyId]?.asset?.sha256?.takeUnless { book.format == "MARKDOWN" }
                    ?: if (book.filePath.isNotBlank() && !book.isCloudOnly && book.format != "MARKDOWN") {
                        try {
                            BookFileAccess.openInputStream(context, book.filePath).use { it.sha256Portable() }
                        } catch (_: java.io.IOException) { null }
                        catch (_: SecurityException) { null }
                    } else null
                portable.copy(sourceSha256 = hash, missingLocalFile = book.isMissing)
            }
        }

        val portableFolders = folders.map { folder ->
            val assetId = if (includeCovers) {
                folder.coverPath?.takeIf { archiveScope?.reading != false }?.let(::File)?.let { addFile("folder_cover", folder.id, it) }
            } else null
            folder.copy(coverPath = assetId?.let { "asset://$it" })
        }

        val originalPreferences = if (includePreferences) dataStoreManager.exportPortablePreferences(deviceId) else emptyList()
        val themePreferences = originalPreferences.map { it.withoutProcessedBackgrounds() }
        val localThemeAssetIdsByPath = mutableMapOf<String, String>()
        if (includePreferences) {
            addFile("avatar", "profile", File(context.filesDir, "avatars/avatar.jpg"))
            for ((directory, kind) in listOf("fonts" to "font", "reader_backgrounds" to "reader_background")) {
                val root = File(context.filesDir, directory)
                root.walkTopDown()
                    .filter { it.isFile && !it.name.contains(".blurred-") && it.isInside(root) }
                    .forEach { file ->
                        addFile(kind, file.relativeTo(root).invariantSeparatorsPath, file)?.let {
                            localThemeAssetIdsByPath[file.absolutePath] = it
                        }
                    }
            }
            val importRoot = File(context.filesDir, "theme_imports")
            for ((path, kind) in themePreferences.flatMap { it.readerThemeAssetPaths() }.distinct()) {
                val file = File(path)
                if (file.isAbsolute && file.isInside(importRoot)) {
                    addFile(kind, file.relativeTo(importRoot).invariantSeparatorsPath, file)?.let {
                        localThemeAssetIdsByPath[path] = it
                    }
                }
            }
        }

        val preferences = themePreferences.map { preference ->
            if (preference.type != PortablePreference.TYPE_STRING) return@map preference
            preference.copy(value = mapPortableString(preference.value) { leaf ->
                pathAssets[leaf]?.let { "asset://$it" } ?: leaf
            })
        }

        // Local archives also preserve the tray. Sync only publishes photos used on the wall.
        if (includeSpacePhotoLibrary) {
            val library = File(context.filesDir, SPACE_PHOTO_DIR)
            if (library.exists()) {
                val photos = checkNotNull(library.listFiles()) { "Cannot read Space photo library" }
                for (file in photos.sortedBy { it.name }) {
                    if (!file.isFile || file.extension != "webp" || file.canonicalFile.parentFile != library.canonicalFile) continue
                    checkNotNull(addFile(SPACE_PHOTO_ASSET_KIND, file.nameWithoutExtension, file)) {
                        "Cannot archive Space photo"
                    }
                }
            }
        }
        val notes = if (archiveScope?.reading == false) emptyList() else syncDao.getAllNotes()
        notes.flatMap { NotePhotos.decode(it.photoIds) }.distinct().forEach { id ->
            val file = File(context.filesDir, "${NotePhotos.DIR}/$id.jpg")
            if (file.isFile) checkNotNull(addFile(NotePhotos.KIND, id, file))
        }
        val wall = if (archiveScope?.settings == false) emptyList() else database.spaceWallDao().getAll().map { item ->
            item.toPortableSpacePhoto(context.filesDir) { owner, file ->
                pathAssets[file.absolutePath] ?: addFile(SPACE_PHOTO_ASSET_KIND, owner, file)
            }
        }
        PortableSnapshotBundle(
            snapshot = PortableSnapshot(
                createdAt = System.currentTimeMillis(),
                sourceDeviceId = deviceId,
                preferences = preferences,
                books = portableBooks,
                folders = portableFolders,
                bookFolderLinks = links,
                tags = syncDao.getAllTags(),
                tagGroups = database.tagGroupDao().getAllGroups(),
                annotationTags = database.annotationTagDao().getAllTags(),
                bookTagLinks = syncDao.getAllBookTagLinks(),
                readingRecords = syncDao.getAllReadingRecords(),
                bookmarks = syncDao.getAllBookmarks(),
                notes = notes,
                tombstones = syncDao.getAllTombstones(),
                assets = sources.values.map { it.asset },
                highlightRules = database.highlightRuleDao().getRules(),
                bookHighlightRuleStates = database.highlightRuleDao().getAllBookStates(),
                bookHighlightSettings = database.highlightRuleDao().getAllSettings(),
                highlightRuleExclusions = database.highlightRuleDao().getAllExclusions(),
                journalEvents = database.readingJournalDao().getAll(),
                vocabulary = database.vocabularyDao().getAll(),
                personalDictionary = if (includePersonalDictionary) database.personalDictionaryDao().getAll() else null,
                spaceReflections = database.spaceReflectionDao().getAll(),
                spaceWallItems = wall
            ).let { if (archiveScope == null) it else it.forArchive(archiveScope) },
            assetSources = sources,
            originalPreferences = originalPreferences,
            localThemeAssetIdsByPath = localThemeAssetIdsByPath
        )
    }

    suspend fun apply(
        incomingSnapshot: PortableSnapshot,
        assetFiles: Map<String, File>,
        replace: Boolean,
        replaceAssetDirectories: Boolean = replace,
        expectedThemePreferences: List<PortablePreference>? = null,
        restoreAppThemes: Boolean = false,
        archiveScope: BackupScope? = null
    ) = withContext(Dispatchers.IO) {
        val snapshot = incomingSnapshot.flattenLegacyTagHierarchy()
        val deviceId = syncIdentityStore.deviceId()
        validateSnapshot(snapshot, assetFiles)
        // Freeze this installation's pre-existing history before restore/sync can replace it.
        beforeApply()
        val restorePreferences = archiveScope?.settings != false && expectedThemePreferences == null
        val oldPreferences = if (restorePreferences) dataStoreManager.exportPortablePreferences(deviceId) else null
        val preparedAssets = prepareAssets(snapshot, assetFiles, replaceAssetDirectories, restoreAppThemes)
        val assetPaths = preparedAssets.paths
        val preferences = snapshot.preferences.map { it.mapAssetReferences(assetPaths::get) }
        try {
            preparedAssets.commit()
            if (restorePreferences) {
                if (replace) dataStoreManager.replacePortablePreferences(preferences, deviceId)
                else dataStoreManager.applyPortablePreferences(preferences)
                disableServicesWithoutCredentials()
            }

            val generatedCovers = if (archiveScope?.books == true) {
                val local = database.bookDao().getAllBooksSnapshot().associateBy { it.id }
                snapshot.books.mapNotNull { book ->
                    val path = book.bodyAssetId?.let(assetPaths::get) ?: return@mapNotNull null
                    if (book.coverAssetId != null || local[book.id]?.coverPath != null ||
                        book.format == "MARKDOWN" || book.format == "TXT") return@mapNotNull null
                    val format = com.huangder.lumibooks.domain.model.BookFormat.entries
                        .find { it.name == book.format } ?: return@mapNotNull null
                    val parser = com.huangder.lumibooks.util.parser.BookParserFactory.createParser(format, context)
                    try {
                        parser.extractCoverPath(path)?.let { book.id to it }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    } finally {
                        runCatching { parser.close() }
                    }
                }.toMap()
            } else emptyMap()
            database.withTransaction {
                val bookDao = database.bookDao()
                val syncDao = database.syncStateDao()
                val existingBooks = bookDao.getAllBooksSnapshot().associateBy { it.id }
                val existingFolders = syncDao.getAllFolders()
                val existingRecords = if (snapshot.readingRecords.isEmpty()) emptyMap() else syncDao.getAllReadingRecords().associateBy {
                    "${it.bookId}\u0000${it.date}\u0000${it.sourceDeviceId}"
                }
                val existingBookmarks = if (snapshot.bookmarks.isEmpty()) emptyMap() else syncDao.getAllBookmarks().associateBy { it.syncId }
                val existingNotes = if (snapshot.notes.isEmpty()) emptyMap() else syncDao.getAllNotes().associateBy { it.syncId }
                val restoredBooks = snapshot.books.map { book ->
                    val existing = existingBooks[book.id]
                    val keepLocalBody = archiveScope != null && existing != null &&
                        !existing.isMissing && existing.filePath.isNotBlank()
                    book.toEntity(
                        filePath = book.bodyAssetId?.takeUnless { keepLocalBody }?.let(assetPaths::get)?.let { path ->
                            if (book.format == "MARKDOWN") com.huangder.lumibooks.util.markdown.MarkdownSnapshotStore.unpack(context, book.id, File(path)).absolutePath else path
                        } ?: existing?.filePath.orEmpty().takeIf { !replaceAssetDirectories }.orEmpty(),
                        coverPath = book.coverAssetId?.let(assetPaths::get)
                            ?: existing?.coverPath?.takeIf { !replaceAssetDirectories } ?: generatedCovers[book.id],
                        // 状态同步不携带书本体（replaceAssetDirectories=false）时，与 filePath/
                        // coverPath 同理，保留本机真实的“已下载/仅云端”状态，避免 bodyless
                        // 快照用推导结果把已下载书籍翻回仅云端。
                        existingIsCloudOnly = existing?.isCloudOnly
                            ?.takeIf { !replaceAssetDirectories && book.bodyAssetId == null },
                        existingIsArchived = existing?.isArchived ?: false,
                        existingWantToReadAt = existing?.wantToReadAt ?: 0L
                    ).let { restored ->
                        if (archiveScope != null) {
                            restored.mergeArchiveBook(existing, book, archiveScope)
                        } else if (!replaceAssetDirectories && book.bodyAssetId == null && existing != null) {
                            restored.copy(sourceUri = existing.sourceUri, sourceDocumentKey = existing.sourceDocumentKey,
                                sourceParentUri = existing.sourceParentUri, sourceSha256 = existing.sourceSha256,
                                sourceDisplayName = existing.sourceDisplayName, sourceLastModified = existing.sourceLastModified,
                                isMissing = existing.isMissing)
                        } else restored
                    }
                }
                if (replace) {
                    syncDao.clearBookFolderLinks()
                    syncDao.clearBookTagLinks()
                    syncDao.clearBookmarks()
                    syncDao.clearNotes()
                    syncDao.clearReadingRecords()
                    syncDao.clearFolders()
                    syncDao.clearTags()
                    database.annotationTagDao().clearTags()
                    database.tagGroupDao().deleteAll()
                    bookDao.clearBooks()
                    syncDao.clearTombstones()
                    database.highlightRuleDao().clearBookStates()
                    database.highlightRuleDao().clearSettings()
                    database.highlightRuleDao().clearAllExclusions()
                    database.highlightRuleDao().clearRules()
                    database.readingJournalDao().deleteAll()
                    database.vocabularyDao().deleteAll()
                    database.spaceReflectionDao().deleteAll()
                    database.spaceWallDao().deleteAll()
                }
                if (restoredBooks.isNotEmpty()) bookDao.upsertBooks(restoredBooks)
                val knownFolderIds = if (replace) emptySet() else existingFolders.mapTo(mutableSetOf()) { it.id }
                val existingFoldersById = existingFolders.associateBy { it.id }
                val restoredFolders = if (archiveScope?.reading == false) {
                    snapshot.assets.filter { it.kind == "folder_cover" }.mapNotNull { asset ->
                        existingFoldersById[asset.ownerId]?.copy(coverPath = assetPaths[asset.id] ?: return@mapNotNull null)
                    }
                } else sortFoldersParentFirst(snapshot.folders, knownFolderIds).map { folder ->
                    val restoredCover = folder.coverPath
                        ?.takeIf { it.startsWith("asset://") }
                        ?.removePrefix("asset://")
                        ?.let(assetPaths::get)
                    folder.copy(
                        coverPath = restoredCover
                            ?: existingFoldersById[folder.id]?.coverPath?.takeIf { !replaceAssetDirectories }
                    )
                }
                if (restoredFolders.isNotEmpty()) syncDao.upsertFolders(restoredFolders)
                if (archiveScope?.reading == false) {
                    applySpaceWallItems(snapshot.spaceWallItems, replace, assetPaths)
                    return@withTransaction
                }
                // Recheck group deletions and assignments while holding the database write lock.
                val tagCatalog = PortableSnapshotMerger.merge(
                    snapshot.copy(
                        tags = if (replace) emptyList() else syncDao.getAllTags(),
                        annotationTags = if (replace) emptyList() else database.annotationTagDao().getAllTags(),
                        tagGroups = if (replace) emptyList() else database.tagGroupDao().getAllGroups(),
                        hasTagGroups = true,
                        bookTagsWithoutGroupId = emptySet(),
                        annotationTagsWithoutGroupId = emptySet()
                    ), snapshot
                )
                database.tagGroupDao().upsertGroups(tagCatalog.tagGroups)
                if (tagCatalog.tags.isNotEmpty()) syncDao.upsertTags(tagCatalog.tags)
                if (snapshot.bookFolderLinks.isNotEmpty()) syncDao.upsertBookFolderLinks(snapshot.bookFolderLinks)
                if (snapshot.bookTagLinks.isNotEmpty()) syncDao.upsertBookTagLinks(snapshot.bookTagLinks)
                if (snapshot.readingRecords.isNotEmpty()) syncDao.upsertReadingRecords(snapshot.readingRecords.map {
                    val key = "${it.bookId}\u0000${it.date}\u0000${it.sourceDeviceId}"
                    val existing = existingRecords[key]
                    it.copy(id = if (replace) 0 else existing?.id ?: 0,
                        duration = if (replace) it.duration else maxOf(it.duration, existing?.duration ?: 0),
                        listeningDuration = if (replace) it.listeningDuration else maxOf(it.listeningDuration, existing?.listeningDuration ?: 0),
                        startTime = if (replace || existing == null) it.startTime else minOf(it.startTime, existing.startTime),
                        endTime = if (replace || existing == null) it.endTime else maxOf(it.endTime, existing.endTime),
                        updatedAt = if (replace || existing == null) it.updatedAt else maxOf(it.updatedAt, existing.updatedAt))
                })
                if (snapshot.bookmarks.isNotEmpty()) syncDao.upsertBookmarks(snapshot.bookmarks.map {
                    val existing = existingBookmarks[it.syncId]
                    // A sync payload may have been captured before the user edited tags
                    // while network requests were in flight. Recheck under the write lock.
                    if (!replace && existing != null && existing.updatedAt > it.updatedAt) existing
                    else it.copy(id = if (replace) 0 else existing?.id ?: 0)
                })
                if (snapshot.notes.isNotEmpty()) syncDao.upsertNotes(snapshot.notes.map {
                    val existing = existingNotes[it.syncId]
                    if (!replace && existing != null && existing.updatedAt > it.updatedAt) existing
                    else it.copy(id = if (replace) 0 else existing?.id ?: 0)
                })
                val tagDao = database.annotationTagDao()
                // Backfill labels from older backups that have no independent catalog.
                tagDao.ensureTags((snapshot.notes.flatMap { note ->
                    AnnotationTags.decode(note.tagsJson).map { AnnotationTagEntity(it, note.updatedAt) }
                } + snapshot.bookmarks.flatMap { bookmark ->
                    AnnotationTags.decode(bookmark.tagsJson).map { AnnotationTagEntity(it, bookmark.updatedAt) }
                }).distinctBy { it.name })
                tagDao.upsertTags(tagCatalog.annotationTags)
                if (snapshot.tombstones.isNotEmpty()) syncDao.upsertTombstones(snapshot.tombstones)
                if (snapshot.highlightRules.isNotEmpty()) {
                    database.highlightRuleDao().upsertRules(snapshot.highlightRules)
                }
                if (snapshot.bookHighlightRuleStates.isNotEmpty()) {
                    database.highlightRuleDao().upsertBookStates(snapshot.bookHighlightRuleStates)
                }
                if (snapshot.bookHighlightSettings.isNotEmpty()) {
                    database.highlightRuleDao().upsertAllSettings(snapshot.bookHighlightSettings)
                }
                if (snapshot.highlightRuleExclusions.isNotEmpty()) {
                    database.highlightRuleDao().upsertExclusions(snapshot.highlightRuleExclusions)
                }
                applyJournalEvents(snapshot.journalEvents, replace)
                applyVocabulary(snapshot.vocabulary, replace)
                applySpaceReflections(snapshot.spaceReflections, replace)
                applySpaceWallItems(snapshot.spaceWallItems, replace, assetPaths)
                snapshot.personalDictionary?.let {
                    database.personalDictionaryDao().applySnapshot(it, replace)
                }
                applyTombstones(snapshot)
            }
            if (expectedThemePreferences != null) {
                dataStoreManager.applyPortablePreferences(preferences, expectedThemePreferences)
            }
            preparedAssets.finish()
        } catch (error: Throwable) {
            if (oldPreferences != null) {
                runCatching { dataStoreManager.replacePortablePreferences(oldPreferences, deviceId) }
            }
            preparedAssets.rollback()
            throw error
        } finally {
            preparedAssets.cleanup()
        }
        if (expectedThemePreferences != null && preferences.isNotEmpty()) disableServicesWithoutCredentials()
    }

    private suspend fun disableServicesWithoutCredentials() {
        if (!mineruTokenStore.hasToken()) dataStoreManager.saveMineruMode("disabled")
        if (!externalTtsTokenStore.hasToken()) dataStoreManager.disableExternalTts()
        val translationSettings = dataStoreManager.translationSettings.first()
        if (!translationTokenStore.hasToken(translationSettings.credentialScope)) {
            dataStoreManager.saveTranslationSettings(translationSettings.copy(enabled = false))
        }
    }

    private suspend fun applyTombstones(snapshot: PortableSnapshot) {
        val dao = database.syncStateDao()
        val grouped = snapshot.tombstones.groupBy { it.namespace }
        val bookmarkTimes = snapshot.bookmarks.associate { it.syncId to it.updatedAt }
        val noteTimes = snapshot.notes.associate { it.syncId to it.updatedAt }
        val folderTimes = snapshot.folders.associate { it.id to it.updatedAt }
        val tagTimes = snapshot.tags.associate { it.id to it.updatedAt }
        val folderLinkTimes = snapshot.bookFolderLinks.associate { it.bookId to it.updatedAt }
        val tagLinkTimes = snapshot.bookTagLinks.associate { "${it.bookId}:${it.tagId}" to it.updatedAt }

        grouped["bookmark"]?.effectiveDeletes(bookmarkTimes)?.takeIf { it.isNotEmpty() }
            ?.let { dao.deleteBookmarksBySyncIds(it) }
        grouped["note"]?.effectiveDeletes(noteTimes)?.takeIf { it.isNotEmpty() }
            ?.let { dao.deleteNotesBySyncIds(it) }
        grouped["book_folder"]?.effectiveDeletes(folderLinkTimes)?.takeIf { it.isNotEmpty() }
            ?.let { dao.deleteBookFolderLinksByBookIds(it) }
        grouped["book_tag"]?.effectiveDeletes(tagLinkTimes)?.takeIf { it.isNotEmpty() }
            ?.let { dao.deleteBookTagLinksByIds(it) }
        grouped["folder"]?.effectiveDeletes(folderTimes)?.takeIf { it.isNotEmpty() }
            ?.let { dao.deleteFoldersByIds(it) }
        grouped["tag"]?.effectiveDeletes(tagTimes)?.takeIf { it.isNotEmpty() }
            ?.let { dao.deleteTagsByIds(it) }
    }

    private fun List<com.huangder.lumibooks.data.local.entity.SyncTombstoneEntity>.effectiveDeletes(
        liveUpdatedAt: Map<String, Long>
    ): List<String> = mapNotNull { tombstone ->
        tombstone.itemId.takeIf { tombstone.deletedAt >= (liveUpdatedAt[it] ?: Long.MIN_VALUE) }
    }

    private fun prepareAssets(
        snapshot: PortableSnapshot,
        files: Map<String, File>,
        replaceDirectories: Boolean,
        restoreAppThemes: Boolean
    ): PreparedAssetInstall {
        val token = UUID.randomUUID().toString()
        val roots = assetRoots() + if (restoreAppThemes) {
            mapOf(AppThemeBackup.KIND to AppThemeBackup.directory(context))
        } else emptyMap()
        val stagingRoots = roots.mapValues { (_, target) -> File(target.parentFile, ".${target.name}.restore-$token") }
        val required = snapshot.referencedAssetIds()
        val paths = mutableMapOf<String, String>()
        val stagedFiles = linkedMapOf<File, File>()
        try {
            for (asset in snapshot.assets) {
                val source = files[asset.id] ?: continue
                val root = roots[asset.kind] ?: continue
                val stagingRoot = stagingRoots.getValue(asset.kind)
                val target = assetTarget(root, asset)
                val staged = assetTarget(stagingRoot, asset)
                staged.parentFile?.mkdirs()
                source.copyTo(staged, overwrite = true)
                require(staged.length() == asset.sizeBytes && staged.sha256Portable() == asset.sha256) {
                    "Backup asset is damaged: ${asset.fileName}"
                }
                paths[asset.id] = target.absolutePath
                stagedFiles[target] = staged
            }
            require(required.all { it in paths }) { "Backup is missing a referenced asset" }
        } catch (error: Throwable) {
            stagingRoots.values.distinct().forEach { it.deleteRecursively() }
            throw error
        }
        val directoryPlans = roots.entries
            .associate { (_, target) -> target.canonicalFile to File(target.parentFile, ".${target.name}.restore-$token") }
            .map { (target, staging) -> DirectoryPlan(target, staging, File(target.parentFile, ".${target.name}.previous-$token")) }
        return PreparedAssetInstall(directoryPlans, stagedFiles, paths, replaceDirectories, token)
    }

    private fun validateSnapshot(snapshot: PortableSnapshot, files: Map<String, File>) {
        require(snapshot.schemaVersion == PortableSnapshot.CURRENT_VERSION) { "Unsupported snapshot version" }
        require(snapshot.assets.map { it.id }.distinct().size == snapshot.assets.size) { "Duplicate asset IDs" }
        require(snapshot.books.map { it.id }.distinct().size == snapshot.books.size) { "Duplicate book IDs" }
        require(snapshot.folders.map { it.id }.distinct().size == snapshot.folders.size) { "Duplicate folder IDs" }
        require(snapshot.tags.map { it.id }.distinct().size == snapshot.tags.size) { "Duplicate tag IDs" }
        require(snapshot.annotationTags.map { it.name }.distinct().size == snapshot.annotationTags.size) { "Duplicate annotation tags" }
        require(snapshot.annotationTags.all { it.name.isNotBlank() && it.name == it.name.trim() }) { "Invalid annotation tag" }
        require(snapshot.bookmarks.all { it.syncId.isNotBlank() }) { "Bookmark without stable ID" }
        require(snapshot.bookmarks.map { it.syncId }.distinct().size == snapshot.bookmarks.size) {
            "Duplicate bookmark stable IDs"
        }
        require(snapshot.notes.all { it.syncId.isNotBlank() }) { "Note without stable ID" }
        require(snapshot.notes.map { it.syncId }.distinct().size == snapshot.notes.size) { "Duplicate note stable IDs" }
        require(snapshot.readingRecords.all { it.sourceDeviceId.isNotBlank() }) { "Reading record without device ID" }
        require(
            snapshot.readingRecords.distinctBy { "${it.bookId}\u0000${it.date}\u0000${it.sourceDeviceId}" }.size ==
                snapshot.readingRecords.size
        ) { "Duplicate reading device contributions" }

        val assets = snapshot.assets.associateBy { it.id }
        for (asset in snapshot.assets) {
            require(asset.id.matches(Regex("[a-f0-9]{64}(?:-[a-f0-9]{16})?"))) { "Invalid asset ID" }
            require(asset.sha256.matches(Regex("[a-f0-9]{64}")) && asset.sizeBytes > 0L) { "Invalid asset metadata" }
            require(asset.hasSafeFileName()) {
                "Invalid asset filename"
            }
        }
        for (assetId in snapshot.referencedAssetIds()) {
            require(assets.containsKey(assetId)) { "Referenced asset is not declared: $assetId" }
            val source = files[assetId]
            require(source?.isFile == true) { "Referenced asset is missing: $assetId" }
        }
    }

    private fun assetRoots(): Map<String, File> {
        val books = FileUtils.getBooksDirectory(context)
        val covers = FileUtils.getCoversDirectory(context)
        return mapOf(
            "book" to books,
            "book_cover" to covers,
            "folder_cover" to covers,
            "avatar" to File(context.filesDir, "avatars"),
            "font" to File(context.filesDir, "fonts"),
            "reader_background" to File(context.filesDir, "reader_backgrounds"),
            NotePhotos.KIND to File(context.filesDir, NotePhotos.DIR),
            SPACE_PHOTO_ASSET_KIND to File(context.filesDir, SPACE_PHOTO_DIR)
        )
    }

    private fun assetTarget(root: File, asset: PortableAsset): File {
        val owner = asset.ownerId.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,100}")) }
            ?: stableSuffix(asset.ownerId)
        val extension = asset.fileName.substringAfterLast('.')
        return when (asset.kind) {
            AppThemeBackup.KIND -> AppThemeBackup.target(root, asset.ownerId)
            "avatar" -> File(root, "avatar.jpg")
            "folder_cover" -> File(root, "folder_custom_${owner}_${asset.sha256}.$extension")
            "book_cover" -> File(root, "custom_${owner}_${asset.sha256}.$extension")
            // Same name as on the source device, so the photo library lines up too.
            NotePhotos.KIND -> File(root, "${asset.sha256}.jpg")
            SPACE_PHOTO_ASSET_KIND -> File(root, "$owner.$extension")
            else -> File(root, asset.fileName)
        }
    }

    private fun sortFoldersParentFirst(
        folders: List<com.huangder.lumibooks.data.local.entity.FolderEntity>,
        existingIds: Set<String>
    ): List<com.huangder.lumibooks.data.local.entity.FolderEntity> {
        val remaining = folders.associateByTo(linkedMapOf()) { it.id }
        val known = existingIds.toMutableSet()
        val result = mutableListOf<com.huangder.lumibooks.data.local.entity.FolderEntity>()
        while (remaining.isNotEmpty()) {
            val ready = remaining.values.filter { it.parentId == null || it.parentId in known }
            require(ready.isNotEmpty()) { "Folder hierarchy contains a cycle or missing parent" }
            ready.sortedWith(compareBy({ it.createdAt }, { it.id })).forEach {
                result += it
                known += it.id
                remaining.remove(it.id)
            }
        }
        return result
    }

    private data class DirectoryPlan(val target: File, val staging: File, val backup: File)

    private class PreparedAssetInstall(
        private val directories: List<DirectoryPlan>,
        private val stagedFiles: Map<File, File>,
        val paths: Map<String, String>,
        private val replaceDirectories: Boolean,
        private val token: String
    ) {
        private val committedDirectories = mutableListOf<DirectoryPlan>()
        private val committedFiles = mutableListOf<Pair<File, File?>>()

        fun commit() {
            if (replaceDirectories) {
                directories.forEach { plan ->
                    plan.staging.mkdirs()
                    plan.backup.deleteRecursively()
                    val hadTarget = plan.target.exists()
                    if (hadTarget) require(plan.target.renameTo(plan.backup)) { "Unable to stage existing resources" }
                    if (!plan.staging.renameTo(plan.target)) {
                        if (hadTarget) plan.backup.renameTo(plan.target)
                        error("Unable to install restored resources")
                    }
                    committedDirectories += plan
                }
            } else {
                stagedFiles.forEach { (target, staged) ->
                    target.parentFile?.mkdirs()
                    val backup = target.takeIf { it.exists() }?.let {
                        File(target.parentFile, ".${target.name}.previous-$token").also { backup ->
                            backup.delete()
                            require(target.renameTo(backup)) { "Unable to stage existing resource" }
                        }
                    }
                    if (!staged.renameTo(target)) {
                        backup?.renameTo(target)
                        error("Unable to install restored resource")
                    }
                    committedFiles += target to backup
                }
            }
        }

        fun rollback() {
            committedFiles.asReversed().forEach { (target, backup) ->
                target.delete()
                backup?.renameTo(target)
            }
            committedDirectories.asReversed().forEach { plan ->
                plan.target.deleteRecursively()
                if (plan.backup.exists()) plan.backup.renameTo(plan.target)
            }
        }

        fun finish() {
            committedFiles.forEach { (_, backup) -> backup?.delete() }
            committedDirectories.forEach { it.backup.deleteRecursively() }
            committedFiles.clear()
            committedDirectories.clear()
        }

        fun cleanup() {
            directories.forEach {
                it.staging.deleteRecursively()
                if (it.backup.exists() && !it.target.exists()) it.backup.renameTo(it.target)
            }
        }
    }

    /** Keeps the newer copy of each entry and drops entries the local retention period already cleared. */
    private suspend fun applyJournalEvents(events: List<ReadingJournalEventEntity>, replace: Boolean) {
        if (events.isEmpty()) return
        val dao = database.readingJournalDao()
        val cutoff = com.huangder.lumibooks.reading.journal.ReadingJournalSettings
            .retentionCutoff(context, System.currentTimeMillis())
        val existing = if (replace) emptyMap() else dao.getAll().associateBy { it.id }
        val accepted = events.filter { event ->
            (cutoff == null || event.endedAt >= cutoff) &&
                (existing[event.id]?.updatedAt ?: Long.MIN_VALUE) <= event.updatedAt
        }
        if (accepted.isNotEmpty()) dao.upsertAll(accepted)
    }

    /**
     * Words are identified by their normalized form: two devices may have created the same
     * word under different ids. The newer copy wins; REPLACE drops the other row.
     */
    private suspend fun applyVocabulary(words: List<VocabularyWordEntity>, replace: Boolean) {
        if (words.isEmpty()) return
        val dao = database.vocabularyDao()
        val existing = if (replace) emptyMap() else dao.getAll().associateBy { it.normalized }
        val accepted = words.groupBy { it.normalized }.values.map { copies -> copies.maxBy { it.updatedAt } }
            .filter { word -> (existing[word.normalized]?.updatedAt ?: Long.MIN_VALUE) <= word.updatedAt }
        if (accepted.isNotEmpty()) dao.upsertAll(accepted)
    }

    /** Reflections keep their own ids across devices; the newer edit (or deletion) wins. */
    private suspend fun applySpaceReflections(
        reflections: List<com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity>,
        replace: Boolean
    ) {
        if (reflections.isEmpty()) return
        val dao = database.spaceReflectionDao()
        val existing = if (replace) emptyMap() else dao.getAll().associateBy { it.id }
        val accepted = reflections.filter { (existing[it.id]?.updatedAt ?: Long.MIN_VALUE) <= it.updatedAt }
        if (accepted.isNotEmpty()) dao.upsertAll(accepted)
    }

    /** Wall items keep their ids across devices; the newer move (or removal) wins. */
    private suspend fun applySpaceWallItems(
        items: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity>,
        replace: Boolean,
        assetPaths: Map<String, String>
    ) {
        if (items.isEmpty()) return
        val dao = database.spaceWallDao()
        val local = dao.getAll().associateBy { it.id }
        val existing = if (replace) emptyMap() else local
        val accepted = items.filter { (existing[it.id]?.updatedAt ?: Long.MIN_VALUE) <= it.updatedAt }
            .map { it.fromPortableSpacePhoto(context.filesDir, assetPaths, local[it.id]) }
        if (accepted.isNotEmpty()) dao.upsertAll(accepted)
    }

    private fun BookEntity.toPortable(bodyAssetId: String?, coverAssetId: String?) = PortableBook(
        id, title, author, format, lastReadTime, readingProgress, locatorJson, createdAt, isFavorite,
        isCloudOnly, metadataUpdatedAt, bodyAssetId, coverAssetId, remoteLibraryKey, remoteFileName,
        remoteFileSize, remoteFileSha256, isPinned, isManuallyMarkedRead, isHidden, isArchived,
        wantToReadAt
    )

}

internal fun PortableBook.toEntity(
    filePath: String,
    coverPath: String?,
    existingIsCloudOnly: Boolean? = null,
    existingIsArchived: Boolean = false,
    existingWantToReadAt: Long = 0L
) = BookEntity(
    id = id, title = title, author = author, filePath = filePath, coverPath = coverPath,
    format = format, lastReadTime = lastReadTime, readingProgress = readingProgress,
    locatorJson = locatorJson, createdAt = createdAt, isFavorite = isFavorite,
    isCloudOnly = existingIsCloudOnly
        ?: (bodyAssetId == null && (isCloudOnly || filePath.isBlank())),
    remoteLibraryKey = remoteLibraryKey, remoteFileName = remoteFileName,
    remoteFileSize = remoteFileSize, remoteFileSha256 = remoteFileSha256,
    metadataUpdatedAt = metadataUpdatedAt, isPinned = isPinned,
    isManuallyMarkedRead = isManuallyMarkedRead, isHidden = isHidden,
    isArchived = isArchived ?: existingIsArchived,
    wantToReadAt = wantToReadAt ?: existingWantToReadAt
)

private fun stableSuffix(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray())
    .take(8)
    .joinToString("") { "%02x".format(it) }

private fun File.sha256Portable(): String = inputStream().buffered().use { it.sha256Portable() }

private fun InputStream.sha256Portable(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal fun isReaderThemeAssetKind(kind: String): Boolean = kind == "font" || kind == "reader_background"

internal fun PortableAsset.withStableReaderThemeId(): PortableAsset {
    if (!isReaderThemeAssetKind(kind)) return this
    // Restore installs theme files under their content-addressed names.
    return copy(id = "$sha256-${stableSuffix("$kind\u0000$fileName")}", ownerId = fileName)
}

private fun File.isInside(directory: File): Boolean = runCatching {
    canonicalFile.toPath().startsWith(directory.canonicalFile.toPath())
}.getOrDefault(false)
