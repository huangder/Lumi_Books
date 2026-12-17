package com.huangder.lumibooks.tts

import java.text.BreakIterator
import java.util.Locale

class TtsTextExtractor {
    companion object {
        internal const val MAX_SENTENCE_LENGTH = 200
        internal const val MAX_CLAUSE_LENGTH = 24
        internal val TERMINATORS = setOf('。', '！', '？', '；', '.', '!', '?', ';')
        internal val CLOSING_PUNCTUATION = setOf('”', '’', '"', '\'', '》', '】', '）', ')')
        private val SOFT_BREAKS = setOf('，', ',', '、', '：', ':')
        private val CLAUSE_BREAKS = TERMINATORS + SOFT_BREAKS + setOf('…', '～', '”', '\n')
        private val FULL_STOPS = setOf('.', '。')
        private val SHORTENABLE_PUNCTUATION = SOFT_BREAKS + FULL_STOPS + setOf('；', ';', '…')
    }

    internal fun boundaryPause(text: String, duration: TtsPauseDuration): Long = when (
        text.trimEnd { it.isWhitespace() || it in CLOSING_PUNCTUATION }.lastOrNull()
    ) {
        in TERMINATORS, '…' -> duration.sentenceMillis
        in SOFT_BREAKS -> duration.phraseMillis
        else -> 0L
    }

    internal fun shortenPlaybackPause(text: String): String {
        // Keep question/exclamation marks for intonation. Replace softer punctuation in place
        // so range callback offsets still refer to the same characters.
        val end = text.indexOfLast { !it.isWhitespace() && it !in CLOSING_PUNCTUATION }
        if (end < 0 || text[end] !in SHORTENABLE_PUNCTUATION) return text
        var start = end
        while (start > 0 && text[start - 1] in SHORTENABLE_PUNCTUATION) start--
        return text.replaceRange(start, end + 1, " ".repeat(end - start + 1)).trimEnd()
    }

    fun extractPageText(
        chapterText: String,
        startCharOffset: Int,
        endCharOffset: Int
    ): String {
        val safeStart = startCharOffset.coerceIn(0, chapterText.length)
        val safeEnd = endCharOffset.coerceIn(safeStart, chapterText.length)
        return normalize(chapterText.substring(safeStart, safeEnd))
    }

    fun splitIntoSentences(text: String): List<String> {
        val normalized = normalize(text)
        if (normalized.isBlank()) return emptyList()

        val sentences = mutableListOf<String>()
        val buffer = StringBuilder()
        var index = 0
        while (index < normalized.length) {
            val char = normalized[index]
            buffer.append(char)

            if (isSentenceTerminatorAt(normalized, index)) {
                val end = consumeSentenceEnd(normalized, index)
                while (index + 1 < end) {
                    index++
                    buffer.append(normalized[index])
                }
                flush(buffer, sentences)
            } else if (char == '\n' && index + 1 < normalized.length && normalized[index + 1] == '\n') {
                flush(buffer, sentences)
            } else if (buffer.length >= MAX_SENTENCE_LENGTH) {
                flushLongBuffer(buffer, sentences)
            }
            index++
        }
        flush(buffer, sentences)
        return sentences
    }

