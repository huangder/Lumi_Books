package com.huangder.lumibooks.util.parser

import com.huangder.lumibooks.util.epub.EpubCssIndex
import com.huangder.lumibooks.util.epub.EpubPathResolver
import com.huangder.lumibooks.util.epub.WEREAD_FOOTNOTE_SELECTOR
import com.huangder.lumibooks.util.epub.WEREAD_FOOTNOTE_TEXT_ATTR
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * 发布方给的图片尺寸（`width="12%"`、`style="width:60px"`、CSS `width` 规则）。
 *
 * 阅读器排版以前一律把插图排成正文列宽，装饰小图（章节分隔符、注记图标）会被放大到整页宽。
 */
internal data class ReaderImageSizeHint(val width: String) {
    /**
     * 换算成排版目标宽度；`em` 依赖正文字号，没有传入字号时交给默认策略。
     */
    fun resolveWidthPx(contentWidth: Int, density: Float, em: Float? = null): Int? {
        val value = width.trim().lowercase()
        if (value.isEmpty()) return null
        val number = NUMBER_REGEX.find(value)?.value?.toFloatOrNull() ?: return null
        if (number <= 0f) return null
        return when {
            value.endsWith("%") -> (contentWidth * number / 100f).toInt()
            value.endsWith("px") -> (number * density).toInt()
            value.endsWith("em") -> em?.let { (it * number).toInt() }
            value.endsWith("vh") || value.endsWith("vw") -> null
            // 无单位（HTML width 属性）按 CSS px 处理。
            else -> (number * density).toInt()
        }?.takeIf { it > 0 }
    }

    companion object {
        private val NUMBER_REGEX = Regex("""[0-9]+(\.[0-9]+)?""")
    }
}

/** 预处理后的 HTML，以及渲染和注释气泡所需的查询表。 */
internal data class PreparedChapterHtml(
    val html: String,
    val sizeHints: Map<String, ReaderImageSizeHint>,
    val inlineSvgSources: Map<String, ByteArray>,
    val changed: Boolean,
    val inlineFootnotes: Map<String, String> = emptyMap(),
    val images: List<ReaderImageSpec> = emptyList(),
    val blocks: List<ReaderBlockStyle> = emptyList(),
    val background: String? = null
)

/**
 * 阅读器排版的章节预处理：还原出版社用 CSS 背景图做的装饰，并保留发布方的图片尺寸意图。
 *
 * 纯 JVM 实现（jsoup + 路径解析），方便单测覆盖；资源是否存在的判断交给调用方，
 * 避免把 ZipFile 耦合进来。
 */
