package com.huangder.lumibooks.data.backup

import com.huangder.lumibooks.data.local.entity.BookFolderCrossRefEntity
import com.huangder.lumibooks.data.local.entity.BookTagCrossRefEntity
import com.huangder.lumibooks.data.local.entity.BookmarkEntity
import com.huangder.lumibooks.data.local.entity.FolderEntity
import com.huangder.lumibooks.data.local.entity.NoteEntity
import com.huangder.lumibooks.data.local.entity.PersonalDictionaryEntryEntity
import com.huangder.lumibooks.data.local.entity.ReadingJournalEventEntity
import com.huangder.lumibooks.data.local.entity.VocabularyWordEntity
import com.huangder.lumibooks.data.local.entity.ReadingRecordEntity
import com.huangder.lumibooks.data.local.entity.SyncTombstoneEntity
import com.huangder.lumibooks.data.local.entity.TagEntity
import com.huangder.lumibooks.data.local.entity.TagGroupEntity
import com.huangder.lumibooks.data.local.entity.AnnotationTagEntity
import com.huangder.lumibooks.data.local.entity.HighlightRuleEntity
import com.huangder.lumibooks.data.local.entity.BookHighlightRuleStateEntity
import com.huangder.lumibooks.data.local.entity.BookHighlightSettingsEntity
import com.huangder.lumibooks.data.local.entity.HighlightRuleExclusionEntity
import org.json.JSONArray
import org.json.JSONObject

data class PortableAsset(
    val id: String,
    val kind: String,
    val ownerId: String,
    val fileName: String,
    val sha256: String,
    val sizeBytes: Long
) {
    val archivePath: String get() = "assets/$fileName"
}

data class PortableBook(
    val id: String,
    val title: String,
    val author: String,
    val format: String,
    val lastReadTime: Long,
    val readingProgress: Float,
    val locatorJson: String?,
    val createdAt: Long,
    val isFavorite: Boolean,
    val isCloudOnly: Boolean,
    val metadataUpdatedAt: Long,
    val bodyAssetId: String?,
    val coverAssetId: String?,
    val remoteLibraryKey: String?,
    val remoteFileName: String?,
    val remoteFileSize: Long,
    val remoteFileSha256: String?,
    val isPinned: Boolean = false,
    val isManuallyMarkedRead: Boolean = false,
    val isHidden: Boolean = false,
    /** Null distinguishes an older sender from an explicit restore. */
    val isArchived: Boolean? = null,
    /** Null for older senders; 0 means explicitly not on the to-read list. */
    val wantToReadAt: Long? = null,
    val sourceSha256: String? = null,
    val missingLocalFile: Boolean = false
)