    /**
     * Splits source text without losing its original character offsets. The text sent to a remote
     * service is normalized, while offsets always address the unmodified source text.
     */
    fun splitIntoSegments(
        text: String,
        baseCharacterOffset: Int = 0,
        startCharacterOffset: Int? = null
    ): List<TtsTextSegment> {
        if (text.isBlank()) return emptyList()
        val localStart = startCharacterOffset
            ?.minus(baseCharacterOffset)
            ?.coerceIn(0, text.length)
            ?: 0
        if (localStart >= text.length) return emptyList()

        val segments = mutableListOf<TtsTextSegment>()
        var start = localStart
        var index = localStart
        while (index < text.length) {
            val char = text[index]
            val paragraphBreak = char == '\n' && index + 1 < text.length && text[index + 1] == '\n'
            val reachedLimit = index - start + 1 >= MAX_SENTENCE_LENGTH
            val sentenceTerminator = isSentenceTerminatorAt(text, index)
            if (sentenceTerminator || paragraphBreak || reachedLimit) {
                var end = index + 1
                if (sentenceTerminator) {
                    end = consumeSentenceEnd(text, index)
                } else if (reachedLimit) {
                    val softBreak = text.substring(start, end).indexOfLast { it in SOFT_BREAKS }
                    if (softBreak >= MAX_SENTENCE_LENGTH / 2) end = start + softBreak + 1
                }
                appendSegment(
                    text,
                    start,
                    end,
                    baseCharacterOffset,
                    segments,
                    canContinueAcrossPage = !reachedLimit
                )
                start = end
                index = end
                continue
            }
            index++
        }
        appendSegment(text, start, text.length, baseCharacterOffset, segments)
        return segments
    }

    /**
     * Returns the index of the segment that contains [characterOffset]. Offsets that fall inside
     * skipped whitespace land on the following segment; offsets past the last segment land on it.
     */
    fun segmentIndexForOffset(segments: List<TtsTextSegment>, characterOffset: Int): Int {
        if (segments.isEmpty()) return -1
        val index = segments.indexOfFirst { characterOffset < it.endCharacterOffset }
        return if (index >= 0) index else segments.lastIndex
    }

    /**
     * Returns the text to send to a speech engine while keeping the original segment unchanged
     * for highlighting and source-offset mapping. Android engines may produce no audible output
     * for short fragments such as "1。", "好。" or "好的.". Blank their trailing full stops
     * without shifting range callbacks for text inside quotes/brackets.
     */
    fun playbackText(text: String): String {
        val trimmed = text.trim()
        val content = trimmed.trim { it.isWhitespace() || it.isPunctuation() }
        if (content.isEmpty() || graphemeCount(content, 0, content.length) > 2) return text
        var suffixStart = text.length
        while (suffixStart > 0 &&
            (text[suffixStart - 1].isWhitespace() || text[suffixStart - 1] in FULL_STOPS ||
                text[suffixStart - 1] in CLOSING_PUNCTUATION)
        ) suffixStart--
        if (text.substring(suffixStart).none { it in FULL_STOPS }) return text
        return buildString {
            append(text, 0, suffixStart)
            text.substring(suffixStart).forEach { append(if (it in FULL_STOPS) ' ' else it) }
        }.trimEnd()
    }

    /** True when a segment contains at least one non-whitespace, non-punctuation character. */
    fun hasSpeakableContent(text: String): Boolean = text.any { char ->
        !char.isWhitespace() && !char.isPunctuation()
    }

    /**
     * Splits a logical sentence into subtitle-sized clauses while retaining source offsets.
     * Punctuation stays with the preceding clause and long unpunctuated text is split only at
     * word or grapheme boundaries.
     */
    fun splitIntoClauses(
        segment: TtsTextSegment,
        maxClauseLength: Int = MAX_CLAUSE_LENGTH
    ): List<TtsTextSegment> {
        require(maxClauseLength > 0) { "maxClauseLength must be positive" }
        if (segment.text.isBlank()) return emptyList()

        val clauses = mutableListOf<TtsTextSegment>()
        var start = 0
        var index = 0
        while (index < segment.text.length) {
            if (isClauseBreakAt(segment.text, index)) {
                var end = index + 1
                while (
                    end < segment.text.length &&
                    (isClauseBreakAt(segment.text, end) ||
                        segment.text[end] in CLOSING_PUNCTUATION)
                ) {
                    end++
                }
                appendClauseRange(segment, start, end, maxClauseLength, clauses)
                start = end
                index = end
            } else {
                index++
            }
        }
        appendClauseRange(segment, start, segment.text.length, maxClauseLength, clauses)
        return clauses
    }

