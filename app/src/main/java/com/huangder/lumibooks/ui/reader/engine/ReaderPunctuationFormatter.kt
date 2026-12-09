package com.huangder.lumibooks.ui.reader.engine

import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import com.huangder.lumibooks.domain.model.ReaderPunctuationWidth

/** Every substitution occupies one UTF-16 code unit, preserving links, spans and reader offsets. */
internal fun formatReaderPunctuation(
    text: CharSequence,
    width: ReaderPunctuationWidth,
    excludedRanges: List<IntRange> = emptyList()
): CharSequence {
    val (source, target) = width.mapping ?: return text
    var converted: StringBuilder? = null
    for (index in text.indices) {
        val position = source.indexOf(text[index])
        if (position < 0 || excludedRanges.any { index in it }) continue
        val builder = converted ?: StringBuilder(text).also { converted = it }
        builder.setCharAt(index, target[position])
    }
    val result = converted?.toString() ?: return text
    return if (text is Spanned) SpannableString(result).also {
        TextUtils.copySpansFrom(text, 0, text.length, Any::class.java, it, 0)
    } else result
}
