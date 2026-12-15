package com.huangder.lumibooks.util.parser

import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Editable
import android.text.Html
import android.text.Layout
import android.text.Spannable
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.ImageSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.text.style.URLSpan
import org.xml.sax.XMLReader
import kotlin.math.roundToInt

/** The width and its maximum are both relative to the same parent box. */
internal data class ReaderImageWidth(val width: String?, val maxWidth: String?)

/** An occurrence, not a resource: the same image can be a portrait, a link and a full page. */
internal data class ReaderImageSpec(
    val source: String,
    val containers: List<ReaderImageWidth>,
    val height: String,
    val side: String?,
    val alignment: String?,
    val inline: Boolean,
    val banner: Boolean,
    val caption: Boolean,
    val decoration: Boolean,
    val href: String? = null
) {
    fun bounds(w: Int, h: Int, column: Int, pageHeight: Int, density: Float, em: Float,
               single: Boolean): ReaderImageBounds? {
        if (w <= 0 || h <= 0 || column <= 0) return null
        if (single) return ReaderImageSizing.fitBounds(w, h, column, pageHeight)
        var width = column
        for (box in containers) {
            val parent = width
            fun resolve(value: String?) = value?.let {
                ReaderImageSizeHint(it).resolveWidthPx(parent, density, em)
            } ?: parent
            width = minOf(parent, resolve(box.width), resolve(box.maxWidth))
        }
        val heightHint = height.takeUnless { it.endsWith("%") }?.let {
            ReaderImageSizeHint(it).resolveWidthPx(column, density, em)
        }
        val limit = when {
            inline -> (heightHint ?: (em * 1.25f).roundToInt()).coerceIn(1, (em * 2.5f).roundToInt().coerceAtLeast(1))
            pageHeight <= 0 -> 0
            banner -> {
                // Prefer edge-to-edge artwork on portrait phones if the two-line heading and
                // several text lines still fit. Very tall or landscape art keeps the 28% cap.
                val natural = (width.toDouble() * h / w).roundToInt()
                val room = minOf(pageHeight * .38f, pageHeight - 13 * em)
                if (natural <= room) natural else (pageHeight * .28f).roundToInt()
            }
            caption -> (pageHeight - 4 * em).roundToInt().coerceAtLeast(pageHeight / 2)
            else -> pageHeight - 2
        }
        val maximum = if (heightHint != null && !inline) {
            if (limit > 0) minOf(limit, heightHint) else heightHint
        } else limit
        return ReaderImageSizing.bounds(w, h, width, allowUpscale = banner,
            contentHeight = maximum.coerceAtLeast(if (pageHeight > 0) 1 else 0))
    }
}

internal enum class ReaderBlockRole { TEXT, HEADING, NUMBER, SUBHEADING, ALIGNED, CAPTION, LIST, QUOTE, DIVIDER }
internal data class ReaderBlockStyle(val role: ReaderBlockRole, val alignment: String?,
    val bold: Boolean, val italic: Boolean, val underline: Boolean, val scale: Float?)

/** Immutable markers are retained across punctuation, replacement, selection and page slices. */
internal class ReaderBlock(val role: ReaderBlockRole, val alignment: String?)
internal class ReaderArt(val spec: ReaderImageSpec)
internal class ReaderPaper(val drawable: Drawable)

internal fun bookAlignment(value: String?) = when (value) {
    "right", "end" -> Layout.Alignment.ALIGN_OPPOSITE
    "center" -> Layout.Alignment.ALIGN_CENTER
    else -> Layout.Alignment.ALIGN_NORMAL
}