    data class MergeResult(
        val mergedText: String,
        val consumedSourceChars: Int
    )

    /**
     * True when [text] does not end with a sentence terminator, closing punctuation,
     * or paragraph break — indicating the sentence is likely split across a page boundary.
     */
    fun isTrailing(text: String): Boolean {
        if (text.isBlank()) return false
        val last = text.trimEnd().last()
        return last !in TERMINATORS && last !in CLOSING_PUNCTUATION
    }

    /**
     * Merges an incomplete trailing sentence with continuation raw text.
     * Stops at a sentence terminator, paragraph boundary, or [maxTotalLength].
     */
    fun mergeTrailingSentence(
        trailing: String,
        continuationRawText: String,
        maxTotalLength: Int = MAX_SENTENCE_LENGTH
    ): MergeResult {
        val budget = maxTotalLength - trailing.length
        if (budget <= 0 || continuationRawText.isBlank()) {
            return MergeResult(trailing.trim(), 0)
        }

        val merged = StringBuilder(trailing)
        var rawIndex = 0
        val raw = continuationRawText
        while (rawIndex < raw.length && merged.length < maxTotalLength) {
            val char = raw[rawIndex]
            when {
                char == '\uFFFC' || char == '\u200B' -> {
                    rawIndex++
                }
                char == '\r' -> {
                    val lineBreakLength = if (rawIndex + 1 < raw.length && raw[rawIndex + 1] == '\n') 2 else 1
                    val nextIndex = rawIndex + lineBreakLength
                    if (nextIndex < raw.length && (raw[nextIndex] == '\r' || raw[nextIndex] == '\n')) break
                    merged.append('\n')
                    rawIndex = nextIndex
                }
                char == '\n' -> {
                    if (rawIndex + 1 < raw.length && raw[rawIndex + 1] == '\n') break
                    merged.append(char)
                    rawIndex++
                }
                else -> {
                    merged.append(char)
                    rawIndex++
                    if (isSentenceTerminatorAt(raw, rawIndex - 1)) {
                        val sentenceEnd = consumeSentenceEnd(raw, rawIndex - 1)
                        val available = maxTotalLength - merged.length
                        val appendEnd = minOf(sentenceEnd, rawIndex + available)
                        if (appendEnd > rawIndex) {
                            merged.append(raw, rawIndex, appendEnd)
                            rawIndex = appendEnd
                        }
                        break
                    }
                }
            }
        }
        return MergeResult(merged.toString().trim(), rawIndex)
    }

    private fun appendSegment(
        source: String,
        start: Int,
        end: Int,
        baseCharacterOffset: Int,
        output: MutableList<TtsTextSegment>,
        canContinueAcrossPage: Boolean = true
    ) {
        if (start >= end) return
        val normalized = normalize(source.substring(start, end))
        if (normalized.isNotEmpty()) {
            output += TtsTextSegment(
                text = normalized,
                startCharacterOffset = baseCharacterOffset + start,
                endCharacterOffset = baseCharacterOffset + end,
                canContinueAcrossPage = canContinueAcrossPage
            )
        }
    }

    private fun appendClauseRange(
        segment: TtsTextSegment,
        rawStart: Int,
        rawEnd: Int,
        maxClauseLength: Int,
        output: MutableList<TtsTextSegment>
    ) {
        var start = rawStart
        var end = rawEnd
        while (start < end && segment.text[start].isWhitespace()) start++
        while (end > start && segment.text[end - 1].isWhitespace()) end--
        if (start >= end) return

        while (graphemeCount(segment.text, start, end) > maxClauseLength) {
            val hardLimit = graphemeBoundaryAt(segment.text, start, end, maxClauseLength)
            val wordBoundary = lastWhitespaceBoundary(segment.text, start, hardLimit)
                .takeIf { it > start }
            val splitEnd = wordBoundary ?: hardLimit
            appendClause(segment, start, splitEnd, output)
            start = splitEnd
            while (start < end && segment.text[start].isWhitespace()) start++
        }
        appendClause(segment, start, end, output)
    }

