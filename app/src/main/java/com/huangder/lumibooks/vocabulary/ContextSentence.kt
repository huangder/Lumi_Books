package com.huangder.lumibooks.vocabulary

/** The sentence around a looked-up word, kept in the vocabulary book as its example. */
object ContextSentence {
    private const val MAX_SIDE = 200
    private val ENDS = charArrayOf('.', '!', '?', '。', '！', '？', '…', '\n')

    fun extract(text: CharSequence, start: Int, end: Int): String? {
        if (text.isEmpty() || start < 0 || start >= text.length) return null
        val safeEnd = end.coerceIn(start + 1, text.length)
        var from = start
        val minFrom = (start - MAX_SIDE).coerceAtLeast(0)
        while (from > minFrom && text[from - 1] !in ENDS) from--
        var to = safeEnd
        val maxTo = (safeEnd + MAX_SIDE).coerceAtMost(text.length)
        while (to < maxTo && text[to] !in ENDS) to++
        // Keep the closing punctuation (but not a line break) with the sentence.
        if (to < text.length && text[to] != '\n') to++
        // Object replacement characters stand for images; they are not text.
        val sentence = text.subSequence(from, to).toString().replace('￼', ' ')
            .replace(Regex("\\s+"), " ").trim()
        return sentence.takeIf { it.isNotEmpty() }
    }
}