data class PortableSnapshot(
    val schemaVersion: Int = CURRENT_VERSION,
    val createdAt: Long,
    val sourceDeviceId: String,
    val preferences: List<PortablePreference>,
    val books: List<PortableBook>,
    val folders: List<FolderEntity>,
    val bookFolderLinks: List<BookFolderCrossRefEntity>,
    val tags: List<TagEntity>,
    val bookTagLinks: List<BookTagCrossRefEntity>,
    val readingRecords: List<ReadingRecordEntity>,
    val bookmarks: List<BookmarkEntity>,
    val notes: List<NoteEntity>,
    val tombstones: List<SyncTombstoneEntity>,
    val assets: List<PortableAsset>,
    val highlightRules: List<HighlightRuleEntity> = emptyList(),
    val bookHighlightRuleStates: List<BookHighlightRuleStateEntity> = emptyList(),
    val bookHighlightSettings: List<BookHighlightSettingsEntity> = emptyList(),
    val highlightRuleExclusions: List<HighlightRuleExclusionEntity> = emptyList(),
    val annotationTags: List<AnnotationTagEntity> = emptyList(),
    val tagGroups: List<TagGroupEntity> = emptyList(),
    val hasTagGroups: Boolean = true,
    val bookTagsWithoutGroupId: Set<String> = emptySet(),
    val annotationTagsWithoutGroupId: Set<String> = emptySet(),
    val journalEvents: List<ReadingJournalEventEntity> = emptyList(),
    val vocabulary: List<VocabularyWordEntity> = emptyList(),
    val personalDictionary: List<PersonalDictionaryEntryEntity>? = null,
    val spaceReflections: List<com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity> = emptyList(),
    val spaceWallItems: List<com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity> = emptyList()
) {
    fun toJson(): String = JSONObject().apply {
        put("schemaVersion", schemaVersion)
        put("createdAt", createdAt)
        put("sourceDeviceId", sourceDeviceId)
        put("preferences", preferences.toJsonArray { it.toJson() })
        put("books", books.toJsonArray(::bookToJson))
        put("folders", folders.toJsonArray(::folderToJson))
        put("bookFolderLinks", bookFolderLinks.toJsonArray(::bookFolderLinkToJson))
        put("tags", tags.toJsonArray { item -> tagToJson(item).apply {
            if (!hasTagGroups || item.id in bookTagsWithoutGroupId) remove("groupId")
        } })
        if (hasTagGroups) put("tagGroups", tagGroups.toJsonArray { item -> JSONObject().apply {
            put("id", item.id); put("type", item.type); put("name", item.name)
            put("normalizedName", item.normalizedName); put("updatedAt", item.updatedAt)
            put("isDeleted", item.isDeleted)
        } })
        put("annotationTags", annotationTags.toJsonArray { item -> JSONObject().apply {
            put("name", item.name); put("updatedAt", item.updatedAt); put("isDeleted", item.isDeleted)
            if (hasTagGroups && item.name !in annotationTagsWithoutGroupId) putNullable("groupId", item.groupId)
        } })
        put("bookTagLinks", bookTagLinks.toJsonArray(::bookTagLinkToJson))
        put("readingRecords", readingRecords.toJsonArray(::readingRecordToJson))
        put("bookmarks", bookmarks.toJsonArray(::bookmarkToJson))
        put("notes", notes.toJsonArray(::noteToJson))
        put("tombstones", tombstones.toJsonArray(::tombstoneToJson))
        put("assets", assets.toJsonArray(::assetToJson))
        put("highlightRules", highlightRules.toJsonArray(::highlightRuleToJson))
        put("bookHighlightRuleStates", bookHighlightRuleStates.toJsonArray(::bookHighlightRuleStateToJson))
        put("bookHighlightSettings", bookHighlightSettings.toJsonArray(::bookHighlightSettingsToJson))
        put("highlightRuleExclusions", highlightRuleExclusions.toJsonArray(::highlightRuleExclusionToJson))
        if (journalEvents.isNotEmpty()) put("journalEvents", journalEvents.toJsonArray(::journalEventToJson))
        if (vocabulary.isNotEmpty()) put("vocabulary", vocabulary.toJsonArray(::vocabularyToJson))
        personalDictionary?.let { put("personalDictionary", personalDictionaryToJson(it)) }
        if (spaceReflections.isNotEmpty()) put("spaceReflections", spaceReflections.toJsonArray(::spaceReflectionToJson))
        if (spaceWallItems.isNotEmpty()) put("spaceWallItems", spaceWallItems.toJsonArray(::spaceWallItemToJson))
    }.toString()

    companion object {
        const val CURRENT_VERSION = 1

        fun fromJson(raw: String): PortableSnapshot {
            val root = JSONObject(raw)
            val version = root.optInt("schemaVersion", 0)
            require(version in 1..CURRENT_VERSION) { "Unsupported backup schema version: $version" }
            return PortableSnapshot(
                schemaVersion = version,
                createdAt = root.optLong("createdAt"),
                sourceDeviceId = root.optString("sourceDeviceId"),
                preferences = root.array("preferences").mapObjects(PortablePreference::fromJson),
                books = root.array("books").mapObjects(::bookFromJson),
                folders = root.array("folders").mapObjects(::folderFromJson),
                bookFolderLinks = root.array("bookFolderLinks").mapObjects(::bookFolderLinkFromJson),
                tags = root.array("tags").mapObjects(::tagFromJson),
                annotationTags = root.array("annotationTags").mapObjects {
                    AnnotationTagEntity(it.getString("name"), it.optLong("updatedAt"), it.optBoolean("isDeleted"), it.nullableString("groupId"))
                },
                tagGroups = root.array("tagGroups").mapObjects {
                    TagGroupEntity(it.getString("id"), it.getString("type"), it.optString("name"),
                        it.optString("normalizedName"), it.optLong("updatedAt"), it.optBoolean("isDeleted"))
                },
                hasTagGroups = root.has("tagGroups"),
                bookTagsWithoutGroupId = if (!root.has("tagGroups")) emptySet() else
                    root.array("tags").mapObjects { it }.filterNot { it.has("groupId") }.mapTo(mutableSetOf()) { it.getString("id") },
                annotationTagsWithoutGroupId = if (!root.has("tagGroups")) emptySet() else
                    root.array("annotationTags").mapObjects { it }.filterNot { it.has("groupId") }.mapTo(mutableSetOf()) { it.getString("name") },
                bookTagLinks = root.array("bookTagLinks").mapObjects(::bookTagLinkFromJson),
                readingRecords = root.array("readingRecords").mapObjects(::readingRecordFromJson),
                bookmarks = root.array("bookmarks").mapObjects(::bookmarkFromJson),
                notes = root.array("notes").mapObjects(::noteFromJson),
                tombstones = root.array("tombstones").mapObjects(::tombstoneFromJson),
                assets = root.array("assets").mapObjects(::assetFromJson),
                highlightRules = root.array("highlightRules").mapObjects(::highlightRuleFromJson),
                bookHighlightRuleStates = root.array("bookHighlightRuleStates").mapObjects(::bookHighlightRuleStateFromJson),
                bookHighlightSettings = root.array("bookHighlightSettings").mapObjects(::bookHighlightSettingsFromJson),
                highlightRuleExclusions = root.array("highlightRuleExclusions").mapObjects(::highlightRuleExclusionFromJson),
                journalEvents = root.array("journalEvents").mapObjects(::journalEventFromJson),
                vocabulary = root.array("vocabulary").mapObjects(::vocabularyFromJson),
                personalDictionary = if (root.has("personalDictionary")) {
                    personalDictionaryFromJson(root.getJSONArray("personalDictionary"))
                } else null,
                spaceReflections = root.array("spaceReflections").mapObjects(::spaceReflectionFromJson),
                spaceWallItems = root.array("spaceWallItems").mapObjects(::spaceWallItemFromJson)
            ).flattenLegacyTagHierarchy()
        }
    }
}