    private fun appendClause(
        segment: TtsTextSegment,
        start: Int,
        end: Int,
        output: MutableList<TtsTextSegment>
    ) {
        if (start >= end) return
        output += TtsTextSegment(
            text = segment.text.substring(start, end),
            startCharacterOffset = segment.startCharacterOffset + start,
            endCharacterOffset = segment.startCharacterOffset + end,
            canContinueAcrossPage = false
        )
    }

    private fun graphemeCount(text: String, start: Int, end: Int): Int {
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(text.substring(start, end))
        var count = 0
        var boundary = iterator.first()
        while (boundary != BreakIterator.DONE) {
            val next = iterator.next()
            if (next == BreakIterator.DONE) break
            count++
            boundary = next
        }
        return count
    }

    private fun graphemeBoundaryAt(text: String, start: Int, end: Int, count: Int): Int {
        val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
        iterator.setText(text.substring(start, end))
        var boundary = iterator.first()
        repeat(count) {
            val next = iterator.next()
            if (next == BreakIterator.DONE) return end
            boundary = next
        }
        return start + boundary
    }

    private fun lastWhitespaceBoundary(text: String, start: Int, endExclusive: Int): Int {
        if (endExclusive < text.length && text[endExclusive].isWhitespace()) return endExclusive
        var index = endExclusive
        while (index > start) {
            if (text[index - 1].isWhitespace()) return index - 1
            index--
        }
        return start
    }

    private fun normalize(text: String): String {
        return text
            .replace('\uFFFC', ' ')
            .replace('\u200B', ' ')
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("[\\t\\u00A0 ]+"), " ")
            .replace(Regex(" *\\n *"), "\n")
            .trim()
    }

    /**
     * Consumes a terminator run, its closing quotes/brackets, and any terminators immediately
     * following those closers. This keeps strings such as "？）。" and "？！" in one segment.
     */
    private fun consumeSentenceEnd(text: String, terminatorIndex: Int): Int {
        var end = (terminatorIndex + 1).coerceAtMost(text.length)
        while (end < text.length) {
            val before = end
            while (end < text.length && text[end] in CLOSING_PUNCTUATION) end++
            while (end < text.length && isSentenceTerminatorAt(text, end)) end++
            if (end == before) break
        }
        return end
    }

    private fun isSentenceTerminatorAt(text: String, index: Int): Boolean {
        if (index !in text.indices || text[index] !in TERMINATORS) return false
        return !isDecimalPointAt(text, index)
    }

    private fun isClauseBreakAt(text: String, index: Int): Boolean {
        if (index !in text.indices || text[index] !in CLAUSE_BREAKS) return false
        return !isDecimalPointAt(text, index)
    }

    private fun isDecimalPointAt(text: String, index: Int): Boolean =
        text.getOrNull(index) == '.' &&
            text.getOrNull(index - 1)?.isDigit() == true &&
            text.getOrNull(index + 1)?.isDigit() == true

    private fun Char.isPunctuation(): Boolean = when (Character.getType(this)) {
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
        Character.FINAL_QUOTE_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt() -> true
        else -> false
    }

    private fun flushLongBuffer(buffer: StringBuilder, output: MutableList<String>) {
        val splitAt = buffer.indexOfLast { it in SOFT_BREAKS }
            .takeIf { it >= MAX_SENTENCE_LENGTH / 2 }
            ?.plus(1)
            ?: MAX_SENTENCE_LENGTH
        val sentence = buffer.substring(0, splitAt).trim()
        if (sentence.isNotEmpty()) output += sentence
        buffer.delete(0, splitAt)
    }

    private fun flush(buffer: StringBuilder, output: MutableList<String>) {
        val sentence = buffer.toString().trim()
        if (sentence.isNotEmpty()) output += sentence
        buffer.clear()
    }
}
