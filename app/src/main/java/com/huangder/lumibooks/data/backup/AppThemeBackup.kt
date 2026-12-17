package com.huangder.lumibooks.data.backup

import android.content.Context
import java.io.File

internal object AppThemeBackup {
    const val KIND = "app_theme"
    const val LIBRARY = "library.json"
    private val photoName = Regex("assets/[A-Za-z0-9_-]{1,64}\\.webp")

    fun directory(context: Context) = File(context.filesDir, "custom_themes")

    fun photoEntry(id: String): String = "assets/$id.webp".also {
        require(photoName.matches(it)) { "Invalid app theme photo ID" }
    }

    fun stageFile(root: File, staging: File, entry: String): File {
        require(isEntry(entry)) { "Invalid app theme backup entry" }
        val source = File(root, entry)
        check(source.isFile && source.length() > 0 && source.canonicalFile == File(root.canonicalFile, entry)) {
            "App theme backup file is missing or invalid: $entry"
        }
        return source.copyTo(File(staging, entry))
    }

    // The public edition can carry the library forward using the archive's file layout.
    fun stageStoredLibrary(context: Context, staging: File): Map<String, File> {
        val root = directory(context)
        if (!File(root, LIBRARY).isFile) return emptyMap()
        val assets = File(root, "assets")
        val photos = if (assets.exists()) checkNotNull(assets.list()) { "Unable to read app theme photos" }
            .map { "assets/$it" }.filter(photoName::matches) else emptyList()
        return (listOf(LIBRARY) + photos).associateWith { stageFile(root, staging, it) }
    }

    fun restoreFiles(assets: List<PortableAsset>, sources: Map<String, File>): Map<String, File> {
        val entries = assets.filter { it.kind == KIND }
        if (entries.isEmpty()) return emptyMap()
        require(entries.all { isEntry(it.ownerId) } && entries.distinctBy { it.ownerId }.size == entries.size &&
            entries.any { it.ownerId == LIBRARY }) { "Invalid app theme backup entries" }
        return entries.associate { asset ->
            val file = sources[asset.id]
            require(file?.isFile == true) { "Missing app theme backup file: ${asset.ownerId}" }
            asset.ownerId to file
        }
    }

    fun target(root: File, entry: String): File {
        require(isEntry(entry)) { "Invalid app theme backup entry" }
        return File(root, entry)
    }

    private fun isEntry(name: String): Boolean = name == LIBRARY || photoName.matches(name)
}