private fun bookToJson(book: PortableBook) = JSONObject().apply {
    put("id", book.id)
    put("title", book.title)
    put("author", book.author)
    put("format", book.format)
    put("lastReadTime", book.lastReadTime)
    put("readingProgress", book.readingProgress.toDouble())
    putNullable("locatorJson", book.locatorJson)
    put("createdAt", book.createdAt)
    put("isFavorite", book.isFavorite)
    put("isCloudOnly", book.isCloudOnly)
    put("metadataUpdatedAt", book.metadataUpdatedAt)
    putNullable("bodyAssetId", book.bodyAssetId)
    putNullable("coverAssetId", book.coverAssetId)
    putNullable("remoteLibraryKey", book.remoteLibraryKey)
    putNullable("remoteFileName", book.remoteFileName)
    put("remoteFileSize", book.remoteFileSize)
    putNullable("remoteFileSha256", book.remoteFileSha256)
    put("isPinned", book.isPinned)
    put("isManuallyMarkedRead", book.isManuallyMarkedRead)
    put("isHidden", book.isHidden)
    book.isArchived?.let { put("isArchived", it) }
    book.sourceSha256?.let { put("sourceSha256", it) }
    if (book.missingLocalFile) put("missingLocalFile", true)
    book.wantToReadAt?.let { put("wantToReadAt", it) }
}

private fun bookFromJson(json: JSONObject) = PortableBook(
    id = json.getString("id"),
    title = json.optString("title"),
    author = json.optString("author"),
    format = json.optString("format", "TXT"),
    lastReadTime = json.optLong("lastReadTime"),
    readingProgress = json.optDouble("readingProgress").toFloat(),
    locatorJson = json.nullableString("locatorJson"),
    createdAt = json.optLong("createdAt"),
    isFavorite = json.optBoolean("isFavorite"),
    isCloudOnly = json.optBoolean("isCloudOnly"),
    metadataUpdatedAt = json.optLong("metadataUpdatedAt", json.optLong("createdAt")),
    bodyAssetId = json.nullableString("bodyAssetId"),
    coverAssetId = json.nullableString("coverAssetId"),
    remoteLibraryKey = json.nullableString("remoteLibraryKey"),
    remoteFileName = json.nullableString("remoteFileName"),
    remoteFileSize = json.optLong("remoteFileSize"),
    remoteFileSha256 = json.nullableString("remoteFileSha256"),
    isPinned = json.optBoolean("isPinned", false),
    isManuallyMarkedRead = json.optBoolean("isManuallyMarkedRead", json.optDouble("readingProgress") >= 1.0),
    isHidden = json.optBoolean("isHidden", false),
    isArchived = if (json.has("isArchived")) json.optBoolean("isArchived") else null,
    sourceSha256 = json.nullableString("sourceSha256"),
    missingLocalFile = json.optBoolean("missingLocalFile"),
    wantToReadAt = if (json.has("wantToReadAt")) json.optLong("wantToReadAt") else null
)

