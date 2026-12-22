package com.huangder.lumibooks.domain.model

/**
 * WebDAV sync configuration.
 * Password is stored separately in [com.huangder.lumibooks.data.local.WebdavTokenStore]
 * for encrypted on-device protection.
 */
data class WebdavConfig(
    val enabled: Boolean = false,
    val serverUrl: String = "",       // e.g. https://dav.example.com/remote.php/dav/
    val username: String = "",
    val syncPath: String = "LumiBooks", // root directory on WebDAV server
    val lastSyncTime: Long = 0,         // epoch millis
    val syncMode: String = "auto",      // "auto" | "manual"
    val syncBookFiles: Boolean = true,
    val syncBookCovers: Boolean = true,
    val syncProfileAndSettings: Boolean = true,
    val syncLibraryOrganization: Boolean = true,
    val syncReadingData: Boolean = true,
    val syncReadingProgressOnly: Boolean = false
) {
    val syncsBookData: Boolean
        get() = syncReadingData

    val syncReadingRecords: Boolean get() = syncReadingData
    val syncReadingDetails: Boolean get() = syncReadingData && !syncReadingProgressOnly
    val syncBookmarks: Boolean get() = syncReadingDetails
    val syncNotes: Boolean get() = syncReadingDetails

    val hasSelectedContent: Boolean
        get() = syncBookFiles || syncProfileAndSettings || syncLibraryOrganization || syncsBookData

    /** Remove leading/trailing whitespace and trailing slashes from serverUrl. */
    fun normalized(): WebdavConfig = copy(
        serverUrl = serverUrl.trim().trimEnd('/'),
        username = username.trim(),
        syncPath = syncPath.trim().trimEnd('/').ifEmpty { "LumiBooks" }
    )
}

enum class WebdavSyncContent {
    BOOK_FILES,
    BOOK_COVERS,
    PROFILE_AND_SETTINGS,
    LIBRARY_ORGANIZATION,
    READING_DATA,
    READING_PROGRESS_ONLY
}
