package com.huangder.lumibooks.replacement

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.huangder.lumibooks.domain.model.moveRule
import java.util.UUID
import org.json.JSONArray

/** Definitions are shared; activation and execution order belong exclusively to each book. */
internal object SharedReplacementRules {
    const val LOCAL_KEY_PREFIX = "local_replacement_library_"
    private const val LEGACY_PREFIX = "local_replacement_rules_"
    private val groupOrderKey = stringPreferencesKey("${LOCAL_KEY_PREFIX}group_sequence")
    private val groupsKey = stringSetPreferencesKey("${LOCAL_KEY_PREFIX}groups")
    private val libraryKey = stringPreferencesKey("${LOCAL_KEY_PREFIX}definitions_v1")
    private fun bookEnabledKey(bookId: String) = booleanPreferencesKey("${LOCAL_KEY_PREFIX}enabled_$bookId")
    private fun selectedKey(bookId: String) = stringSetPreferencesKey("${LOCAL_KEY_PREFIX}selected_$bookId")
    private fun orderKey(bookId: String) = stringPreferencesKey("${LOCAL_KEY_PREFIX}order_$bookId")

    /** One atomic migration imports even books that have not been opened since the upgrade. */
    fun migrate(preferences: MutablePreferences) {
        // Keep an encoded empty library as the migration marker, so deleted rules never reappear.
        if (preferences[libraryKey] != null) return
        val library = mutableListOf<ReplacementRule>()
        val legacy = preferences.asMap().entries.filter { it.key.name.startsWith(LEGACY_PREFIX) }
            .sortedBy { it.key.name }
        for ((key, value) in legacy) {
            val bookId = key.name.removePrefix(LEGACY_PREFIX)
            val book = BookReplacementRules.decode(value as? String)
            val selected = mutableSetOf<String>()
            val order = mutableListOf<String>()
            for (rule in book.rules) {
                val definition = rule.copy(enabled = false)
                val shared = library.firstOrNull {
                    // Two identical stages in the same book may intentionally run twice.
                    it.id !in order && it.copy(id = "") == definition.copy(id = "")
                } ?: run {
                    var id = rule.id
                    var suffix = 0
                    // Copied legacy IDs may refer to different rules in different books.
                    while (library.any { it.id == id }) {
                        id = UUID.nameUUIDFromBytes("${key.name}\u0000${rule.id}\u0000${suffix++}"
                            .toByteArray(Charsets.UTF_8)).toString()
                    }
                    definition.copy(id = id).also(library::add)
                }
                if (rule.enabled) selected += shared.id
                order += shared.id
            }
            preferences[bookEnabledKey(bookId)] = book.enabled
            preferences[selectedKey(bookId)] = selected
            preferences[orderKey(bookId)] = JSONArray(order.distinct()).toString()
        }
        preferences[libraryKey] = BookReplacementRules(rules = library).encode()
        // Leave the legacy values intact for data compatibility; only the new keys are read now.
    }

    fun read(preferences: Preferences, bookId: String): BookReplacementRules {
        val follows = preferences[bookEnabledKey(bookId)] == null && preferences[selectedKey(bookId)] == null
        val selected = preferences[selectedKey(bookId)].orEmpty()
        val rules = BookReplacementRules.decode(preferences[libraryKey]).rules
        val order = runCatching { JSONArray(preferences[orderKey(bookId)] ?: "[]") }.getOrDefault(JSONArray())
        val byId = rules.associateBy(ReplacementRule::id)
        val orderedIds = (0 until order.length()).map { order.optString(it) }.distinct()
        val orderedSet = orderedIds.toSet()
        val ordered = orderedIds.mapNotNull(byId::get) + rules.filter { it.id !in orderedSet }
        return BookReplacementRules(
            enabled = preferences[bookEnabledKey(bookId)] ?: ordered.any { it.defaultOn },
            followsDefaults = follows,
            groups = groupNames(preferences, rules),
            groupOrder = groupOrder(preferences),
            rules = ordered.map {
                it.copy(enabled = if (follows) it.defaultOn else it.id in selected)
            }
        )
    }

    /** The shared definitions in library order, independent of any book. */
    fun library(preferences: Preferences): List<ReplacementRule> =
        BookReplacementRules.decode(preferences[libraryKey]).rules.map { it.copy(enabled = false) }

    private fun groupNames(prefs: Preferences, rules: List<ReplacementRule>) =
        prefs[groupsKey].orEmpty() + rules.map { it.group }.filter { it.isNotBlank() }

    private fun groupOrder(prefs: Preferences): List<String> {
        val array = runCatching { JSONArray(prefs[groupOrderKey] ?: "[]") }.getOrNull() ?: return emptyList()
        return (0 until array.length()).map { array.optString(it) }.distinct()
    }

    fun defaults(prefs: Preferences): BookReplacementRules {
        val rules = library(prefs).map { it.copy(enabled = it.defaultOn) }
        return BookReplacementRules(true, rules, groupNames(prefs, rules), groupOrder = groupOrder(prefs))
    }

    fun changeDefaults(prefs: MutablePreferences, change: (BookReplacementRules) -> BookReplacementRules) {
        migrate(prefs)
        val next = change(defaults(prefs))
        val deleted = library(prefs).map { it.id }.toSet() - next.rules.map { it.id }.toSet()
        if (deleted.isNotEmpty()) deleteDefinitions(prefs, deleted)
        val definitions = next.rules.map { it.copy(defaultOn = it.enabled, enabled = false) }
        prefs[groupOrderKey] = JSONArray(next.orderedGroups()).toString()
        prefs[groupsKey] = next.groups
        prefs[libraryKey] = BookReplacementRules(rules = definitions).encode()
    }