private fun folderToJson(item: FolderEntity) = JSONObject().apply {
    put("id", item.id); put("name", item.name); put("normalizedName", item.normalizedName)
    putNullable("parentId", item.parentId); put("createdAt", item.createdAt)
    putNullable("coverPath", item.coverPath); putNullable("previewBookIds", item.previewBookIds)
    put("updatedAt", item.updatedAt)
}

private fun folderFromJson(json: JSONObject) = FolderEntity(
    id = json.getString("id"), name = json.optString("name"),
    normalizedName = json.optString("normalizedName"), parentId = json.nullableString("parentId"),
    createdAt = json.optLong("createdAt"), coverPath = json.nullableString("coverPath"),
    previewBookIds = json.nullableString("previewBookIds"),
    updatedAt = json.optLong("updatedAt", json.optLong("createdAt"))
)

private fun bookFolderLinkToJson(item: BookFolderCrossRefEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("folderId", item.folderId); put("updatedAt", item.updatedAt)
}

private fun bookFolderLinkFromJson(json: JSONObject) = BookFolderCrossRefEntity(
    json.getString("bookId"), json.getString("folderId"), json.optLong("updatedAt")
)

private fun tagToJson(item: TagEntity) = JSONObject().apply {
    put("id", item.id); put("name", item.name); put("normalizedName", item.normalizedName)
    put("createdAt", item.createdAt); putNullable("parentId", item.parentId); put("updatedAt", item.updatedAt)
    putNullable("groupId", item.groupId)
}

private fun tagFromJson(json: JSONObject) = TagEntity(
    id = json.getString("id"), name = json.optString("name"),
    normalizedName = json.optString("normalizedName"), createdAt = json.optLong("createdAt"),
    parentId = json.nullableString("parentId"), updatedAt = json.optLong("updatedAt", json.optLong("createdAt")),
    groupId = json.nullableString("groupId")
)

private fun bookTagLinkToJson(item: BookTagCrossRefEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("tagId", item.tagId); put("updatedAt", item.updatedAt)
}

private fun bookTagLinkFromJson(json: JSONObject) = BookTagCrossRefEntity(
    json.getString("bookId"), json.getString("tagId"), json.optLong("updatedAt")
)

private fun readingRecordToJson(item: ReadingRecordEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("date", item.date); put("duration", item.duration)
    put("listeningDuration", item.listeningDuration)
    put("startTime", item.startTime); put("endTime", item.endTime)
    put("sourceDeviceId", item.sourceDeviceId); put("updatedAt", item.updatedAt)
}

private fun readingRecordFromJson(json: JSONObject) = ReadingRecordEntity(
    bookId = json.getString("bookId"), date = json.getString("date"), duration = json.optLong("duration"),
    listeningDuration = json.optLong("listeningDuration"),
    startTime = json.optLong("startTime"), endTime = json.optLong("endTime"),
    sourceDeviceId = json.optString("sourceDeviceId"), updatedAt = json.optLong("updatedAt")
)

private fun bookmarkToJson(item: BookmarkEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("chapterIndex", item.chapterIndex); put("position", item.position.toDouble())
    putNullable("locatorJson", item.locatorJson); put("title", item.title); put("createdAt", item.createdAt)
    put("syncId", item.syncId); put("updatedAt", item.updatedAt); put("remark", item.remark)
    put("tagsJson", item.tagsJson)
    put("isStale", item.isStale)
}

