package com.huangder.lumibooks.domain.model

enum class ReaderPunctuationWidth(val key: String) {
    DEFAULT("default"),
    HALF("half"),
    FULL("full");

    // Unicode width equivalents for common punctuation. Keep letters, numbers and symbols intact.
    internal val mapping: Pair<String, String>?
        get() = when (this) {
            DEFAULT -> null
            HALF -> fullPunctuation to halfPunctuation
            FULL -> halfPunctuation to fullPunctuation
        }

    companion object {
        private const val halfPunctuation = "!\"'(),-.:;?[]{}｡､｢｣"
        private const val fullPunctuation = "！＂＇（），－．：；？［］｛｝。、「」"

        fun fromKey(key: String?): ReaderPunctuationWidth =
            entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
