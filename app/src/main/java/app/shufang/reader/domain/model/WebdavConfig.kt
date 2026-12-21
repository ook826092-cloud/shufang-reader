package app.shufang.reader.domain.model

/**
 * WebDAV sync configuration.
 * Password is stored separately in [app.shufang.reader.data.local.WebdavTokenStore]
 * for encrypted on-device protection.
 */
data class WebdavConfig(
    val enabled: Boolean = false,
    val serverUrl: String = "",       // e.g. https://dav.example.com/remote.php/dav/
    val username: String = "",
    val syncPath: String = DEFAULT_SYNC_PATH, // root directory on WebDAV server
    val lastSyncTime: Long = 0,         // epoch millis
    val syncMode: String = "auto",      // "auto" | "manual"
    val syncBookFiles: Boolean = true,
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
        syncPath = syncPath.trim().trimEnd('/').ifEmpty { DEFAULT_SYNC_PATH }
    )

    companion object {
        /** 新配置默认目录；已保存的旧目录值（包括历史 `LumiBooks`）原样保留，不丢同步路径。 */
        const val DEFAULT_SYNC_PATH = "Shufang"
    }
}

enum class WebdavSyncContent {
    BOOK_FILES,
    PROFILE_AND_SETTINGS,
    LIBRARY_ORGANIZATION,
    READING_DATA,
    READING_PROGRESS_ONLY
}
