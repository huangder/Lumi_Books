package com.huangder.lumibooks.ui.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.text.Normalizer
import java.util.Locale

internal data class SettingsSearchEntry(
    @StringRes val title: Int,
    val path: List<Int>,
    val icon: ImageVector,
    val color: Color,
    val pinyin: String,
    val aliases: List<String> = emptyList(),
    val open: (onOpened: () -> Unit) -> Unit
)

internal class IndexedSetting(context: Context, val entry: SettingsSearchEntry) {
    val id = context.resources.getResourceEntryName(entry.title)
    val title = context.getString(entry.title)
    val path = entry.path.joinToString(" › ") { context.getString(it) }
    private val terms = SettingsSearchTerms(title, entry.aliases, entry.pinyin)

    fun rank(query: String): Int? = terms.rank(query)
}

/** Each pipe-separated pronunciation uses spaces to mark syllables for initials. */
internal class SettingsSearchTerms(title: String, aliases: List<String>, pinyin: String) {
    private val labels = (listOf(title) + aliases).map(::normalizeSettingsQuery)
    private val pronunciations = pinyin.split('|')
        .map { it.trim().split(' ').filter(String::isNotEmpty) }
        .filter(List<String>::isNotEmpty)
    private val spellings = pronunciations.map { normalizeSettingsQuery(it.joinToString("")) }
    private val initials = pronunciations.map { syllables -> syllables.map(String::first).joinToString("") }

    fun rank(query: String): Int? = when {
        query.isEmpty() -> null
        query == labels.first() -> 0
        labels.any { it.startsWith(query) } -> 1
        labels.any { query in it } -> 2
        spellings.any { it.startsWith(query) || query.length > 1 && query in it } -> 3
        initials.any { it.startsWith(query) || query.length > 1 && query in it } -> 4
        else -> null
    }
}

internal fun normalizeSettingsQuery(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .filter(Char::isLetterOrDigit)

internal fun findSettings(index: List<IndexedSetting>, query: String): List<IndexedSetting> {
    val normalized = normalizeSettingsQuery(query)
    return index.mapNotNull { item -> item.rank(normalized)?.let { it to item } }
        .sortedBy { it.first }
        .map { it.second }
}

private const val SETTINGS_SEARCH_PREFERENCES = "settings_search"
private const val RECENT_SETTINGS = "recent_settings"
internal const val MAX_RECENT_SETTINGS = 5

internal fun addRecentSetting(recent: List<String>, id: String): List<String> =
    (listOf(id) + recent).distinct().take(MAX_RECENT_SETTINGS)

internal class SettingsSearchHistory(context: Context) {
    private val preferences = context.getSharedPreferences(SETTINGS_SEARCH_PREFERENCES, Context.MODE_PRIVATE)

    fun load(): List<String> = preferences.getString(RECENT_SETTINGS, null).orEmpty()
        .split(',')
        .filter(String::isNotBlank)
        .distinct()
        .take(MAX_RECENT_SETTINGS)

    fun record(id: String): List<String> = addRecentSetting(load(), id).also { recent ->
        preferences.edit().putString(RECENT_SETTINGS, recent.joinToString(",")).apply()
    }
}
