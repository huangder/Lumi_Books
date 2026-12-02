package com.huangder.lumibooks.vocabulary

import com.huangder.lumibooks.dictionary.normalizeDictionaryKey

/** A glossed word occurrence inside one chapter's text (end exclusive). */
data class GlossRange(val start: Int, val end: Int, val text: String)

/**
 * Snapshot of every word that should currently be glossed, keyed by normalized form.
 * [version] changes whenever the set changes so per-chapter matches can be cached.
 */
data class GlossIndex(val version: Long = 0L, val forms: Map<String, String> = emptyMap()) {
    val isEmpty: Boolean get() = forms.isEmpty()

    /** Forms written in scripts without spaces between words; these are found by substring search. */
    internal val unspacedForms: List<Pair<String, String>> by lazy {
        forms.entries.filter { (form, _) -> form.any(WordMatcher::isUnspacedScript) }
            .sortedByDescending { it.key.length }
            .map { it.key to it.value }
    }

    companion object {
        val EMPTY = GlossIndex()
    }
}

object WordMatcher {
    /** Longest phrase (in words) that the vocabulary book keeps; longer selections are sentences. */
    const val MAX_PHRASE_WORDS = 4
    private const val MAX_FORM_LENGTH = 64

    /** The vocabulary key for a selection, or null when the selection is not a word or short phrase. */
    fun vocabularyKey(selection: String): String? {
        val trimmed = selection.trim().trim { !it.isLetterOrDigit() }
        if (trimmed.isEmpty() || trimmed.length > MAX_FORM_LENGTH) return null
        if (trimmed.any { it == '\n' }) return null
        if (trimmed.split(Regex("\\s+")).size > MAX_PHRASE_WORDS) return null
        if (trimmed.none { it.isLetter() }) return null
        return normalizeDictionaryKey(trimmed)
    }

    /** Finds every occurrence of an indexed word in [text], including simple English inflections. */
    fun findGlosses(text: CharSequence, index: GlossIndex): List<GlossRange> {
        if (index.isEmpty || text.isEmpty()) return emptyList()
        val result = ArrayList<GlossRange>()
        val phraseHeads = index.forms.keys.filter { ' ' in it }.groupBy { it.substringBefore(' ') }
        var i = 0
        val length = text.length
        while (i < length) {
            val c = text[i]
            if (!isWordChar(c) || isUnspacedScript(c)) { i++; continue }
            var end = i + 1
            while (end < length) {
                val ch = text[end]
                if (isWordChar(ch) && !isUnspacedScript(ch)) { end++; continue }
                // Inner apostrophes and hyphens stay inside the word: don't, well-known.
                if ((ch == '\'' || ch == '’' || ch == '-') && end + 1 < length &&
                    isWordChar(text[end + 1]) && !isUnspacedScript(text[end + 1])) { end += 2; continue }
                break
            }
            val token = text.subSequence(i, end).toString().lowercase()
            val phrase = phraseHeads[token]?.let { matchPhrase(text, i, it) }
            if (phrase != null) {
                result += GlossRange(i, phrase.first, index.forms.getValue(phrase.second))
                i = phrase.first
                continue
            }
            val gloss = lookupToken(token, index)
            if (gloss != null) result += GlossRange(i, end, gloss)
            i = end
        }
        if (index.unspacedForms.isNotEmpty()) addUnspacedMatches(text, index, result)
        result.sortBy { it.start }
        return result
    }

    internal fun lookupToken(token: String, index: GlossIndex): String? {
        index.forms[token]?.let { return it }
        for (candidate in inflectionCandidates(token)) index.forms[candidate]?.let { return it }
        return null
    }

    /** Base forms an English inflected [word] could come from, most likely first. */
    internal fun inflectionCandidates(word: String): List<String> {
        val out = LinkedHashSet<String>()
        fun add(base: String) { if (base.length >= 2 && base != word) out += base }
        val w = word.replace('’', '\'')
        if (w.endsWith("'s")) add(w.dropLast(2))
        if (w.endsWith("s'")) add(w.dropLast(1))
        if (w.length < 4) return out.toList()
        if (w.endsWith("ies")) add(w.dropLast(3) + "y")
        if (w.endsWith("ves")) { add(w.dropLast(3) + "f"); add(w.dropLast(3) + "fe") }
        if (w.endsWith("es")) add(w.dropLast(2))
        if (w.endsWith("s") && !w.endsWith("ss")) add(w.dropLast(1))
        if (w.endsWith("ied")) add(w.dropLast(3) + "y")
        if (w.endsWith("ed")) {
            val stem = w.dropLast(2)
            add(stem); add(stem + "e"); undouble(stem)?.let(::add)
        }
        if (w.endsWith("ying")) add(w.dropLast(4) + "ie")
        if (w.endsWith("ing")) {
            val stem = w.dropLast(3)
            add(stem); add(stem + "e"); undouble(stem)?.let(::add)
        }
        if (w.endsWith("ier")) add(w.dropLast(3) + "y")
        if (w.endsWith("iest")) add(w.dropLast(4) + "y")
        if (w.endsWith("er")) { val stem = w.dropLast(2); add(stem); add(stem + "e"); undouble(stem)?.let(::add) }
        if (w.endsWith("est")) { val stem = w.dropLast(3); add(stem); add(stem + "e"); undouble(stem)?.let(::add) }
        if (w.endsWith("ily")) add(w.dropLast(3) + "y")
        if (w.endsWith("ly")) add(w.dropLast(2))
        return out.toList()
    }

    private fun undouble(stem: String): String? =
        if (stem.length >= 3 && stem.last() == stem[stem.length - 2] && stem.last() !in "aeiouls") stem.dropLast(1) else null

    private fun matchPhrase(text: CharSequence, start: Int, phrases: List<String>): Pair<Int, String>? {
        for (phrase in phrases.sortedByDescending { it.length }) {
            val end = start + phrase.length
            if (end > text.length) continue
            var ok = true
            var p = 0
            var t = start
            while (p < phrase.length && t < text.length) {
                val pc = phrase[p]
                val tc = text[t]
                if (pc == ' ') {
                    if (!tc.isWhitespace()) { ok = false; break }
                    while (t < text.length && text[t].isWhitespace()) t++
                    p++
                    continue
                }
                if (pc != tc.lowercaseChar()) { ok = false; break }
                p++; t++
            }
            if (ok && p == phrase.length && (t >= text.length || !isWordChar(text[t]))) return t to phrase
        }
        return null
    }

    private fun addUnspacedMatches(text: CharSequence, index: GlossIndex, out: MutableList<GlossRange>) {
        val source = text.toString()
        val taken = BooleanArray(source.length)
        out.forEach { range -> for (k in range.start until range.end) taken[k] = true }
        for ((form, gloss) in index.unspacedForms) {
            var from = 0
            while (true) {
                val at = source.indexOf(form, from, ignoreCase = true)
                if (at < 0) break
                val end = at + form.length
                if ((at until end).none { taken[it] }) {
                    out += GlossRange(at, end, gloss)
                    for (k in at until end) taken[k] = true
                }
                from = end
            }
        }
    }

    internal fun isWordChar(c: Char): Boolean = Character.isLetterOrDigit(c) ||
        Character.getType(c) == Character.NON_SPACING_MARK.toInt() ||
        Character.getType(c) == Character.COMBINING_SPACING_MARK.toInt()

    internal fun isUnspacedScript(c: Char): Boolean {
        val block = Character.UnicodeBlock.of(c)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.HIRAGANA || block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.THAI
    }
}