private fun bookmarkFromJson(json: JSONObject) = BookmarkEntity(
    bookId = json.getString("bookId"), chapterIndex = json.optInt("chapterIndex"),
    position = json.optDouble("position").toFloat(), locatorJson = json.nullableString("locatorJson"),
    title = json.optString("title"), createdAt = json.optLong("createdAt"), syncId = json.optString("syncId"),
    updatedAt = json.optLong("updatedAt", json.optLong("createdAt")),
    remark = json.optString("remark"),
    tagsJson = json.optString("tagsJson", "[]"),
    isStale = json.optBoolean("isStale", false)
)

private fun noteToJson(item: NoteEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("chapterIndex", item.chapterIndex)
    put("startPosition", item.startPosition); put("endPosition", item.endPosition)
    putNullable("startLocatorJson", item.startLocatorJson); putNullable("endLocatorJson", item.endLocatorJson)
    put("selectedText", item.selectedText); put("note", item.note); put("color", item.color)
    put("isNote", item.isNote)
    if (item.photoIds.isNotEmpty()) put("photoIds", item.photoIds)
    put("createdAt", item.createdAt); put("type", item.type); put("syncId", item.syncId)
    put("updatedAt", item.updatedAt)
    put("origin", item.origin)
    putNullable("sourceRuleId", item.sourceRuleId)
    putNullable("sourceMatchKey", item.sourceMatchKey)
    putNullable("styleSnapshotJson", item.styleSnapshotJson)
    put("tagsJson", item.tagsJson)
    put("isStale", item.isStale)
    item.bookProgress?.let { put("bookProgress", it.toDouble()) }
}

private fun noteFromJson(json: JSONObject) = NoteEntity(
    bookId = json.getString("bookId"), chapterIndex = json.optInt("chapterIndex"),
    startPosition = json.optInt("startPosition"), endPosition = json.optInt("endPosition"),
    startLocatorJson = json.nullableString("startLocatorJson"),
    endLocatorJson = json.nullableString("endLocatorJson"), selectedText = json.optString("selectedText"),
    note = json.optString("note"), color = json.optString("color"), createdAt = json.optLong("createdAt"),
    type = json.optString("type", "highlight"), syncId = json.optString("syncId"),
    photoIds = json.optString("photoIds"),
    isNote = json.optBoolean("isNote", json.optString("note").isNotBlank() || json.optString("type") == "note"),
    updatedAt = json.optLong("updatedAt", json.optLong("createdAt")),
    origin = json.optString("origin", "manual"),
    sourceRuleId = json.nullableString("sourceRuleId"),
    sourceMatchKey = json.nullableString("sourceMatchKey"),
    styleSnapshotJson = json.nullableString("styleSnapshotJson"),
    tagsJson = json.optString("tagsJson", "[]"),
    isStale = json.optBoolean("isStale", false),
    bookProgress = if (json.has("bookProgress") && !json.isNull("bookProgress")) {
        json.optDouble("bookProgress").toFloat().takeIf { it.isFinite() }
    } else null
)

private fun highlightRuleToJson(item: HighlightRuleEntity) = JSONObject().apply {
    put("id", item.id); put("name", item.name); put("pattern", item.pattern); put("enabled", item.enabled)
    put("position", item.position); put("targetScope", item.targetScope); putNullableInt("textColor", item.textColor)
    put("underlineMode", item.underlineMode); put("underlineOffset", item.underlineOffset.toDouble())
    put("underlineWidth", item.underlineWidth.toDouble()); put("fontWeight", item.fontWeight)
    put("isItalic", item.isItalic); put("highlightMode", item.highlightMode); putNullableInt("highlightColor", item.highlightColor)
    put("fontType", item.fontType); put("sampleText", item.sampleText); put("rawJson", item.rawJson)
    put("updatedAt", item.updatedAt)
}

private fun highlightRuleFromJson(json: JSONObject) = HighlightRuleEntity(
    id = json.getString("id"), name = json.optString("name"), pattern = json.optString("pattern"),
    enabled = json.optBoolean("enabled", true), position = json.optInt("position"),
    targetScope = json.optInt("targetScope"),
    textColor = if (json.has("textColor") && !json.isNull("textColor")) json.optInt("textColor") else null,
    underlineMode = json.optInt("underlineMode"), underlineOffset = json.optDouble("underlineOffset", 2.0).toFloat(),
    underlineWidth = json.optDouble("underlineWidth", 1.0).toFloat(), fontWeight = json.optInt("fontWeight", 400),
    isItalic = json.optBoolean("isItalic"), highlightMode = json.optInt("highlightMode", 0),
    highlightColor = if (json.has("highlightColor") && !json.isNull("highlightColor")) json.optInt("highlightColor") else null,
    fontType = json.optString("fontType"), sampleText = json.optString("sampleText"),
    rawJson = json.optString("rawJson", "{}"), updatedAt = json.optLong("updatedAt")
)