    fun updateDefinition(preferences: MutablePreferences, rule: ReplacementRule) {
        require(ReplacementProgram.validate(rule) == null) { "Invalid replacement rule" }
        migrate(preferences)
        val rules = library(preferences)
        check(rules.any { it.id == rule.id }) { "Replacement rule was deleted" }
        preferences[libraryKey] = BookReplacementRules(
            rules = rules.map { if (it.id == rule.id) rule.copy(enabled = false) else it }
        ).encode()
    }

    fun moveDefinition(preferences: MutablePreferences, id: String, delta: Int) {
        migrate(preferences)
        val rules = library(preferences)
        val moved = rules.moveRule(id, delta, ReplacementRule::id)
        if (moved !== rules) preferences[libraryKey] = BookReplacementRules(rules = moved).encode()
    }

    /** Removes definitions everywhere, including every book's selection and order. */
    fun deleteDefinitions(preferences: MutablePreferences, ids: Set<String>) {
        migrate(preferences)
        if (ids.isEmpty()) return
        val remaining = library(preferences).filterNot { it.id in ids }
        preferences[libraryKey] = BookReplacementRules(rules = remaining).encode()
        val keys = preferences.asMap().keys.map { it.name }
        for (name in keys) {
            when {
                name.startsWith("${LOCAL_KEY_PREFIX}selected_") -> {
                    val key = stringSetPreferencesKey(name)
                    val current = preferences[key].orEmpty()
                    if (current.any { it in ids }) preferences[key] = current - ids
                }
                name.startsWith("${LOCAL_KEY_PREFIX}order_") -> {
                    val key = stringPreferencesKey(name)
                    val order = runCatching { JSONArray(preferences[key] ?: "[]") }.getOrDefault(JSONArray())
                    val kept = (0 until order.length()).map { order.optString(it) }.filterNot { it in ids }
                    preferences[key] = JSONArray(kept).toString()
                }
            }
        }
    }

    /**
     * Appends imported definitions. Identical definitions are skipped; a colliding ID with
     * different content receives a new ID so neither side is overwritten.
     */
    fun importDefinitions(preferences: MutablePreferences, incoming: List<ReplacementRule>): ReplacementImportCounts {
        migrate(preferences)
        val library = library(preferences).toMutableList()
        var added = 0
        var skipped = 0
        for (raw in incoming) {
            val rule = raw.copy(enabled = false)
            if (library.any { it.copy(id = "") == rule.copy(id = "") }) {
                skipped++
                continue
            }
            val id = rule.id.takeIf { candidate -> candidate.isNotBlank() && library.none { it.id == candidate } }
                ?: UUID.randomUUID().toString()
            library += rule.copy(id = id)
            added++
        }
        preferences[libraryKey] = BookReplacementRules(rules = library).encode()
        return ReplacementImportCounts(added, skipped)
    }

    /** Called inside DataStore.edit so simultaneous book edits cannot overwrite each other. */
    fun update(
        preferences: MutablePreferences,
        bookId: String,
        transform: (BookReplacementRules) -> BookReplacementRules
    ) {
        migrate(preferences)
        val before = read(preferences, bookId)
        val next = transform(before)
        if (next.restoreDefaults) {
            preferences.remove(bookEnabledKey(bookId))
            preferences.remove(selectedKey(bookId))
            preferences.remove(orderKey(bookId))
            return
        }
        preferences[groupsKey] = next.groups
        val rules = next.rules.distinctBy(ReplacementRule::id)
        val previous = BookReplacementRules.decode(preferences[libraryKey]).rules
        val byId = rules.associateBy(ReplacementRule::id)
        val previousIds = previous.mapTo(mutableSetOf()) { it.id }
        // A book's reorder does not shuffle the library shown to newly opened books.
        val definitions = previous.mapNotNull { byId[it.id] } + rules.filter { it.id !in previousIds }
        preferences[libraryKey] = BookReplacementRules(rules = definitions.map { it.copy(enabled = false) }).encode()
        if (before.followsDefaults && next.enabled == before.enabled && next.rules.size == before.rules.size &&
            next.rules.filter { it.enabled }.map { it.id } == before.rules.filter { it.enabled }.map { it.id } &&
            next.rules.map { it.id }.filter { it in previousIds } == previous.map { it.id }) return
        preferences[bookEnabledKey(bookId)] = next.enabled
        preferences[selectedKey(bookId)] = rules.filter(ReplacementRule::enabled).mapTo(mutableSetOf()) { it.id }
        preferences[orderKey(bookId)] = JSONArray(rules.map(ReplacementRule::id)).toString()

        // Deletion is shared, including selections in other books. It never changes their master switch.
        val ids = rules.mapTo(mutableSetOf()) { it.id }
        val selections = preferences.asMap().keys.filter { it.name.startsWith("${LOCAL_KEY_PREFIX}selected_") }
        for (key in selections) {
            val selectionKey = stringSetPreferencesKey(key.name)
            val current = preferences[selectionKey].orEmpty()
            if (current.any { it !in ids }) preferences[selectionKey] = current.intersect(ids)
        }
    }
}

internal data class ReplacementImportCounts(val added: Int, val skipped: Int)