internal object ReaderChapterPreparer {
    private const val INLINE_SVG_PREFIX = "lumi-inline-svg-"
    private const val DECORATION_ATTR = "data-lumi-decoration"
    private const val MAX_DECORATIONS_PER_CHAPTER = 40
    private val BLOCK_TAGS = setOf(
        "body", "div", "section", "article", "aside", "header", "footer", "figure",
        "figcaption", "p", "td", "th", "li", "blockquote", "dd", "dt",
        "h1", "h2", "h3", "h4", "h5", "h6"
    )
    private val RASTER_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "bmp")
    private val BACKGROUND_IMAGE_EXTENSIONS = RASTER_EXTENSIONS + setOf("svg")

    /**
     * @param resourceExists 判断解析出的 zip 路径是否真的是一个可显示的图片资源。
     */
    fun prepare(
        rawHtml: String,
        chapterPath: String,
        cssIndex: EpubCssIndex,
        includeBackgroundDecorations: Boolean,
        resourceExists: (String) -> Boolean
    ): PreparedChapterHtml {
        val bodyOnly = { BODY.find(rawHtml)?.groupValues?.get(1) ?: rawHtml }
        // Plain novels without any reflow information stay on the cheap HTML path.
        if (cssIndex.isEmpty && !RICH.containsMatchIn(rawHtml) && !rawHtml.contains(WEREAD_FOOTNOTE_TEXT_ATTR, true)) {
            return PreparedChapterHtml(bodyOnly(), emptyMap(), emptyMap(), false)
        }
        val document = runCatching { Jsoup.parse(rawHtml) }.getOrNull()
            ?: return PreparedChapterHtml(bodyOnly(), emptyMap(), emptyMap(), false)
        document.outputSettings().prettyPrint(false)
        val body = document.body()
        val embedded = document.select("style").map { chapterPath to it.data() }
        val styles = ReaderBookStyles(cssIndex.plus(EpubCssIndex.parse(embedded)), chapterPath)
        body.select("style, script, noscript, [hidden]").remove()
        val elements = body.allElements
        for (el in elements) {
            if (el === body) continue
            if (styles[el, "display"] == "none" || styles[el, "visibility"] == "hidden") {
                // A hidden heading often duplicates both the TOC label and visible volume title.
                if (el.id().isNotEmpty()) el.before(Element("a").attr("id", el.id()))
                el.remove()
            }
        }
        val inlineFootnotes = if (rawHtml.contains(WEREAD_FOOTNOTE_TEXT_ATTR, true)) linkWeReadFootnotes(body)
            else emptyMap()
        val vectors = mutableMapOf<String, ByteArray>()
        val sizeHints = mutableMapOf<String, ReaderImageSizeHint>()
        if (rawHtml.contains("<svg", true)) rewriteVectorMedia(body, vectors, sizeHints)
        // Some EPUBs use a non-breaking or zero-width space to keep an otherwise empty body alive.
        val contentOnly = body.selectFirst("img, video, canvas") == null &&
            (!body.hasText() || body.text().all { it.isWhitespace() || it == '\u200b' || it == '\ufeff' })
        var paper: String? = null
        if (includeBackgroundDecorations || contentOnly) {
            var injected = 0
            for (el in body.allElements) {
                if (injected >= MAX_DECORATIONS_PER_CHAPTER) break
                if (el.normalName() !in BLOCK_TAGS) continue
                val (base, reference) = styles.background(el) ?: continue
                val path = EpubPathResolver.resolve(base, reference) ?: continue
                if (path.substringAfterLast('.', "").lowercase() !in BACKGROUND_IMAGE_EXTENSIONS ||
                    !resourceExists(path)) continue
                // A real page background must not take up a page of its own before the text.
                if (!contentOnly && (el === body || el.hasText() && styles[el, "background-size"] == "cover")) {
                    if (paper == null) paper = path
                    continue
                }
                if (contentOnly && injected == 0) {
                    // Keep the artwork as content even when decorative backgrounds are disabled.
                    el.textNodes().forEach { it.remove() }
                }
                val image = el.prependElement("img").attr("src", "/$path").attr("alt", "")
                if (!contentOnly) image.attr(DECORATION_ATTR, "true")
                image.attr("width", backgroundWidthValue(styles[el, "background-size"].orEmpty()))
                injected++
            }
        }
        val images = mutableListOf<ReaderImageSpec>()
        val captions = mutableSetOf<Element>()
        val art = body.select("img")
        // A gallery can have hundreds of direct children. Do not scan the same
        // subtree for every occurrence when deciding if it is one captioned figure.
        val singleImage = mutableMapOf<Element, Boolean>()
        val first = body.children().firstOrNull { it.hasText() || it.normalName() == "img" ||
            it.selectFirst("img") != null }
        for (img in art) {
            val src = img.attr("src")
            if (src.isBlank()) continue
            val parent = img.parent() ?: continue
            val wrapper = if (parent.normalName() == "a") parent.parent() ?: parent else parent
            val ancestors = generateSequence(parent) { it.parent() }.takeWhile { it !== body }.take(6).toList()
            val floating = (listOf(img) + ancestors).firstNotNullOfOrNull { el ->
                styles[el, "float"]?.takeIf { it == "left" || it == "right" }
            }
            val containers = (ancestors.asReversed() + img).mapNotNull { el ->
                val width = (styles[el, "width"] ?: el.attr("width")).trim().takeIf(LENGTH_REGEX::matches)
                val maxWidth = styles[el, "max-width"]?.takeIf(LENGTH_REGEX::matches)
                if (width == null && maxWidth == null) null else ReaderImageWidth(width, maxWidth)
            }
            val width = containers.lastOrNull()?.width
            val height = styles[img, "height"] ?: img.attr("height")
            val alignment = (listOf(img) + ancestors).firstNotNullOfOrNull { el ->
                (styles[el, "text-align"] ?: el.attr("align")).takeIf { it in alignments }
            }
            val single = wrapper !== body && singleImage.getOrPut(wrapper) { wrapper.select("img").size == 1 }
            val caption = if (single) wrapper.children().firstOrNull { child ->
                child.normalName() == "figcaption" || child.normalName() == "p" && child.hasText() &&
                    child.selectFirst("img") == null &&
                    (child.className().contains("caption", true) || child.hasClass("duokan-image-maintitle") ||
                        styles[child, "text-align"] == "center" || wrapper.normalName() == "figure")
            } else null
            if (caption != null) captions.add(caption)
            val inline = floating == null && caption == null && parent !== body &&
                (parent.ownText().isNotBlank() || parent.normalName() in inlineTags ||
                    wrapper.normalName() == "p" && wrapper.hasText()) &&
                (styles[img, "display"] != "block") &&
                (listOfNotNull(width, height).any { SMALL.matches(it) } ||
                    img.hasClass("photo") || img.hasClass("avatar") || img.hasClass("formula") ||
                    img.hasClass("duokan-footnote") || styles[img, "display"] == "inline")
            val prefix = if (img === first) img else wrapper
            val banner = !inline && first === prefix && floating == null && caption == null &&
                prefix.nextElementSibling()?.normalName() in headingTags
            val spec = ReaderImageSpec(src, containers, height, floating,
                alignment, inline, banner, caption != null, img.hasAttr(DECORATION_ATTR),
                ancestors.firstOrNull { it.normalName() == "a" }?.attr("href")?.takeIf { it.isNotBlank() })
            img.attr(IMAGE_INDEX, images.size.toString())
            images += spec
            width?.let { sizeHints.putIfAbsent(src, ReaderImageSizeHint(it)) }
        }
        val blocks = styleBlocks(body, styles, captions)
        return PreparedChapterHtml(body.html(), sizeHints, vectors, true, inlineFootnotes, images, blocks, paper)
    }

    private val alignments = setOf("center", "left", "right", "start", "end")
    private val headingTags = setOf("h1", "h2", "h3", "h4", "h5", "h6")
    private val inlineTags = setOf("span", "sup", "sub", "em", "i", "b")
    private val RICH = Regex("""<(?:img|svg|style|figure|h[1-6]|hr|ol|ul|table|blockquote|center|font)\b|\s(?:align|style|hidden|data-wr-footnote)\b""", RegexOption.IGNORE_CASE)
    private val BODY = Regex("""(?is)<body\b[^>]*>(.*?)</body>""")
    private val SMALL = Regex("""(?i)(?:[0-3](?:\.\d+)?(?:em|rem)|[1-9]\d?(?:px)?|[1-9]%|1[0-9]%)""")
    internal const val IMAGE_INDEX = "data-lumi-image-index"

    /** No visible sentinel text: Html.TagHandler consumes these zero-length boundaries. */
    private fun styleBlocks(body: Element, css: ReaderBookStyles, captions: Set<Element>): List<ReaderBlockStyle> {
        val blocks = mutableListOf<ReaderBlockStyle>()
        val ordered = mutableMapOf<Element, Int>()
        for (el in body.allElements) {
            val tag = el.normalName()
            if (el === body || tag == "img" || tag == "br") continue
            val heading = tag in headingTags
            val caption = tag == "figcaption" || el in captions
            val hasRule = tag == "hr" || tag == "p" && el.childrenSize() == 0 && !el.hasText() &&
                (css[el, "border-top-style"] == "solid" || css[el, "border-top"] != null)
            val align = (css[el, "text-align"] ?: el.attr("align")).takeIf { it in alignments }
            val size = css[el, "font-size"]
            val relative = size?.removeSuffix("rem")?.removeSuffix("em")?.toFloatOrNull()
            val weight = css[el, "font-weight"]
            val bold = weight == "bold" || (weight?.toIntOrNull() ?: 0) >= 600
            val italic = css[el, "font-style"] == "italic"
            val underline = css[el, "text-decoration"]?.contains("underline") == true
            val role = when {
                hasRule -> ReaderBlockRole.DIVIDER
                caption -> ReaderBlockRole.CAPTION
                heading -> ReaderBlockRole.HEADING
                tag == "span" && el.parent()?.normalName() in headingTags &&
                    el.nextElementSibling()?.normalName() == "br" -> ReaderBlockRole.NUMBER
                (tag == "p" || tag == "div") && relative != null && relative > 1f && el.ownText().isNotBlank() ->
                    ReaderBlockRole.SUBHEADING
                tag == "div" && bold && el.ownText().isNotBlank() && el.children().any {
                    it.normalName() == "span" && (css[it, "font-size"]?.removeSuffix("em")?.toFloatOrNull() ?: 0f) > 1f
                } -> ReaderBlockRole.HEADING
                tag == "blockquote" -> ReaderBlockRole.QUOTE
                tag == "li" -> ReaderBlockRole.LIST
                tag == "center" || (align == "center" || align == "right" || align == "end") && tag in BLOCK_TAGS ->
                    ReaderBlockRole.ALIGNED
                else -> ReaderBlockRole.TEXT
            }
            if (tag == "tr" || tag == "td" || tag == "th" || tag == "figcaption" || tag == "center" ||
                tag == "figure" || tag == "li" || hasRule) el.tagName("div")
            if (tag == "li") {
                val list = el.parent()
                val marker = if (list?.normalName() == "ol") {
                    val n = el.attr("value").toIntOrNull() ?: ordered[list] ?: list.attr("start").toIntOrNull() ?: 1
                    ordered[list] = n + 1
                    "$n. "
                } else "• "
                el.prependText(marker)
            }
            if (hasRule) el.text("───")
            // Prevent hard-coded inline foreground/background colours on a different reader theme.
            if (el.hasAttr("style")) el.removeAttr("style")
            if (tag == "font") el.removeAttr("color")
            if (role == ReaderBlockRole.TEXT && !bold && !italic && !underline &&
                (tag != "span" || relative == null || relative == 1f)) continue
            if (el.childrenSize() == 0 && !el.hasText()) continue
            val style = ReaderBlockStyle(role, if (tag == "center" || hasRule || caption) "center" else align,
                bold, italic, underline, if (tag == "span") relative else null)
            val index = blocks.size
            blocks += style
            el.prependElement("lumis$index")
            el.appendElement("lumie$index")
        }
        return blocks
    }

    private fun linkWeReadFootnotes(body: Element): Map<String, String> = buildMap {
        body.select(WEREAD_FOOTNOTE_SELECTOR).forEach { marker ->
            val text = marker.attr(WEREAD_FOOTNOTE_TEXT_ATTR).trim()
            if (text.isEmpty() || marker.closest("a[href]") != null) return@forEach
            val href = "#lumi-weread-footnote-${size + 1}"
            put(href, text)
            marker.tagName("a").attr("href", href).attr("epub:type", "noteref")
                .removeAttr(WEREAD_FOOTNOTE_TEXT_ATTR)
            if (marker.wholeText().isBlank() && marker.childrenSize() == 0) marker.text("注")
        }
    }

    /**
     * `background-size` 只取宽度维度：阅读器排版里装饰图没有绝对定位容器，
     * 高度交给图片比例，避免把装饰压扁。
     */
    private fun backgroundWidthValue(size: String): String {
        val first = size.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        return when {
            first.equals("cover", ignoreCase = true) ||
                first.equals("contain", ignoreCase = true) ||
                first.equals("auto", ignoreCase = true) ||
                first.isEmpty() -> "100%"
            first.startsWith("calc", ignoreCase = true) -> "100%"
            else -> first
        }
    }

    /** 把内联 `<svg>` 换成图片：含位图 href 的直接用原图，纯矢量转成待光栅化的虚拟资源。 */
    private fun rewriteVectorMedia(
        body: Element,
        inlineSvgs: MutableMap<String, ByteArray>,
        sizeHints: MutableMap<String, ReaderImageSizeHint>
    ) {
        val vectors = body.select("svg").filter { svg ->
            svg.parents().none { parent -> parent.tagName().equals("svg", ignoreCase = true) }
        }
        vectors.forEach { svg ->
            val reference = svg.selectFirst("image")?.let { image ->
                listOf("xlink:href", "href").firstNotNullOfOrNull { attribute ->
                    image.attr(attribute).takeIf(String::isNotBlank)
                }
            }
            val rasterReference = reference
                ?.substringBefore('#')
                ?.takeIf { it.substringAfterLast('.', "").lowercase() in RASTER_EXTENSIONS }
            val key = rasterReference ?: (INLINE_SVG_PREFIX + inlineSvgs.size).also { name ->
                inlineSvgs[name] = svg.outerHtml().toByteArray(Charsets.UTF_8)
                declaredWidth(svg)?.let { sizeHints[name] = ReaderImageSizeHint(it) }
            }
            val replacement = svg.ownerDocument()!!.createElement("img")
            for (attr in listOf("width", "height", "id", "class", "style")) {
                if (svg.hasAttr(attr)) replacement.attr(attr, svg.attr(attr))
            }
            replacement.attr("src", key).attr("alt", "")
            svg.replaceWith(replacement)
        }
    }

    private fun declaredWidth(element: Element): String? =
        listOfNotNull(
            element.attr("width").takeIf(String::isNotBlank),
            elementInlineWidth(element)
        ).firstOrNull { value -> LENGTH_REGEX.containsMatchIn(value) }

    private fun elementInlineWidth(element: Element): String? =
        element.attr("style")
            .split(';')
            .firstOrNull { it.substringBefore(':').trim().equals("width", ignoreCase = true) }
            ?.substringAfter(':', "")
            ?.takeIf(String::isNotBlank)

    private val LENGTH_REGEX = Regex("""[0-9]+(\.[0-9]+)?\s*(%|px|em|rem|vw|vh)?""", RegexOption.IGNORE_CASE)
}