private fun bookHighlightRuleStateToJson(item: BookHighlightRuleStateEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("ruleId", item.ruleId); put("enabled", item.enabled); put("position", item.position)
}

private fun bookHighlightRuleStateFromJson(json: JSONObject) = BookHighlightRuleStateEntity(
    json.getString("bookId"), json.getString("ruleId"), json.optBoolean("enabled"), json.optInt("position")
)

private fun bookHighlightSettingsToJson(item: BookHighlightSettingsEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("materializeNotes", item.materializeNotes); put("revision", item.revision)
}

private fun bookHighlightSettingsFromJson(json: JSONObject) = BookHighlightSettingsEntity(
    json.getString("bookId"), json.optBoolean("materializeNotes"), json.optLong("revision")
)

private fun highlightRuleExclusionToJson(item: HighlightRuleExclusionEntity) = JSONObject().apply {
    put("bookId", item.bookId); put("ruleId", item.ruleId); put("matchKey", item.matchKey); put("createdAt", item.createdAt)
}

private fun highlightRuleExclusionFromJson(json: JSONObject) = HighlightRuleExclusionEntity(
    json.getString("bookId"), json.getString("ruleId"), json.getString("matchKey"), json.optLong("createdAt")
)

private fun journalEventToJson(item: ReadingJournalEventEntity) = JSONObject().apply {
    put("id", item.id); put("type", item.type); put("bookId", item.bookId)
    put("startedAt", item.startedAt); put("endedAt", item.endedAt); put("durationMs", item.durationMs)
    put("listening", item.listening); put("sourceDeviceId", item.sourceDeviceId); put("updatedAt", item.updatedAt)
}

private fun journalEventFromJson(json: JSONObject) = ReadingJournalEventEntity(
    id = json.getString("id"), type = json.optString("type", ReadingJournalEventEntity.TYPE_SESSION),
    bookId = json.getString("bookId"), startedAt = json.optLong("startedAt"),
    endedAt = json.optLong("endedAt", json.optLong("startedAt")), durationMs = json.optLong("durationMs"),
    listening = json.optBoolean("listening"), sourceDeviceId = json.optString("sourceDeviceId"),
    updatedAt = json.optLong("updatedAt", json.optLong("endedAt"))
)

private fun vocabularyToJson(item: VocabularyWordEntity) = JSONObject().apply {
    put("id", item.id); put("normalized", item.normalized); put("displayWord", item.displayWord)
    put("headword", item.headword); put("pronunciation", item.pronunciation); put("language", item.language)
    put("gloss", item.gloss); put("glossSource", item.glossSource); putNullable("customGloss", item.customGloss)
    putNullable("entryJson", item.entryJson); putNullable("firstBookId", item.firstBookId)
    putNullable("lastBookId", item.lastBookId); putNullable("contextSentence", item.contextSentence)
    put("chapterIndex", item.chapterIndex); put("charOffset", item.charOffset)
    putNullable("locatorJson", item.locatorJson); put("lookupCount", item.lookupCount)
    put("mastered", item.mastered); put("createdAt", item.createdAt); put("updatedAt", item.updatedAt)
    put("deleted", item.deleted)
}

private fun vocabularyFromJson(json: JSONObject) = VocabularyWordEntity(
    id = json.getString("id"), normalized = json.getString("normalized"),
    displayWord = json.optString("displayWord", json.getString("normalized")),
    headword = json.optString("headword"), pronunciation = json.optString("pronunciation"),
    language = json.optString("language"), gloss = json.optString("gloss"),
    glossSource = json.optString("glossSource"), customGloss = json.nullableString("customGloss"),
    entryJson = json.nullableString("entryJson"), firstBookId = json.nullableString("firstBookId"),
    lastBookId = json.nullableString("lastBookId"), contextSentence = json.nullableString("contextSentence"),
    chapterIndex = json.optInt("chapterIndex", -1), charOffset = json.optInt("charOffset", -1),
    locatorJson = json.nullableString("locatorJson"), lookupCount = json.optInt("lookupCount", 1),
    mastered = json.optBoolean("mastered"), createdAt = json.optLong("createdAt"),
    updatedAt = json.optLong("updatedAt", json.optLong("createdAt")), deleted = json.optBoolean("deleted")
)