internal class ReaderBlockHandler(private val styles: List<ReaderBlockStyle>) : Html.TagHandler {
    private val starts = IntArray(styles.size) { -1 }
    override fun handleTag(opening: Boolean, tag: String, output: Editable, xmlReader: XMLReader) {
        if (!opening || tag.length < 6 || !tag.startsWith("lumi")) return
        val id = tag.substring(5).toIntOrNull()?.takeIf { it in styles.indices } ?: return
        if (tag[4] == 's') {
            starts[id] = output.length
            return
        }
        if (tag[4] != 'e') return
        val start = starts[id]
        if (start !in 0 until output.length) return
        val style = styles[id]
        val role = style.role
        fun mark(span: Any) = output.setSpan(span, start, output.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (role != ReaderBlockRole.TEXT) mark(ReaderBlock(role, style.alignment))
        val factor = when (role) {
            ReaderBlockRole.NUMBER -> 0.72f
            ReaderBlockRole.CAPTION -> 0.88f
            ReaderBlockRole.SUBHEADING -> 1.12f
            ReaderBlockRole.DIVIDER -> 0.8f
            else -> style.scale?.coerceIn(.8f, 1.35f)
        }
        if (factor != null) mark(RelativeSizeSpan(factor))
        if (style.bold || role == ReaderBlockRole.SUBHEADING) mark(StyleSpan(Typeface.BOLD))
        if (style.italic) mark(StyleSpan(Typeface.ITALIC))
        if (style.underline) mark(UnderlineSpan())
    }
}

internal const val READER_ART_PREFIX = "lumi-reflow-art-"

internal fun List<ReaderImageSpec>.occurrence(source: String?): ReaderImageSpec? =
    if (source?.startsWith(READER_ART_PREFIX) == true)
        source.substring(READER_ART_PREFIX.length).toIntOrNull()?.let(::getOrNull)
    else null

/** Remove temporary occurrence IDs before firing image links or publishing a chapter. */
internal fun Spannable.restoreBookImages(
    images: List<ReaderImageSpec>, chapterPath: String, vectors: Map<String, ByteArray>
) {
    // Html.fromHtml forcibly changes ParagraphStyle to SPAN_PARAGRAPH before all
    // paragraph terminators exist. Apply these only once conversion has finished.
    getSpans(0, length, ReaderBlock::class.java).forEach { block ->
        val alignment = block.alignment ?: return@forEach
        if (block.role != ReaderBlockRole.NUMBER) setSpan(AlignmentSpan.Standard(bookAlignment(alignment)),
            getSpanStart(block), getSpanEnd(block), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    if (images.isEmpty()) return
    getSpans(0, length, ImageSpan::class.java).forEach { span ->
        val spec = images.occurrence(span.source) ?: return@forEach
        val start = getSpanStart(span)
        val end = getSpanEnd(span)
        val flags = getSpanFlags(span)
        removeSpan(span)
        val vector = vectors[spec.source]
        val source = if (vector != null) {
            // Inline SVGs have no ZIP entry. Use the same preview path as embedded images.
            "data:image/svg+xml;base64," + android.util.Base64.encodeToString(vector, android.util.Base64.NO_WRAP)
        } else if (spec.source.startsWith("/")) {
            // CSS urls are relative to the stylesheet. Return a chapter-relative preview URL.
            "../".repeat(chapterPath.count { it == '/' }) + spec.source.drop(1)
        } else spec.source
        val alignment = if (spec.inline) ImageSpan.ALIGN_BASELINE else span.verticalAlignment
        setSpan(ImageSpan(span.drawable, source, alignment), start, end, flags)
        if ((span.drawable as? InlineFootnoteMarkerDrawable)?.isInlineFootnoteMarker == true) return@forEach
        setSpan(ReaderArt(spec), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // Html.fromHtml may close <a> before a block picture. Keep the link on that
        // occurrence without replacing rewritten footnotes or other existing actions.
        if (spec.href != null && getSpans(start, end, URLSpan::class.java).isEmpty()) {
            setSpan(URLSpan(spec.href), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        if (!spec.inline) {
            val blockAlign = if (spec.banner || spec.side != null) "center" else spec.alignment ?: "center"
            setSpan(AlignmentSpan.Standard(bookAlignment(blockAlign)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
