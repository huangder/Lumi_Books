package com.huangder.lumibooks.domain.model

/** Ordered content IDs only. Never interpret synced values as paths. */
object NotePhotos {
    const val LIMIT = 9
    const val KIND = "note_photo"
    const val DIR = "note_photos"
    private val id = Regex("[a-f0-9]{64}")

    fun decode(ids: String): List<String> =
        ids.splitToSequence(',').filter { id.matches(it) }.distinct().take(LIMIT).toList()
}