private fun spaceReflectionToJson(item: com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity) = JSONObject().apply {
    put("id", item.id); put("kind", item.kind); put("text", item.text)
    putNullable("noteSyncId", item.noteSyncId); putNullable("bookId", item.bookId)
    put("createdAt", item.createdAt); put("updatedAt", item.updatedAt); put("deleted", item.deleted)
}

private fun spaceReflectionFromJson(json: JSONObject) = com.huangder.lumibooks.data.local.entity.SpaceReflectionEntity(
    id = json.getString("id"), kind = json.optString("kind"), text = json.optString("text"),
    noteSyncId = json.nullableString("noteSyncId"), bookId = json.nullableString("bookId"),
    createdAt = json.optLong("createdAt"), updatedAt = json.optLong("updatedAt", json.optLong("createdAt")),
    deleted = json.optBoolean("deleted")
)

private fun spaceWallItemToJson(item: com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity) = JSONObject().apply {
    put("id", item.id); put("type", item.type); putNullable("refId", item.refId); putNullable("text", item.text)
    put("x", item.x.toDouble()); put("y", item.y.toDouble()); put("rotation", item.rotation.toDouble())
    put("scale", item.scale.toDouble()); put("z", item.z); putNullable("clip", item.clip)
    put("clipOffset", item.clipOffset.toDouble()); put("styleJson", item.styleJson); put("locked", item.locked)
    put("createdAt", item.createdAt); put("updatedAt", item.updatedAt); put("deleted", item.deleted)
}

private fun spaceWallItemFromJson(json: JSONObject) = com.huangder.lumibooks.data.local.entity.SpaceWallItemEntity(
    id = json.getString("id"), type = json.optString("type"), refId = json.nullableString("refId"),
    text = json.nullableString("text"), x = json.optDouble("x").toFloat(), y = json.optDouble("y").toFloat(),
    rotation = json.optDouble("rotation").toFloat(), scale = json.optDouble("scale", 1.0).toFloat(),
    z = json.optInt("z"), clip = json.nullableString("clip"), clipOffset = json.optDouble("clipOffset", 0.0).toFloat(),
    styleJson = json.optString("styleJson"), locked = json.optBoolean("locked"),
    createdAt = json.optLong("createdAt"), updatedAt = json.optLong("updatedAt", json.optLong("createdAt")),
    deleted = json.optBoolean("deleted")
)

private fun tombstoneToJson(item: SyncTombstoneEntity) = JSONObject().apply {
    put("namespace", item.namespace); put("itemId", item.itemId); put("deletedAt", item.deletedAt)
    put("deviceId", item.deviceId)
}

private fun tombstoneFromJson(json: JSONObject) = SyncTombstoneEntity(
    json.getString("namespace"), json.getString("itemId"), json.optLong("deletedAt"),
    json.optString("deviceId")
)

private fun assetToJson(item: PortableAsset) = JSONObject().apply {
    put("id", item.id); put("kind", item.kind); put("ownerId", item.ownerId); put("fileName", item.fileName)
    put("sha256", item.sha256); put("sizeBytes", item.sizeBytes)
}

private fun assetFromJson(json: JSONObject) = PortableAsset(
    id = json.getString("id"), kind = json.optString("kind"), ownerId = json.optString("ownerId"),
    fileName = json.getString("fileName"), sha256 = json.getString("sha256"), sizeBytes = json.optLong("sizeBytes")
)

private inline fun <T> List<T>.toJsonArray(transform: (T) -> JSONObject): JSONArray =
    JSONArray().also { array -> forEach { array.put(transform(it)) } }

private inline fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> = buildList {
    for (index in 0 until length()) add(transform(getJSONObject(index)))
}

private fun JSONObject.array(key: String): JSONArray = optJSONArray(key) ?: JSONArray()

private fun JSONObject.putNullable(key: String, value: String?) {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
}

private fun JSONObject.putNullableInt(key: String, value: Int?) {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
}

private fun JSONObject.nullableString(key: String): String? =
    takeIf { has(key) && !isNull(key) }?.optString(key)?.takeIf { it.isNotEmpty() }
