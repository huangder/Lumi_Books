package com.huangder.lumibooks.util.epub

import com.huangder.lumibooks.util.MIN_READER_LETTER_SPACING_EM
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.DataNode
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import org.jsoup.select.NodeFilter
import java.io.ByteArrayInputStream

internal const val WEREAD_FOOTNOTE_TEXT_ATTR = "data-wr-footernote"
internal const val WEREAD_FOOTNOTE_SELECTOR = "span.reader_footer_note[$WEREAD_FOOTNOTE_TEXT_ATTR]"

object EpubDocumentTransformer {
    fun transform(
        resource: EpubResource,
        layout: EpubRenditionLayout,
        isCoverCandidate: Boolean = false
    ): ByteArray = transform(resource, layout, isCoverCandidate, EpubCssIndex.EMPTY)

    /** 与上同，但带上书籍样式表规则（原排版用来识别发布方声明的铺满宽图片）。 */
    internal fun transform(
        resource: EpubResource,
        layout: EpubRenditionLayout,
        isCoverCandidate: Boolean,
        cssIndex: EpubCssIndex,
        duokanPage: EpubDuokanPage? = null
    ): ByteArray {
        val document = parseAndSanitize(resource)
        return transform(document, layout, isCoverCandidate, cssIndex, duokanPage)
    }

    /**
     * 将已解析（并 sanitize 过）的文档包装成阅读器文档：
     * 注入 viewport、分页 CSS 与 LumiReader 脚本。
     * MOBI 等非 EPUB 来源复用同一包装，保证分页/定位/高亮脚本行为一致。
     */
    fun transform(
        document: Document,
        layout: EpubRenditionLayout,
        isCoverCandidate: Boolean = false
    ): ByteArray = transform(document, layout, isCoverCandidate, EpubCssIndex.EMPTY)

    internal fun transform(
        document: Document,
        layout: EpubRenditionLayout,
        isCoverCandidate: Boolean,
        cssIndex: EpubCssIndex,
        duokanPage: EpubDuokanPage? = null
    ): ByteArray {
        val head = document.head().takeIf { it.tagName().isNotBlank() }
            ?: document.prependElement("head")
        if (head.selectFirst("meta[name=viewport]") == null) {
            head.prependElement("meta")
                .attr("name", "viewport")
                .attr("content", "width=device-width, initial-scale=1, maximum-scale=5")
        }
        // 同 script：样式中的 '>'（如后代选择器）若被转义成 &gt;，HTML 解析模式下
        // 不会反转义，部分规则会失效，因此也用 DataNode 注入。
        head.appendElement("style").attr("id", "lumi-reader-style")
            .appendChild(DataNode("/*<![CDATA[*/\n$READER_CSS\n/*]]>*/"))
        head.appendElement("style").attr("id", "lumi-floated-media-style")
            .appendChild(DataNode(FLOATED_MEDIA_CSS))
        document.body().attr("data-lumi-layout", layout.name.lowercase())
        duokanPage?.let { document.body().attr("data-lumi-duokan-page", it.property) }
        if (layout == EpubRenditionLayout.REFLOWABLE && duokanPage?.usesFullWindow == true) {
            document.body().attr("data-lumi-full-window", "true")
        }
        // 整页只有图片的页面（封面、卷首图、插图页、固定版式的整页图）在阅读器里应当满屏，
        // 不该被页边距缩进去一圈。reflowable 沿用封面样式，固定版式只打标记、不动设计盒。
        markMediaOnlyPage(
            document,
            allowCoverStyling = layout == EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = isCoverCandidate
        )
        val effectiveCssIndex = cssIndex.plus(documentCssIndex(document))
        document.body().select("a[href] img").forEach { image ->
            if (EpubFootnoteImagePolicy.isPublisherIllustration(image, effectiveCssIndex)) {
                image.attr("data-lumi-footnote-illustration", "true")
                image.closest("a")?.attr("data-lumi-footnote-illustration-ref", "true")
            }
        }
        markInlineMedia(document, layout, effectiveCssIndex)
        markReflowableMediaWrappers(document, layout, effectiveCssIndex)
        markFullBleedMedia(document, layout, effectiveCssIndex)
        // XHTML 由 XML 解析器读取，裸 '<' 和 '&' 会使整个章节解析失败。
        // 同时用 JS 注释包住 CDATA 标记，让 text/html 中的脚本也能直接执行。
        document.body().appendElement("script").attr("id", "lumi-reader-script")
            .appendChild(DataNode("//<![CDATA[\n$READER_SCRIPT\n//]]>"))
        return document.outerHtml().toByteArray(Charsets.UTF_8)
    }

    /**
     * 标记「整页只有图片」的页面。
     *
     * 以前只认第 1 个 spine（封面），卷首图、插图页、固定版式整页图都被页边距缩了一圈。
     * 现在任何章节只要正文里没有可见文字、且只有一张媒体，就按整页图处理：
     * reflowable 额外套用封面样式（满屏 contain），固定版式只用 [MEDIA_ONLY_ATTR] 让脚本
     * 忽略页边距，避免破坏出版方的设计盒。
     */
    private fun markMediaOnlyPage(
        document: Document,
        allowCoverStyling: Boolean,
        isCoverCandidate: Boolean
    ) {
        val body = document.body()
        if (!isMediaOnlyDocument(document)) return
        val media = topLevelMedia(body)

        body.attr(MEDIA_ONLY_ATTR, "true")
        if (!allowCoverStyling) return
        body.attr("data-lumi-cover", "true")
        // 整页图共用封面分页样式，但只有书籍首个封面候选页在滚动时居中占屏。
        if (isCoverCandidate) body.attr("data-lumi-cover-candidate", "true")
        val coverMedia = media.single().attr("data-lumi-cover-media", "true")
        var ancestor = coverMedia.parent()
        while (ancestor != null && ancestor !== body) {
            ancestor.attr("data-lumi-cover-container", "true")
            ancestor = ancestor.parent()
        }
    }

    /** Uses the same structural rule as [markMediaOnlyPage] without transforming the document. */
    internal fun isMediaOnlyPage(resource: EpubResource): Boolean =
        isMediaOnlyDocument(parseAndSanitize(resource))

    private fun isMediaOnlyDocument(document: Document): Boolean {
        val body = document.body()
        if (hasVisibleFlowText(body)) return false

        // SVG lettering alone is still a single cover illustration. An SVG that
        // overlays its image with independent text is a designed page.
        if (body.select("svg image").isNotEmpty() &&
            body.select("svg text, svg foreignObject").any { it.text().isNotBlank() }) return false

        return topLevelMedia(body).size == 1
    }

    private fun hasVisibleFlowText(container: org.jsoup.nodes.Element): Boolean {
        var hasText = false
        NodeTraversor.filter(object : NodeFilter {
            override fun head(node: org.jsoup.nodes.Node, depth: Int): NodeFilter.FilterResult {
                // Artwork and hidden script/style contents are not flowing chapter text.
                if (node.nodeName().lowercase() in setOf("script", "style", "noscript", "svg")) {
                    return NodeFilter.FilterResult.SKIP_CHILDREN
                }
                if (node is org.jsoup.nodes.Element && isExplicitlyHidden(node)) {
                    return NodeFilter.FilterResult.SKIP_CHILDREN
                }
                if (node is TextNode && node.wholeText.any(::isVisibleFlowCharacter)) {
                    hasText = true
                    return NodeFilter.FilterResult.STOP
                }
                return NodeFilter.FilterResult.CONTINUE
            }
            override fun tail(node: org.jsoup.nodes.Node, depth: Int) = NodeFilter.FilterResult.CONTINUE
        }, container)
        return hasText
    }

    private fun isExplicitlyHidden(element: org.jsoup.nodes.Element): Boolean {
        if (element.hasAttr("hidden") || element.attr("aria-hidden").equals("true", ignoreCase = true)) {
            return true
        }
        val compactStyle = element.attr("style").lowercase().replace(Regex("\\s+"), "")
        return compactStyle.contains("display:none") || compactStyle.contains("visibility:hidden")
    }

    private fun isVisibleFlowCharacter(character: Char): Boolean {
        if (character.isWhitespace() || character.isISOControl()) return false
        return when (Character.getType(character)) {
            Character.FORMAT.toInt(),
            Character.SPACE_SEPARATOR.toInt(),
            Character.LINE_SEPARATOR.toInt(),
            Character.PARAGRAPH_SEPARATOR.toInt() -> false
            else -> true
        }
    }

    private fun topLevelMedia(body: org.jsoup.nodes.Element) =
        body.select("img, svg, video, canvas").filter { element ->
            element.parents().none { parent ->
                parent.tagName().equals("svg", ignoreCase = true) ||
                    parent.tagName().equals("video", ignoreCase = true)
            }
        }

    /** Keep avatars/formulas inside their text line, including publisher stylesheet sizing. */
    private fun markInlineMedia(document: Document, layout: EpubRenditionLayout, cssIndex: EpubCssIndex) {
        if (layout != EpubRenditionLayout.REFLOWABLE) return
        document.body().select("img").forEach { media ->
            if (isFootnoteMedia(media) || media.hasAttr("data-lumi-footnote-illustration")) return@forEach
            val display = Regex("""(?:^|;)\s*display\s*:\s*([\w-]+)""", RegexOption.IGNORE_CASE)
                .find(media.attr("style"))?.groupValues?.get(1)?.lowercase()
                ?: cssIndex.declaration(media, "display")?.trim()?.lowercase()
            val parent = media.parent()
            val inText = parent != null && parent.tagName().lowercase() in
                setOf("p", "span", "a", "em", "strong", "b", "i", "h1", "h2", "h3", "h4", "h5", "h6", "td") &&
                hasVisibleFlowText(parent)
            if (display in setOf("inline", "inline-block") || (display == null && inText)) {
                media.attr("data-lumi-inline-media", "true")
            }
        }
    }

    /** Prevent a publisher's image-only wrapper from being fragmented between CSS columns. */
    private fun markReflowableMediaWrappers(
        document: Document,
        layout: EpubRenditionLayout,
        cssIndex: EpubCssIndex
    ) {
        if (layout != EpubRenditionLayout.REFLOWABLE) return
        val body = document.body()
        topLevelMedia(body).forEach { media ->
            if (isFootnoteMedia(media) || media.hasAttr("data-lumi-inline-media")) return@forEach

            var wrapper = media.parent()
            while (wrapper != null && wrapper !== body) {
                val wrappedMedia = topLevelMedia(wrapper)
                if (wrappedMedia.size != 1 || wrappedMedia.single() !== media || hasVisibleFlowText(wrapper)) {
                    break
                }
                wrapper.attr(MEDIA_WRAPPER_ATTR, "true")
                if (isHorizontallyFloated(wrapper, cssIndex)) {
                    wrapper.attr(FLOATED_MEDIA_ATTR, "true")
                }
                wrapper = wrapper.parent()
            }
        }
    }

    private fun isHorizontallyFloated(element: org.jsoup.nodes.Element, cssIndex: EpubCssIndex): Boolean {
        val inlineFloat = Regex("(?:^|;)\\s*float\\s*:\\s*(left|right)\\b", RegexOption.IGNORE_CASE)
            .find(element.attr("style"))?.groupValues?.get(1)
        val declaredFloat = cssIndex.declaration(element, "float")
        return (inlineFloat ?: declaredFloat)?.trim()?.lowercase() in setOf("left", "right")
    }

    private fun isFootnoteMedia(media: org.jsoup.nodes.Element): Boolean {
        if (media.attr("data-lumi-footnote-illustration") == "true") return false
        if (media.classNames().any { it.contains("footnote", ignoreCase = true) }) return true
        return media.parents().any { parent ->
            if (parent.tagName().equals("sup", ignoreCase = true)) return@any true
            if (!parent.tagName().equals("a", ignoreCase = true)) return@any false
            parent.attr("href").contains("footnote", ignoreCase = true) ||
                parent.id().contains("footnote", ignoreCase = true)
        }
    }

    /**
     * 标记出版社显式声明铺满宽度的块级图片。
     *
     * 判定口径：匹配图片自身，或只包裹该图片的父容器上的 `width: 100%/100vw`。
     * 命中后由阅读器样式取消左右页边距，章首第一张这样的图连顶部页边距一起取消。
     * 固定版式不做此标记（设计盒优先）。
     */
    private fun markFullBleedMedia(
        document: Document,
        layout: EpubRenditionLayout,
        cssIndex: EpubCssIndex
    ) {
        if (layout != EpubRenditionLayout.REFLOWABLE) return
        val body = document.body()
        // 整页图页的页边距已经归零，再叠一层贴边规则只会和封面的绝对定位规则打架。
        if (body.hasAttr(MEDIA_ONLY_ATTR)) return
        val media = body.select("img, svg, video, canvas").filter { element ->
            element.parents().none { parent ->
                parent.tagName().equals("svg", ignoreCase = true) ||
                    parent.tagName().equals("video", ignoreCase = true)
            }
        }
        val firstBlock = firstVisualContent(body)
        media.forEach { element ->
            if (element.hasAttr("data-lumi-inline-media") || isFootnoteMedia(element)) return@forEach
            // width:100% on an illustration means its float's width, not the page width.
            if (element.parents().any { it.hasAttr(FLOATED_MEDIA_ATTR) }) return@forEach
            val hasFullWidthDeclaration = cssIndex.declaresFullWidth(element) ||
                element.parents().asSequence()
                    .takeWhile { it !== body }
                    .filter { it.hasAttr(MEDIA_WRAPPER_ATTR) }
                    .any(cssIndex::declaresFullWidth)
            if (!hasFullWidthDeclaration) return@forEach
            val bleedsTop = firstBlock != null &&
                (firstBlock === element || element.parents().contains(firstBlock))
            element.attr(
                BLEED_ATTR,
                if (bleedsTop) BLEED_HORIZONTAL_TOP else BLEED_HORIZONTAL
            )
        }
    }

    private fun documentCssIndex(document: Document): EpubCssIndex {
        val styles = document.select("style:not(#lumi-reader-style)").mapNotNull { style ->
            val css = style.data().trim().ifEmpty { style.wholeText().trim() }
            css.takeIf { it.isNotEmpty() }?.let { "chapter-inline.css" to it }
        }
        return EpubCssIndex.parse(styles)
    }

    /** 正文里第一个真正有内容（含图片）的元素。 */
    private fun firstVisualContent(body: org.jsoup.nodes.Element): org.jsoup.nodes.Element? {
        for (child in body.children()) {
            if (child.tagName().equals("script", ignoreCase = true) ||
                child.tagName().equals("style", ignoreCase = true)
            ) {
                continue
            }
            if (hasVisibleFlowText(child) || child.selectFirst("img, svg, video, canvas") != null) {
                return child
            }
        }
        return null
    }

    internal fun extractSearchText(resource: EpubResource): String {
        return extractSearchText(parseAndSanitize(resource))
    }

    internal fun imageTextOffsets(resource: EpubResource): List<Int> =
        imageTextOffsets(parseAndSanitize(resource))

    internal fun imageTextOffsets(document: Document): List<Int> {
        // Match extractSearchText's UTF-16 offsets, including source whitespace.
        val body = document.body().clone()
        body.select("style, noscript, script").remove()
        var offset = 0
        return buildList {
            NodeTraversor.traverse(object : NodeVisitor {
                override fun head(node: org.jsoup.nodes.Node, depth: Int) {
                    if (node is TextNode) offset += node.wholeText.length
                    else if (node.nodeName().equals("img", true) || node.nodeName().equals("svg", true)) add(offset)
                }
                override fun tail(node: org.jsoup.nodes.Node, depth: Int) = Unit
            }, body)
        }
    }

    /** Child indices start at documentElement. Do not normalize source whitespace or UTF-16. */
    internal fun domTextPosition(resource: EpubResource, path: List<Int>, offset: Int): Int? {
        val document = parseAndSanitize(resource)
        var node: org.jsoup.nodes.Node = document.selectFirst("html") ?: return null
        for (index in path) {
            if (index !in 0 until node.childNodeSize()) return null
            node = node.childNode(index)
        }
        val target = node as? TextNode ?: return null
        var result: Int? = null
        var before = 0
        visitSearchText(document) { text ->
            if (text === target) result = before + offset.coerceIn(0, text.wholeText.length)
            before += text.wholeText.length
        }
        return result
    }

    internal fun extractSearchText(document: Document): String = buildString {
        visitSearchText(document) { append(it.wholeText) }
    }

    private fun visitSearchText(document: Document, visit: (TextNode) -> Unit) {
        val body = document.body()
        NodeTraversor.traverse(
            object : NodeVisitor {
                override fun head(node: org.jsoup.nodes.Node, depth: Int) {
                    if (node !is TextNode) return
                    var ancestor = node.parent()
                    while (ancestor != null && ancestor !== body) {
                        if (ancestor.nodeName().equals("style", true) ||
                            ancestor.nodeName().equals("noscript", true) ||
                            ancestor.nodeName().equals("script", true)
                        ) return
                        ancestor = ancestor.parent()
                    }
                    visit(node)
                }

                override fun tail(node: org.jsoup.nodes.Node, depth: Int) = Unit
            },
            body
        )
    }

    internal fun parseAndSanitize(bytes: ByteArray, path: String, useXmlParser: Boolean = true): Document {
        val parser = if (useXmlParser) Parser.xmlParser() else Parser.htmlParser()
        val document = Jsoup.parse(ByteArrayInputStream(bytes), null, path, parser)
        document.outputSettings().syntax(Document.OutputSettings.Syntax.xml).charset(Charsets.UTF_8)
        if (document.selectFirst("body[data-lumi-markdown], body[data-lumi-replacement]") != null) {
            document.outputSettings().prettyPrint(false)
        }
        sanitize(document)
        return document
    }

    private fun parseAndSanitize(resource: EpubResource): Document {
        return parseAndSanitize(resource.bytes, resource.path, useXmlParser = true)
    }

    private fun sanitize(document: Document) {
        document.select("script, iframe, frame, frameset, object, embed, applet, base").remove()
        document.select("meta[http-equiv]").filter { element ->
            element.attr("http-equiv").equals("refresh", ignoreCase = true) ||
                element.attr("http-equiv").equals("content-security-policy", ignoreCase = true)
        }.forEach { it.remove() }
        document.allElements.forEach { element ->
            element.attributes().asList()
                .filter { attribute ->
                    attribute.key.startsWith("on", ignoreCase = true) ||
                        attribute.key.equals("srcdoc", ignoreCase = true) ||
                        attribute.key.equals("formaction", ignoreCase = true)
                }
                .forEach { element.removeAttr(it.key) }
            if (element.tagName().equals("form", true)) {
                element.removeAttr("action")
                element.removeAttr("method")
            }
        }
    }

    private const val READER_CSS = """
html {
  width: 100% !important;
  height: 100% !important;
  overflow: hidden !important;
  overscroll-behavior: none !important;
}
/* 中文标点挤压：全角标点改用字体的半角字形，不再占满一个汉字宽度。
   字体缺少 halt 特性时浏览器保持原样，不会破坏排版。 */
body,
body * {
  font-feature-settings: "halt" 1 !important;
}
html.lumi-paginated {
  touch-action: none;
}
html.lumi-fixed-layout {
  width: 100% !important;
  height: 100% !important;
  overflow: hidden !important;
  overscroll-behavior: none !important;
  touch-action: none;
}
html.lumi-fixed-layout body[data-lumi-layout="pre_paginated"] {
  overflow: hidden !important;
  overscroll-behavior: none !important;
}
html.lumi-scrolled {
  height: auto !important;
  min-height: 0 !important;
  overflow-x: hidden !important;
  overflow-y: auto !important;
  overscroll-behavior-x: none !important;
  overscroll-behavior-y: contain !important;
  touch-action: pan-y pinch-zoom;
  -webkit-overflow-scrolling: touch;
}
body[data-lumi-layout="reflowable"] {
  overflow: visible !important;
  column-fill: auto !important;
  column-gap: var(--lumi-column-gap, 0px) !important;
  transform-origin: top left;
  backface-visibility: hidden;
  visibility: hidden;
}
/* Allow a single line across a column break. Explicit publisher rules still win. */
:where(html.lumi-paginated.lumi-horizontal) {
  widows: 1;
  orphans: 1;
}
html.lumi-paginated body[data-lumi-layout="reflowable"] {
  height: var(--lumi-page-height, 100vh) !important;
  max-height: var(--lumi-page-height, 100vh) !important;
}
body[data-lumi-layout="pre_paginated"] {
  /* 固定版式的设计盒（脚本按出版方 viewport 设置 width/height）不能被这里覆盖：
     否则整页会按"视口大小"再乘一次缩放，图片被裁、页面偏移。 */
  max-width: none !important;
  max-height: none !important;
  overflow: hidden !important;
  visibility: hidden;
  transform-origin: top left;
}
body[data-lumi-layout="reflowable"] img:not([data-lumi-inline-media="true"]),
body[data-lumi-layout="reflowable"] svg,
body[data-lumi-layout="reflowable"] video,
body[data-lumi-layout="reflowable"] canvas {
  /* 原书常见 p+p { text-indent } 会把整行图片向右推，造成插图偏右；
     块级化并水平居中，让插图按内容列居中显示。 */
  display: block;
  margin-left: auto;
  margin-right: auto;
  max-width: 100%;
  object-fit: contain;
}
body[data-lumi-layout="reflowable"] img[data-lumi-inline-media="true"] {
  max-width: 100%;
  object-fit: contain;
  vertical-align: middle;
}
/* 分页中的图片必须作为一个整体进入某一栏。出版社常在纯图片容器上写固定高度或
   overflow:hidden；横屏后这会把图片留在半页位置并裁掉下半截。 */
html.lumi-paginated body[data-lumi-layout="reflowable"]:not([data-lumi-media-only="true"])
  [data-lumi-media-wrapper="true"] {
  height: auto !important;
  min-height: 0 !important;
  max-height: var(--lumi-content-height, 100vh) !important;
  overflow: visible !important;
  break-inside: avoid-column !important;
  -webkit-column-break-inside: avoid !important;
}
html.lumi-paginated body[data-lumi-layout="reflowable"]:not([data-lumi-media-only="true"]) img:not([data-lumi-footnote-marker="true"]):not([data-lumi-inline-media="true"]),
html.lumi-paginated body[data-lumi-layout="reflowable"]:not([data-lumi-media-only="true"]) svg,
html.lumi-paginated body[data-lumi-layout="reflowable"]:not([data-lumi-media-only="true"]) video,
html.lumi-paginated body[data-lumi-layout="reflowable"]:not([data-lumi-media-only="true"]) canvas {
  max-height: var(--lumi-content-height, 100vh) !important;
  object-fit: contain !important;
  vertical-align: top !important;
  break-inside: avoid-column !important;
  -webkit-column-break-inside: avoid !important;
}
html.lumi-paginated body[data-lumi-layout="reflowable"]:not([data-lumi-media-only="true"]) img:not([data-lumi-footnote-marker="true"]):not([data-lumi-inline-media="true"]) {
  height: auto !important;
}
/* 注释引用图标（脚注标记）是行内小图：上面的块级/居中处理会把它们推到单独一行、并放大到
   整页宽度，表现为"注释图标位置不对"。这里还原成行内、按字号缩放。
   `data-lumi-footnote-marker` 由脚本按注释引用启发式标注。 */
body[data-lumi-layout] img[data-lumi-footnote-marker="true"],
body[data-lumi-layout] sup img:not([data-lumi-footnote-illustration="true"]),
body[data-lumi-layout] img[class*="footnote" i]:not([data-lumi-footnote-illustration="true"]),
body[data-lumi-layout] a[href*="footnote" i] img:not([data-lumi-footnote-illustration="true"]),
body[data-lumi-layout] a[id*="footnote" i] img:not([data-lumi-footnote-illustration="true"]) {
  display: inline-block !important;
  margin: 0 0.08em !important;
  /* 不覆盖出版社给的 width/height：有的书把标记宽度写成 11px，保持原样；
     没写尺寸的按 1.2em 封顶，避免 72px 原图把整行撑大。 */
  max-width: 1.2em !important;
  max-height: 1.2em !important;
  vertical-align: -0.14em !important;
  object-fit: contain !important;
}
/* 注释引用标记不画下划线：出版社在 <a> 与图标之间留的空白也会被下划线照出来，
   表现为紧贴"注"字图标左侧的一小段横线。 */
body[data-lumi-layout] a[data-lumi-footnote-ref="true"] {
  text-decoration: none !important;
}
/* WebView's default pressed-link overlay can cover an entire illustrated note. */
body[data-lumi-layout] [data-lumi-footnote-ref="true"],
body[data-lumi-layout] [data-lumi-footnote-ref="true"] *,
body[data-lumi-layout] img[data-lumi-footnote-marker="true"] {
  -webkit-tap-highlight-color: transparent !important;
}
body[data-lumi-layout] span.reader_footer_note[data-lumi-footnote-ref="true"] {
  cursor: pointer;
}
body[data-lumi-layout] span.reader_footer_note[data-lumi-footnote-ref="true"]::after {
  content: none !important;
}
/* A full illustration can open a note too (e.g. a Duokan puzzle/answer page).
   Keep the authored artwork size and column protection, independently of its link. */
body[data-lumi-layout="reflowable"] a[data-lumi-footnote-illustration-ref="true"] {
  display: block;
  text-indent: 0;
  break-inside: avoid-column !important;
  -webkit-column-break-inside: avoid !important;
}
/* 同文档注释正文改由气泡呈现，正文流里不再重复出现（阅读器排版引擎同样如此）。
   标记由脚本 resolveFootnoteBodies() 按注释引用启发式添加；气泡克隆内容时会去掉该属性。 */
[data-lumi-footnote-body="true"] {
  display: none !important;
}
body[data-lumi-layout="reflowable"][data-lumi-cover="true"] {
  position: relative !important;
  width: 100% !important;
  min-width: 100% !important;
  height: var(--lumi-page-height, 100vh) !important;
  min-height: var(--lumi-page-height, 100vh) !important;
  margin: 0 !important;
  padding: 0 !important;
}
body[data-lumi-cover="true"] [data-lumi-cover-container="true"] {
  position: static !important;
  width: 100% !important;
  height: 100% !important;
  margin: 0 !important;
  padding: 0 !important;
  border: 0 !important;
  transform: none !important;
}
body[data-lumi-cover="true"] [data-lumi-cover-media="true"] {
  position: absolute !important;
  inset: 0 !important;
  display: block !important;
  width: 100% !important;
  height: 100% !important;
  max-width: none !important;
  max-height: none !important;
  margin: 0 !important;
  padding: 0 !important;
  border: 0 !important;
  transform: none !important;
  object-fit: contain !important;
  object-position: center center !important;
}
body[data-lumi-layout="reflowable"] table,
body[data-lumi-layout="reflowable"] pre {
  max-width: 100%;
  overflow-x: auto;
}
/* 固定版式书不给图片留兜底时，出版方写成 width/height:100% 的图会被非等比拉伸；
   只兜底 object-fit，不动 width/height，保住出版方的设计盒。 */
body[data-lumi-layout="pre_paginated"] img,
body[data-lumi-layout="pre_paginated"] svg,
body[data-lumi-layout="pre_paginated"] video,
body[data-lumi-layout="pre_paginated"] canvas {
  object-fit: contain;
}
/* 出版社显式声明铺满宽度的块级图片：取消左右页边距，贴到屏幕边缘。
   章首第一张这样的图连顶部页边距一起取消，和原书「顶部贴边」的观感一致。 */
body[data-lumi-layout="reflowable"] [data-lumi-bleed] {
  max-width: none !important;
  width: calc(100% + var(--lumi-inset-left, 0px) + var(--lumi-inset-right, 0px)) !important;
  margin-left: calc(-1 * var(--lumi-inset-left, 0px)) !important;
  margin-right: calc(-1 * var(--lumi-inset-right, 0px)) !important;
}
body[data-lumi-layout="reflowable"] [data-lumi-bleed="horizontal-top"] {
  margin-top: calc(-1 * var(--lumi-inset-top, 0px)) !important;
}
/* 整页图页不参与页边距排版：reflowable 由封面规则把 margin/padding 清零，
   固定版式保留出版方的设计盒（JS 只把缩放基准换成完整视口）。 */
/* 连续滚动下整页图页按满宽 + 自然高度，不能沿用分页的整屏高度，
   否则一张插图会占满一屏，滚动阅读时中间出现大片空白。 */
html.lumi-scrolled body[data-lumi-media-only="true"] {
  height: auto !important;
  min-height: 0 !important;
  max-height: none !important;
}
html.lumi-scrolled body[data-lumi-media-only="true"] [data-lumi-cover-container="true"] {
  height: auto !important;
  min-height: 0 !important;
  max-height: none !important;
}
/* Only the book's cover candidate stays centered and fills at least one screen.
   Interior image pages share cover styling for pagination, not this scroll spacing. */
html.lumi-scrolled body[data-lumi-media-only="true"][data-lumi-cover-candidate="true"] {
  display: flex !important;
  flex-direction: column !important;
  justify-content: center !important;
  height: auto !important;
  min-height: var(--lumi-page-height, 100vh) !important;
  max-height: none !important;
}
html.lumi-scrolled body[data-lumi-media-only="true"][data-lumi-cover-candidate="true"] [data-lumi-cover-container="true"] {
  display: flex !important;
  align-items: center !important;
  justify-content: center !important;
  height: auto !important;
  min-height: var(--lumi-page-height, 100vh) !important;
}
html.lumi-scrolled body[data-lumi-media-only="true"] [data-lumi-cover-media="true"] {
  position: static !important;
  width: 100% !important;
  height: auto !important;
  max-height: none !important;
  object-fit: contain !important;
}
/* 「整页图裁切填满」开启时整页图按屏幕比例裁切铺满，不再等比留白。 */
html.lumi-paginated.lumi-crop-page-image body[data-lumi-media-only="true"] [data-lumi-cover-media="true"] {
  object-fit: cover !important;
}
html.lumi-scrolled.lumi-crop-page-image body[data-lumi-media-only="true"] [data-lumi-cover-media="true"] {
  object-fit: contain !important;
}
html.lumi-ignore-publisher-background:not(.lumi-night):not(.lumi-sepia):not(.lumi-green):not(.lumi-sepia-dark):not(.lumi-green-dark) {
  background-color: transparent !important;
  background-image: none !important;
}
html.lumi-ignore-publisher-background body {
  background-color: transparent !important;
  background-image: none !important;
}
html.lumi-night { background: #111 !important; }
html.lumi-night body { color: #e8e8ea !important; }
html.lumi-sepia { background: #f5e6d3 !important; }
html.lumi-sepia body { color: #3e2723 !important; }
html.lumi-green { background: #e8f5e9 !important; }
html.lumi-green body { color: #1b5e20 !important; }
html.lumi-sepia-dark { background: #2b2118 !important; }
html.lumi-sepia-dark body { color: #e8d5bc !important; }
html.lumi-green-dark { background: #142a1a !important; }
html.lumi-green-dark body { color: #c8e6c9 !important; }
::selection { background: rgba(255, 193, 7, 0.42); }
/* Duokan exports use a tiny 48x48 image as the only visible footnote marker.
   Keep the publisher layout but give the marker a practical visual and touch size. */
a[id*="footnotebookmark_start_"],
a[href*="#ref_footnotebookmark_end_"],
a[href*="#ref-footnotebookmark-end-"] {
  display: inline-flex !important;
  align-items: center;
  justify-content: center;
  min-width: 28px;
  min-height: 28px;
  padding: 4px;
  margin: -4px;
  box-sizing: content-box;
  vertical-align: middle;
  touch-action: manipulation;
}
a[id*="footnotebookmark_start_"] img,
a[href*="#ref_footnotebookmark_end_"] img,
a[href*="#ref-footnotebookmark-end-"] img {
  width: 20px !important;
  height: 20px !important;
}
/* A footnote gesture must never pan the WebView viewport. */
html.lumi-footnote-open { touch-action: none !important; }
#lumi-footnote-popover {
  position: fixed;
  left: 12px;
  top: 12px;
  width: max-content;
  min-width: 112px;
  max-width: min(84vw, 300px);
  max-height: min(56vh, 520px);
  box-sizing: border-box;
  overflow: visible;
  z-index: 2147483646;
  padding: 16px 18px;
  border: 1px solid rgba(28, 28, 30, 0.14);
  border-radius: 14px;
  background: #fff;
  color: #242424;
  box-shadow: 0 24px 72px rgba(0, 0, 0, 0.10), 0 6px 24px rgba(0, 0, 0, 0.05);
  font-family: sans-serif;
  font-size: 16px;
  line-height: 1.7;
  text-align: start;
  filter: none;
  opacity: 0;
  transform: translateY(var(--lumi-footnote-motion-y, -8px)) scale(0.965);
  transform-origin: var(--lumi-footnote-arrow-x, 50%) top;
  will-change: opacity, transform;
  touch-action: none !important;
  -webkit-user-select: text;
  user-select: text;
}
#lumi-footnote-popover[data-placement="below"] { --lumi-footnote-motion-y: -8px; transform-origin: var(--lumi-footnote-arrow-x, 50%) top; }
#lumi-footnote-popover[data-placement="above"] { --lumi-footnote-motion-y: 8px; transform-origin: var(--lumi-footnote-arrow-x, 50%) bottom; }
#lumi-footnote-popover[data-state="open"] {
  animation: lumi-footnote-enter calc(190ms * var(--lumi-motion-scale, 1)) cubic-bezier(0.2, 0.82, 0.25, 1) both;
}
#lumi-footnote-popover[data-state="closing"] {
  pointer-events: none;
  animation: lumi-footnote-exit calc(150ms * var(--lumi-motion-scale, 1)) cubic-bezier(0.4, 0, 1, 1) both;
}
#lumi-footnote-popover::before {
  content: '';
  position: absolute;
  left: var(--lumi-footnote-arrow-x, 28px);
  width: 14px;
  height: 14px;
  background: inherit;
  border: inherit;
  transform: translateX(-50%) rotate(45deg);
}
#lumi-footnote-popover[data-placement="below"]::before {
  top: -8px;
  border-right: 0;
  border-bottom: 0;
}
#lumi-footnote-popover[data-placement="above"]::before {
  bottom: -8px;
  border-left: 0;
  border-top: 0;
}
#lumi-footnote-content {
  max-height: calc(min(56vh, 520px) - 32px);
  overflow-x: hidden;
  overflow-y: auto;
  overscroll-behavior: contain;
  touch-action: none !important;
}
#lumi-footnote-content > :first-child { margin-top: 0 !important; }
#lumi-footnote-content > :last-child { margin-bottom: 0 !important; }
#lumi-footnote-content p { margin: 0 0 0.7em !important; }
#lumi-footnote-content img, #lumi-footnote-content svg { max-width: 100% !important; height: auto !important; }
#lumi-footnote-loading {
  display: block;
  width: 20px;
  height: 20px;
  margin: 4px auto;
  border: 2px solid rgba(80, 80, 80, 0.2);
  border-top-color: currentColor;
  border-radius: 50%;
  animation: lumi-footnote-spin calc(800ms * var(--lumi-motion-scale, 1)) linear infinite;
}
#lumi-highlight-layer,
#lumi-underline-layer {
  position: absolute;
  inset: 0 auto auto 0;
  width: 100%;
  height: 100%;
  overflow: visible;
  pointer-events: none;
}
#lumi-highlight-layer {
  z-index: -1;
}
#lumi-gloss-layer {
  position: absolute;
  inset: 0 auto auto 0;
  width: 100%;
  height: 100%;
  overflow: visible;
  pointer-events: none;
  z-index: 2147483001;
}
#lumi-gloss-layer lumi-gloss {
  position: absolute !important;
  display: block !important;
  white-space: nowrap !important;
  pointer-events: none !important;
  margin: 0 !important;
  padding: 0 !important;
  line-height: 1.15 !important;
  text-indent: 0 !important;
  letter-spacing: 0 !important;
  font-family: sans-serif !important;
  font-weight: 400 !important;
  font-style: normal !important;
  -webkit-text-stroke-width: 0 !important;
  writing-mode: horizontal-tb !important;
}
#lumi-underline-layer {
  z-index: 2147483000;
}
.lumi-highlight-block {
  position: absolute;
  pointer-events: none;
  box-sizing: border-box;
}
.lumi-underline-block {
  position: absolute;
  overflow: visible;
  pointer-events: none;
  /* Overlay SVGs are not book illustrations: media caps shrink long vertical lines. */
  max-width: none !important;
  max-height: none !important;
  margin: 0 !important;
  padding: 0 !important;
  border: 0 !important;
  filter: none !important;
}
.lumi-search-highlight-block {
  animation: lumi-search-highlight-pulse calc(2000ms * var(--lumi-motion-scale, 1)) linear forwards;
}
html.lumi-sepia #lumi-footnote-popover { background: #fff8ee; color: #3e2723; }
html.lumi-green #lumi-footnote-popover { background: #f3fbf3; color: #1b4d27; }
html.lumi-sepia-dark #lumi-footnote-popover { background: #3a312a; color: #e8d5bc; }
html.lumi-green-dark #lumi-footnote-popover { background: #1e3527; color: #c8e6c9; }
@keyframes lumi-search-highlight-pulse {
  0%, 50%, 100% { opacity: 0; }
  25%, 75% { opacity: 1; }
}
@keyframes lumi-footnote-enter {
  from { opacity: 0; transform: translateY(var(--lumi-footnote-motion-y, -8px)) scale(0.965); }
  to { opacity: 1; transform: translateY(0) scale(1); }
}
@keyframes lumi-footnote-exit {
  from { opacity: 1; transform: translateY(0) scale(1); }
  to { opacity: 0; transform: translateY(var(--lumi-footnote-motion-y, -8px)) scale(0.975); }
}
@keyframes lumi-footnote-spin { to { transform: rotate(360deg); } }
@media (prefers-reduced-motion: reduce) {
  #lumi-footnote-popover[data-state="open"],
  #lumi-footnote-popover[data-state="closing"] { animation-duration: 1ms; }
}
#lumi-page-stage {
  position: fixed;
  inset: 0;
  display: none;
  overflow: hidden;
  pointer-events: none;
  z-index: 2147483600;
  perspective: 1400px;
  transform-style: preserve-3d;
  isolation: isolate;
}
#lumi-page-stage[data-active="true"] { display: block; }
.lumi-page-surface {
  position: absolute;
  inset: 0;
  overflow: hidden;
  contain: strict;
  isolation: isolate;
  background-color: #fff;
  background-repeat: no-repeat;
  pointer-events: none;
  backface-visibility: hidden;
  transform-style: preserve-3d;
  will-change: transform, opacity, filter;
}
.lumi-page-surface > .lumi-page-copy {
  position: absolute !important;
  top: 0 !important;
  left: 0 !important;
  visibility: visible !important;
  opacity: 1 !important;
  pointer-events: none !important;
  transition: none !important;
  backface-visibility: hidden !important;
}
#lumi-page-stage-shadow {
  position: absolute;
  top: 0;
  bottom: 0;
  width: 18%;
  opacity: 0;
  pointer-events: none;
  z-index: 4;
  will-change: transform, opacity;
}
#lumi-page-stage-shadow[data-side="right"] {
  right: 0;
  background: linear-gradient(to left, rgba(0,0,0,.34), rgba(0,0,0,.10) 35%, transparent);
}
#lumi-page-stage-shadow[data-side="left"] {
  left: 0;
  background: linear-gradient(to right, rgba(0,0,0,.34), rgba(0,0,0,.10) 35%, transparent);
}
"""

    private const val MEDIA_ONLY_ATTR = "data-lumi-media-only"
    private const val MEDIA_WRAPPER_ATTR = "data-lumi-media-wrapper"
    private const val FLOATED_MEDIA_ATTR = "data-lumi-floated-media"
    private const val BLEED_ATTR = "data-lumi-bleed"
    private const val BLEED_HORIZONTAL = "horizontal"
    private const val BLEED_HORIZONTAL_TOP = "horizontal-top"

    private const val FLOATED_MEDIA_CSS = """
html.lumi-paginated body[data-lumi-layout="reflowable"] [data-lumi-floated-media="true"]:not([data-lumi-bounded-float="true"]) {
  float: none !important;
  clear: both !important;
  width: 100% !important;
}
"""

    private val READER_SCRIPT: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildString(
            READER_SCRIPT_PART_1.length + READER_SCRIPT_PART_1B.length +
                READER_SCRIPT_PART_2.length + READER_SCRIPT_PART_2B.length + READER_SCRIPT_PART_3.length +
                READER_SCRIPT_PART_3B.length + EPUB_READER_ALIGNMENT_SCRIPT.length
        ) {
            append(READER_SCRIPT_PART_1)
            append(EPUB_READER_ALIGNMENT_SCRIPT)
            append(READER_SCRIPT_PART_1B)
            append(READER_SCRIPT_PART_2)
            append(READER_SCRIPT_PART_2B)
            append(READER_SCRIPT_PART_3)
            append(READER_SCRIPT_PART_3B)
        }
    }

    private const val READER_SCRIPT_PART_1 = """
(function () {
  'use strict';
  var state = {
    page: 0, total: 1, progression: 'ltr', fixed: false, flow: 'paginated', ready: false,
    writingMode: 'horizontal-tb', reverseAxis: false, pageStep: 1, pageOffsets: [0],
    viewportWidth: 0, viewportHeight: 0, paginating: false, configured: false, mediaSettled: false,
    nativeViewport: null, fixedDesignSize: null, configurationGeneration: 0,
    layoutRevision: 0, stableLayoutRevision: -1,
    pendingProgression: undefined, publisherBox: null, publisherBackground: null, scrollGuard: false, initialFragmentApplied: false,
    transition: 'slide', transitionDurationMs: 260, visualDurationScale: 1, nativePaging: false, animationTimer: 0, suppressClickUntil: 0, preservePublisherBackground: true,
    imagePageCrop: false, publisherPaintOnly: false, pageBottomAligned: false, glossBandPx: 0,
    restoreProgressionInclusive: false, pendingLocator: null,
    readerBackgroundColor: null, coverBackgroundColor: null, autoTextColor: null, publisherHasImageBackground: false,
    readerBackgroundActive: false,
    readerBackgroundHasImage: false,
    readerBackgroundUrl: null,
    readerBackgroundOpacity: 1, readerBackgroundBlurDp: 0,
    autoScrollSpeed: 0, autoScrollFrame: 0, autoScrollLastTime: 0,
    edgeTapLeft: -1, edgeTapRight: 1, canTurnPrevious: true, canTurnNext: true,
    bionicReading: false, textConversionKey: null, chineseMap: null, halfPunctuationMap: null, pendingPreparedPage: null, prepareSerial: 0,
    highlightItems: [], ttsHighlight: null, ttsFollowSuspended: false, searchHighlight: null, dictionarySelection: null,
    insets: { top: 0, right: 0, bottom: 0, left: 0 },
    scrollViewportInsets: { top: 0, bottom: 0 }, scrollViewportBackgroundColor: '#ffffff'
  };
  function visualMillis(base) {
    return Math.max(1, Math.round(base * state.visualDurationScale));
  }
  var resizeTimer = 0;
  var viewportFrozen = false;
  var selectionDispatchTimer = 0;
  var scrollNotifyTimer = 0;
  var ttsScrollSettleTimer = 0;
  var ttsManualScrollPending = false;
  var ttsManualScrollDragging = false;
  var searchHighlightTimer = 0;
  var touchStartX = 0;
  var touchStartY = 0;
  var touchStartTime = 0;
  var touchStartedWithSelection = false;
  var selectionTouchEndTime = 0;
  var initialSelectionRangeApplied = false;
  var readerOwnsSelectionHandles = false;
  var touchLastX = 0;
  var touchLastTime = 0;
  var touchVelocityX = 0;
  var touchBaseX = 0;
  var touchPaging = false;
  var scrollChapterDragDirection = 0;
  var scrollChapterDragStartY = 0;
  var scrollChapterDragOffset = 0;
  var scrollChapterStartedAtTop = false;
  var scrollChapterStartedAtBottom = false;
  var scrollBookEndPosted = false;
  var scrollChapterTurnPending = false;
  var scrollChapterAnimationTimer = 0;
  var imageLongPressTimer = 0;
  var imageLongPressTarget = null;
  var imageLongPressTriggered = false;
  var pageStage = null;
  var pageStageCurrent = null;
  var pageStageTarget = null;
  var pageStageShadow = null;
  var pageStageFrom = 0;
  var pageStageTo = 0;
  var pageStageSide = 1;
  var pageStageProgress = 0;
  var pageStageActive = false;
  var pageStageGeneration = 0;
  var pageStageDurationOverride = 0;
  var footnoteRequestSerial = 0;
  var pageNotifySerial = 0;
  // Load-stage timing for the native trace, in ms since this document's navigation start.
  function traceNow() {
    return Math.round(window.performance && performance.now ? performance.now() : 0);
  }
  var loadTiming = { script: traceNow(), paginations: 0, repaginations: 0 };
  document.addEventListener('DOMContentLoaded', function () {
    loadTiming.domReady = traceNow();
    post('documentReady', {});
  }, { once: true });
  function withLoadTiming(payload) {
    payload.timing = Object.assign({ now: traceNow() }, loadTiming);
    return payload;
  }

  function post(type, payload) {
    try {
      if (window.lumiNative && window.lumiNative.postMessage) {
        window.lumiNative.postMessage(JSON.stringify({
          type: type,
          documentHref: window.location.href,
          payload: payload || {}
        }));
      }
    } catch (_) {}
  }

  // 整章塞进一个 <p>、靠上千个 <br> 换行的书，分页后这一个段落要横跨上百列；
  // Chromium 对这种段落做命中测试/绘制近似平方级，单次就要 2~3 秒，打开和翻页都会卡住。
  // 这里把连续的 <br> 行按组包进块级容器：断行位置与文字不变，每组只跨少数几列。
  var LINE_GROUP_ATTR = 'data-lumi-line-group';
  var LINE_GROUP_PARENT_ATTR = 'data-lumi-line-groups';
  var LINE_GROUP_MIN_BREAKS = 64;
  var LINE_GROUP_BREAKS = 16;
  var lineBreakRunsGrouped = false;

  function isLineGroup(node) {
    return !!node && node.nodeType === Node.ELEMENT_NODE && node.hasAttribute(LINE_GROUP_ATTR);
  }

  // 定位路径把分组容器视为透明，保持与原书 DOM（以及已保存的笔记/进度）一致。
  function logicalChildNodes(parent) {
    if (!parent || parent.nodeType !== Node.ELEMENT_NODE || !parent.hasAttribute(LINE_GROUP_PARENT_ATTR)) {
      return parent ? parent.childNodes : [];
    }
    var children = [];
    Array.prototype.forEach.call(parent.childNodes, function (child) {
      if (isLineGroup(child)) Array.prototype.push.apply(children, child.childNodes);
      else children.push(child);
    });
    return children;
  }

  function groupLongLineBreakRuns() {
    if (lineBreakRunsGrouped || !document.body) return;
    lineBreakRunsGrouped = true;
    var counts = new Map();
    Array.prototype.forEach.call(document.body.getElementsByTagName('br'), function (br) {
      var parent = br.parentNode;
      if (parent && parent.nodeType === Node.ELEMENT_NODE) counts.set(parent, (counts.get(parent) || 0) + 1);
    });
    counts.forEach(function (count, parent) {
      if (count < LINE_GROUP_MIN_BREAKS || isLineGroup(parent)) return;
      var style = window.getComputedStyle(parent);
      if (style.display !== 'block' && style.display !== 'list-item') return;
      var keepIndent = String(style.textIndent || '').indexOf('each-line') >= 0;
      var namespace = parent.namespaceURI || 'http://www.w3.org/1999/xhtml';
      var nodes = Array.prototype.slice.call(parent.childNodes);
      var group = null;
      var groups = 0;
      var breaks = 0;
      nodes.forEach(function (node) {
        if (!group) {
          group = document.createElementNS(namespace, 'lumi-line-group');
          group.setAttribute(LINE_GROUP_ATTR, '');
          group.style.setProperty('display', 'block', 'important');
          group.style.setProperty('margin', '0', 'important');
          group.style.setProperty('padding', '0', 'important');
          group.style.setProperty('border', '0', 'important');
          // 只有原段落首行带缩进；后续分组的首行原本是 <br> 之后的普通行。
          if (groups > 0 && !keepIndent) group.style.setProperty('text-indent', '0', 'important');
          parent.insertBefore(group, node);
          groups += 1;
        }
        group.appendChild(node);
        if (node.nodeType === Node.ELEMENT_NODE && node.localName === 'br' &&
            ++breaks % LINE_GROUP_BREAKS === 0) group = null;
      });
      parent.setAttribute(LINE_GROUP_PARENT_ATTR, '');
    });
  }

  function nodePath(node) {
    var path = [];
    var current = isLineGroup(node) ? (node.firstChild || node.parentNode) : node;
    while (current && current !== document.documentElement) {
      var parent = current.parentNode;
      if (isLineGroup(parent)) parent = parent.parentNode;
      if (!parent) break;
      path.unshift(Array.prototype.indexOf.call(logicalChildNodes(parent), current));
      current = parent;
    }
    return path;
  }

  function nodeAtPath(path) {
    var node = document.documentElement;
    for (var i = 0; node && i < path.length; i++) node = logicalChildNodes(node)[path[i]];
    return node;
  }

  function textOffsetForBoundary(index, node, offset) {
    for (var i = 0; i < index.nodes.length; i++) {
      var info = index.nodes[i];
      if (info.node === node) {
        return info.start + Math.max(0, Math.min(Number(offset) || 0, info.node.nodeValue.length));
      }
    }
    try {
      var prefixRange = document.createRange();
      prefixRange.selectNodeContents(document.body);
      prefixRange.setEnd(node, Math.max(0, Number(offset) || 0));
      return Math.max(0, Math.min(index.text.length, prefixRange.toString().length));
    } catch (_) {
      return 0;
    }
  }

  function locator(node, offset, quote) {
    var text = node && node.nodeValue ? node.nodeValue : '';
    var safeOffset = Math.max(0, Math.min(offset || 0, text.length));
    var index = quote && quote.index ? quote.index : textIndex();
    var textPosition = quote && typeof quote.textPosition === 'number'
      ? quote.textPosition : textOffsetForBoundary(index, node, safeOffset);
    var quoteStart = quote && typeof quote.quoteStart === 'number' ? quote.quoteStart : textPosition;
    var quoteEnd = quote && typeof quote.quoteEnd === 'number'
      ? quote.quoteEnd : Math.min(index.text.length, quoteStart + 96);
    var exact = quote && typeof quote.exact === 'string'
      ? quote.exact : index.text.substring(quoteStart, quoteEnd);
    return {
      version: 2,
      domPath: nodePath(node),
      textOffset: safeOffset,
      textPosition: Math.max(0, Math.min(index.text.length, textPosition)),
      textLength: index.text.length,
      exact: exact,
      prefix: index.text.substring(Math.max(0, quoteStart - 32), quoteStart),
      suffix: index.text.substring(quoteEnd, Math.min(index.text.length, quoteEnd + 32)),
      progression: state.total > 1 ? state.page / (state.total - 1) :
        (quoteStart / Math.max(1, index.text.length))
    };
  }

  function comicImageElement(position) {
    if (!position) return null;
    var images = document.querySelectorAll('[data-lumi-comic-image]');
    for (var i = 0; i < images.length; i++) {
      try {
        var item = JSON.parse(images[i].getAttribute('data-lumi-comic-image'));
        if (item.document === position.document && item.image === position.image && item.occurrence === position.occurrence) return images[i];
      } catch (_) {}
    }
    return null;
  }

  var locatorFrameCache = null;
  function currentLocator() {
    var key = [state.configurationGeneration, state.layoutRevision, state.page, window.scrollX, window.scrollY].join(':');
    if (locatorFrameCache && locatorFrameCache.key === key) return locatorFrameCache.value;
    var value = computeCurrentLocator();
    locatorFrameCache = {key:key, value:value};
    requestAnimationFrame(function () { locatorFrameCache = null; });
    return value;
  }

  function computeCurrentLocator() {
    var result = currentTextLocator();
    var inset = state.flow === 'scrolled' ? scrollContentInsets() : {top: 0, bottom: 0};
    if (state.flow === 'scrolled' && !state.fixed) {
      var metrics = scrollMetrics();
      result.scrollFraction = metrics.maxScrollY > 0 ? metrics.scrollY / metrics.maxScrollY : 0;
    }
    var images = document.querySelectorAll('[data-lumi-comic-image]');
    for (var imageIndex = 0; imageIndex < images.length; imageIndex++) {
      var imageRect = images[imageIndex].getBoundingClientRect();
      if (imageRect.width <= 0 || imageRect.height <= 0 || imageRect.bottom <= inset.top || imageRect.top >= viewportHeight() - inset.bottom ||
          imageRect.right <= 0 || imageRect.left >= viewportWidth()) continue;
      try {
        var position = JSON.parse(images[imageIndex].getAttribute('data-lumi-comic-image'));
        position.scroll = state.flow === 'scrolled' ? Math.max(0, Math.min(1, (inset.top - imageRect.top) / imageRect.height)) : 0;
        result.comicImage = position;
        if (state.flow === 'scrolled' && !state.fixed) {
          result.scrollAnchorOffset = imageRect.top + imageRect.height * position.scroll - inset.top;
        }
        return result;
      } catch (_) {}
    }
    return result;
  }

  function currentTextLocator() {
    var index = textIndex();
    var nodeRange = document.createRange();
    var scrollInset = state.flow === 'scrolled' ? scrollContentInsets() : {top: 0, bottom: 0};
    var visibleTop = scrollInset.top;
    var visibleBottom = viewportHeight() - scrollInset.bottom;
    // Pagination already measured the first text on each physical column.
    // Line spacing can replace a recorded node, in which case scan as usual.
    var first = firstTextByColumn && firstTextByColumn[state.pageOffsets[state.page]];
    var from = first ? index.nodes.findIndex(function (info) { return info.node === first; }) : 0;
    for (var i = Math.max(0, from); i < index.nodes.length; i++) {
      var info = index.nodes[i];
      if (!info.node.nodeValue || !info.node.nodeValue.trim()) continue;
      nodeRange.selectNodeContents(info.node);
      var rects = nodeRange.getClientRects();
      for (var r = 0; r < rects.length; r++) {
        var rect = rects[r];
        var physicalPage = physicalPageForRect(rect);
        var logicalPage = state.flow === 'scrolled'
          ? physicalPage : logicalPageForPhysical(physicalPage);
        if (state.flow === 'scrolled') {
          if (rect.bottom <= visibleTop || rect.top >= visibleBottom) continue;
        } else if (logicalPage !== state.page) continue;
        var x = Math.max(1, Math.min(viewportWidth() - 2, rect.left + Math.min(4, rect.width / 2)));
        var y = Math.max(state.flow === 'scrolled' ? visibleTop + 1 : 1,
          Math.min(visibleBottom - 2, rect.top + Math.min(4, rect.height / 2)));
        var range = document.caretRangeFromPoint ? document.caretRangeFromPoint(x, y) : null;
        if (range && document.body.contains(range.startContainer) &&
            (state.flow === 'scrolled' || pageForRange(range) === state.page)) {
          var position = locator(range.startContainer, range.startOffset, { index: index });
          if (state.flow === 'scrolled' && range.startContainer.nodeType === Node.TEXT_NODE) {
            var anchorRect = range.getClientRects()[0];
            if (anchorRect && anchorRect.height > 0) position.scrollAnchorOffset = anchorRect.top - visibleTop;
          }
          return position;
        }
        var startRange = document.createRange();
        startRange.setStart(info.node, 0);
        startRange.collapse(true);
        if (pageForRange(startRange) === state.page) {
          return locator(info.node, 0, { index: index, textPosition: info.start });
        }
      }
    }
    return {
      version: 2,
      textPosition: 0,
      textLength: index.text.length,
      progression: state.total > 1 ? state.page / (state.total - 1) : 0
    };
  }

  function currentPagePayload() {
    var position = currentLocator();
    if (state.flow === 'scrolled' && (state.fixed || isMediaOnlyPage())) {
      position.numberingPageCount = 1;
      position.numberingPageIndex = 0;
    } else if (state.flow === 'scrolled' && state.numberingStarts) {
      position.numberingPageCount = state.numberingStarts.length;
      var character = position.textPosition || 0;
      var low = 0, high = state.numberingStarts.length;
      while (low < high) {
        var middle = (low + high) >>> 1;
        if (state.numberingStarts[middle] <= character) low = middle + 1; else high = middle;
      }
      position.numberingPageIndex = Math.max(0, low - 1);
    }
    return {
      pageIndex: state.page,
      pageCount: state.total,
      reverseAxis: state.reverseAxis,
      pageSerial: pageNotifySerial,
      configurationGeneration: state.configurationGeneration,
      layoutRevision: state.layoutRevision,
      locator: position
    };
  }

  // The sanitized chapter is immutable between layout passes. Cache only the
  // final paginated text, after line spacing and inline rules have split nodes.
  var pagedTextIndex = null;
  function textIndex() {
    if (pagedTextIndex) return pagedTextIndex;
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    var nodes = [];
    var text = '';
    var node;
    while ((node = walker.nextNode())) {
      var parent = node.parentElement;
      if (!parent || parent.closest('script,style,noscript,#lumi-gloss-layer')) continue;
      nodes.push({ node: node, start: text.length, end: text.length + node.nodeValue.length });
      text += node.nodeValue;
    }
    var index = { nodes: nodes, text: text };
    if (firstTextByColumn && !state.paginating) pagedTextIndex = index;
    return index;
  }

  function normalizedQuoteIndex(index) {
    if (index.normalized) return index.normalized;
    var value = '';
    var sourceOffsets = [];
    var converted = normalizeQuoteCharacters(index.text);
    for (var i = 0; i < converted.length; i++) {
      var character = converted.charAt(i);
      if (/\s/.test(character) || character === '\u00a0' || character === '\u200b' ||
          character === '\u200c' || character === '\u200d' || character === '\u2060' ||
          character === '\ufeff') continue;
      value += character;
      sourceOffsets.push(i);
    }
    index.normalized = { value: value, sourceOffsets: sourceOffsets };
    return index.normalized;
  }

  function normalizeQuoteText(value) {
    return normalizeQuoteCharacters(value)
      .replace(/[\s\u00a0\u200b-\u200d\u2060\ufeff]/g, '');
  }

  function commonPrefixLength(source, expected) {
    var count = 0;
    while (count < source.length && count < expected.length &&
           source.charAt(count) === expected.charAt(count)) count++;
    return count;
  }

  function commonSuffixLength(source, expected) {
    var count = 0;
    while (count < source.length && count < expected.length &&
           source.charAt(source.length - 1 - count) === expected.charAt(expected.length - 1 - count)) count++;
    return count;
  }

  function rangeAtOffsets(index, start, end, measurementRange) {
    if (start < 0 || end < start || end > index.text.length) return null;
    var nodes = index.nodes;
    function firstEndingAfter(offset) {
      var low = 0;
      var high = nodes.length;
      while (low < high) {
        var middle = (low + high) >>> 1;
        if (nodes[middle].end <= offset) low = middle + 1;
        else high = middle;
      }
      return nodes[low] || null;
    }
    var startInfo = start === index.text.length
      ? nodes[nodes.length - 1] || null : firstEndingAfter(start);
    var endInfo = end === start ? startInfo : firstEndingAfter(end - 1);
    if (!startInfo || !endInfo) return null;
    var range = measurementRange || document.createRange();
    range.setStart(startInfo.node, Math.max(0, start - startInfo.start));
    range.setEnd(endInfo.node, Math.max(0, end - endInfo.start));
    return range;
  }

  function quoteRange(target, index) {
    var exact = target && target.exact ? String(target.exact) : '';
    if (!exact) return null;
    index = index || textIndex();
    var normalized = normalizedQuoteIndex(index);
    var normalizedExact = normalizeQuoteText(exact);
    if (!normalizedExact) return null;
    var prefix = normalizeQuoteText(target && target.prefix).slice(-32);
    var suffix = target && Number(target.version || 1) >= 2
      ? normalizeQuoteText(target.suffix).slice(0, 32) : '';
    var expected = 0;
    if (target && typeof target.textPosition === 'number' && Number(target.textLength) > 0) {
      expected = Math.max(0, target.textPosition) / Math.max(1, target.textLength) * normalized.value.length;
    } else if (target && typeof target.progression === 'number') {
      expected = Math.max(0, Math.min(1, target.progression)) * normalized.value.length;
    }
    var from = 0;
    var best = -1;
    var bestScore = -1;
    var bestDistance = Number.MAX_VALUE;
    while (from <= normalized.value.length) {
      var at = normalized.value.indexOf(normalizedExact, from);
      if (at < 0) break;
      var score = commonSuffixLength(normalized.value.substring(0, at), prefix) +
        commonPrefixLength(normalized.value.substring(at + normalizedExact.length), suffix);
      var distance = Math.abs(at - expected);
      if (score > bestScore || (score === bestScore && distance < bestDistance)) {
        best = at;
        bestScore = score;
        bestDistance = distance;
      }
      from = at + 1;
    }
    if (best < 0) return null;
    var sourceStart = normalized.sourceOffsets[best];
    var sourceEnd = normalized.sourceOffsets[best + normalizedExact.length - 1] + 1;
    return rangeAtOffsets(index, sourceStart, sourceEnd);
  }

  function rangeMatchesExact(range, exact) {
    return !exact || normalizeQuoteText(range && range.toString()) === normalizeQuoteText(exact);
  }

  function rangeFromLocators(start, end, exact, index) {
    index = index || textIndex();
    if (start && end && typeof start.textPosition === 'number' && typeof end.textPosition === 'number') {
      var positioned = rangeAtOffsets(index, start.textPosition, end.textPosition);
      if (positioned && rangeMatchesExact(positioned, exact || start.exact)) return positioned;
    }
    var startNode = nodeAtPath((start && start.domPath) || []);
    var endNode = nodeAtPath((end && end.domPath) || []);
    if (startNode && endNode && startNode.nodeType === Node.TEXT_NODE && endNode.nodeType === Node.TEXT_NODE) {
      try {
        var direct = document.createRange();
        direct.setStart(startNode, Math.min(start.textOffset || 0, startNode.nodeValue.length));
        direct.setEnd(endNode, Math.min(end.textOffset || 0, endNode.nodeValue.length));
        if (rangeMatchesExact(direct, exact || start.exact)) return direct;
      } catch (_) {}
    }
    if (!start) return null;
    var quote = Object.assign({}, start);
    if (exact) quote.exact = exact;
    return quoteRange(quote, index);
  }

  function physicalPageForRect(rect) {
    if (!rect) return 0;
    if (state.flow === 'scrolled') {
      var metrics = scrollMetrics();
      return Math.max(0, Math.floor((rect.top + metrics.scrollY - scrollContentInsets().top) / metrics.clientHeight));
    }
    var physical = state.pageOffsets[state.page] || 0;
    var originalLeft = rect.left + (state.reverseAxis ? -physical : physical) * state.pageStep;
    return Math.max(0, Math.floor((Math.abs(originalLeft) + 0.5) / Math.max(1, state.pageStep)));
  }

  function logicalPageForPhysical(physicalPage) {
    var offsets = state.pageOffsets || [0];
    var exact = offsets.indexOf(physicalPage);
    if (exact >= 0) return exact;
    var nearest = 0;
    var distance = Number.MAX_VALUE;
    for (var i = 0; i < offsets.length; i++) {
      var candidate = Math.abs(offsets[i] - physicalPage);
      if (candidate < distance) { nearest = i; distance = candidate; }
    }
    return nearest;
  }

  function pageForRange(range) {
    var physical = physicalPageForRect(range && range.getBoundingClientRect());
    return state.flow === 'scrolled' ? Math.max(0, Math.min(state.total - 1, physical)) : logicalPageForPhysical(physical);
  }

  function viewportWidth() {
    if (viewportFrozen && state.viewportWidth > 0) return state.viewportWidth;
    if (state.nativeViewport && state.nativeViewport.width > 0) return Math.round(state.nativeViewport.width);
    var visual = window.visualViewport && window.visualViewport.width;
    return Math.max(1, Math.round(visual || window.outerWidth || window.innerWidth || document.documentElement.clientWidth));
  }

  function viewportHeight() {
    if (viewportFrozen && state.viewportHeight > 0) return state.viewportHeight;
    if (state.nativeViewport && state.nativeViewport.height > 0) return Math.round(state.nativeViewport.height);
    var visual = window.visualViewport && window.visualViewport.height;
    return Math.max(1, Math.round(visual || window.outerHeight || window.innerHeight || document.documentElement.clientHeight));
  }

  function updateReadingAxis() {
    var style = window.getComputedStyle(document.body);
    state.writingMode = String(style.writingMode || style.webkitWritingMode || 'horizontal-tb').toLowerCase();
    document.documentElement.classList.toggle('lumi-horizontal', state.writingMode.startsWith('horizontal'));
    var verticalReverse = state.writingMode.indexOf('vertical-rl') === 0 ||
      state.writingMode.indexOf('sideways-rl') === 0;
    var horizontalRtl = state.writingMode.indexOf('horizontal') === 0 && style.direction === 'rtl';
    state.reverseAxis = state.progression === 'rtl' || verticalReverse || horizontalRtl;
  }

  function pageX(page) {
    var physical = state.pageOffsets[Math.max(0, Math.min(page, state.total - 1))] || 0;
    return physical * state.pageStep * (state.reverseAxis ? 1 : -1);
  }

  function ensurePageStage() {
    if (pageStage && pageStage.isConnected) return pageStage;
    pageStage = document.createElement('div');
    pageStage.id = 'lumi-page-stage';
    pageStage.setAttribute('aria-hidden', 'true');
    pageStageCurrent = document.createElement('div');
    pageStageCurrent.className = 'lumi-page-surface';
    pageStageCurrent.style.zIndex = '3';
    pageStageTarget = document.createElement('div');
    pageStageTarget.className = 'lumi-page-surface';
    pageStageTarget.style.zIndex = '2';
    pageStageShadow = document.createElement('div');
    pageStageShadow.id = 'lumi-page-stage-shadow';
    pageStage.appendChild(pageStageTarget);
    pageStage.appendChild(pageStageCurrent);
    pageStage.appendChild(pageStageShadow);
    document.documentElement.appendChild(pageStage);
    return pageStage;
  }

  function cloneBodyForPage(page) {
    var source = document.body;
    var sourceClone = source.cloneNode(true);
    var clone = document.createElement('div');
    Array.prototype.forEach.call(sourceClone.attributes || [], function (attribute) {
      if (attribute.name !== 'id') clone.setAttribute(attribute.name, attribute.value);
    });
    clone.classList.add('lumi-page-copy');
    while (sourceClone.firstChild) clone.appendChild(sourceClone.firstChild);
    clone.querySelectorAll('#lumi-reader-script, #lumi-page-stage, #lumi-publisher-background, #lumi-reader-background').forEach(function (node) {
      node.remove();
    });
    clone.style.setProperty('width', source.offsetWidth + 'px', 'important');
    clone.style.setProperty('height', source.offsetHeight + 'px', 'important');
    clone.style.setProperty('min-width', source.offsetWidth + 'px', 'important');
    clone.style.setProperty('min-height', source.offsetHeight + 'px', 'important');
    clone.style.setProperty('max-height', source.offsetHeight + 'px', 'important');
    clone.style.setProperty('overflow', 'visible', 'important');
    clone.style.setProperty('transform', 'translate3d(' + pageX(page) + 'px,0,0)', 'important');
    clone.style.setProperty('visibility', 'visible', 'important');
    clone.style.setProperty('opacity', '1', 'important');
    clone.style.setProperty('transition', 'none', 'important');
    clone.style.setProperty('pointer-events', 'none', 'important');
    return clone;
  }

  function isOpaqueBackgroundColor(color) {
    var normalized = String(color || '').replace(/\s+/g, '').toLowerCase();
    if (!normalized || normalized === 'transparent') return false;
    var rgba = normalized.match(/^rgba\([^,]+,[^,]+,[^,]+,([^)]+)\)$/);
    return !rgba || Number(rgba[1]) > 0.001;
  }

  function pagePaperBackground() {
    var root = document.documentElement;
    var body = document.body;
    var publisher = document.getElementById('lumi-publisher-background');
    var candidates = [];
    if (publisher && window.getComputedStyle(publisher).display !== 'none') candidates.push(window.getComputedStyle(publisher));
    candidates.push(window.getComputedStyle(body));
    candidates.push(window.getComputedStyle(root));
    var color = '';
    var image = 'none';
    var imageSource = null;
    candidates.forEach(function (style) {
      if (!color && isOpaqueBackgroundColor(style.backgroundColor)) color = style.backgroundColor;
      if (image === 'none' && String(style.backgroundImage || 'none') !== 'none') {
        image = style.backgroundImage;
        imageSource = style;
      }
    });
    if (!color) {
      if (state.readerBackgroundColor) color = state.readerBackgroundColor;
      else if (root.classList.contains('lumi-night')) color = '#111111';
      else if (root.classList.contains('lumi-sepia-dark')) color = '#2b2118';
      else if (root.classList.contains('lumi-green-dark')) color = '#142a1a';
      else if (root.classList.contains('lumi-sepia')) color = '#f5e6d3';
      else if (root.classList.contains('lumi-green')) color = '#e8f5e9';
      else color = '#ffffff';
    }
    return {
      color: color,
      image: image,
      size: imageSource ? imageSource.backgroundSize : 'auto',
      position: imageSource ? imageSource.backgroundPosition : '0% 0%',
      repeat: imageSource ? imageSource.backgroundRepeat : 'no-repeat',
      attachment: 'scroll',
      origin: imageSource ? imageSource.backgroundOrigin : 'padding-box',
      clip: imageSource ? imageSource.backgroundClip : 'border-box',
      blendMode: imageSource ? imageSource.backgroundBlendMode : 'normal'
    };
  }

  function applyPagePaper(surface, paper) {
    surface.style.backgroundColor = paper.color;
    surface.style.backgroundImage = paper.image;
    surface.style.backgroundSize = paper.size;
    surface.style.backgroundPosition = paper.position;
    surface.style.backgroundRepeat = paper.repeat;
    surface.style.backgroundAttachment = paper.attachment;
    surface.style.backgroundOrigin = paper.origin;
    surface.style.backgroundClip = paper.clip;
    surface.style.backgroundBlendMode = paper.blendMode;
  }

  function clearPageStage() {
    ++pageStageGeneration;
    if (!pageStage) return;
    pageStage.removeAttribute('data-active');
    pageStage.style.display = 'none';
    pageStageCurrent.replaceChildren();
    pageStageTarget.replaceChildren();
    pageStageCurrent.style.cssText = 'z-index:3';
    pageStageTarget.style.cssText = 'z-index:2';
    pageStageShadow.style.cssText = '';
    pageStageProgress = 0;
    pageStageActive = false;
  }

  function settlePageStage(page) {
    var body = document.body;
    body.style.transition = 'none';
    body.style.opacity = '1';
    body.style.transform = 'translate3d(' + pageX(page) + 'px,0,0)';
    body.style.visibility = 'visible';
    clearPageStage();
  }

  function settleActivePageStageForInput(notify) {
    clearTimeout(state.animationTimer);
    if (!pageStageActive) return false;
    ++pageNotifySerial;
    settlePageStage(state.page);
    if (notify !== false) {
      post('page', currentPagePayload());
    }
    return true;
  }

  function preparePageStage(targetPage) {
    if (state.flow !== 'paginated' || state.fixed || targetPage < 0 || targetPage >= state.total || targetPage === state.page) return false;
    if (pageStageActive && pageStageFrom === state.page && pageStageTo === targetPage) return true;
    ensurePageStage();
    clearTimeout(state.animationTimer);
    clearPageStage();
    pageStageFrom = state.page;
    pageStageTo = targetPage;
    pageStageSide = pageX(targetPage) < pageX(state.page) ? 1 : -1;
    var paper = pagePaperBackground();
    pageStage.style.backgroundColor = paper.color;
    applyPagePaper(pageStageCurrent, paper);
    applyPagePaper(pageStageTarget, paper);
    pageStageCurrent.appendChild(cloneBodyForPage(pageStageFrom));
    pageStageTarget.appendChild(cloneBodyForPage(pageStageTo));
    pageStage.dataset.active = 'true';
    pageStage.style.display = 'block';
    pageStageActive = true;
    document.body.style.visibility = 'hidden';
    updatePageStage(0, 0);
    return true;
  }

  function updatePageStage(progress, dragDx, keepTransition) {
    if (!pageStageActive) return;
    progress = Math.max(0, Math.min(1, Number(progress) || 0));
    pageStageProgress = progress;
    var width = Math.max(1, state.viewportWidth);
    var completeX = -pageStageSide * width;
    var currentX = typeof dragDx === 'number' ? dragDx : completeX * progress;
    var forward = pageStageTo > pageStageFrom;
    var upper = forward ? pageStageCurrent : pageStageTarget;
    var lower = forward ? pageStageTarget : pageStageCurrent;
    upper.style.zIndex = '3';
    lower.style.zIndex = '2';
    // RTL changes the physical side only; the turning sheet still follows book order.
    var targetParallaxRatio = state.transition === 'curl' ? 0.06 : 0.08;
    var targetParallax = forward
      ? pageStageSide * width * targetParallaxRatio * (1 - progress)
      : currentX * targetParallaxRatio;
    var upperX = forward ? currentX : pageStageSide * width + currentX;
    if (!keepTransition) {
      pageStageCurrent.style.transition = 'none';
      pageStageTarget.style.transition = 'none';
      pageStageShadow.style.transition = 'none';
    }
    lower.style.transform = 'translate3d(' + targetParallax + 'px,0,0)';
    lower.style.opacity = '1';
    lower.style.filter = 'brightness(' + (forward ? 0.90 + progress * 0.10 : 1 - progress * 0.10) + ')';
    upper.style.opacity = '1';
    pageStageTarget.style.clipPath = 'inset(0)';
    pageStageCurrent.style.clipPath = 'inset(0)';
    pageStageShadow.dataset.side = pageStageSide > 0 ? 'right' : 'left';
    if (state.transition === 'curl') {
      var sheetSide = forward ? pageStageSide : -pageStageSide;
      var sheetProgress = forward ? progress : 1 - progress;
      var edge = sheetSide > 0 ? 100 - sheetProgress * 100 : sheetProgress * 100;
      var wave = Math.sin(progress * Math.PI) * 2.4;
      var clip;
      if (sheetSide > 0) {
        clip = 'polygon(0 0,' + edge + '% 0,' + (edge + wave) + '% 18%,' + (edge - wave * 0.55) + '% 50%,' + (edge + wave) + '% 82%,' + edge + '% 100%,0 100%)';
      } else {
        clip = 'polygon(' + edge + '% 0,100% 0,100% 100%,' + edge + '% 100%,' + (edge - wave) + '% 82%,' + (edge + wave * 0.55) + '% 50%,' + (edge - wave) + '% 18%)';
      }
      upper.style.transformOrigin = sheetSide > 0 ? '0% 50%' : '100% 50%';
      upper.style.transform = 'translate3d(' + (-sheetSide * width * sheetProgress * 0.035) + 'px,0,0)';
      upper.style.clipPath = clip;
      upper.style.filter = 'brightness(' + (1 - sheetProgress * 0.08) + ')';
      pageStageShadow.style.width = '16%';
      pageStageShadow.style.opacity = String(Math.sin(progress * Math.PI) * 0.82);
      pageStageShadow.style.transform = 'translate3d(' + upperX + 'px,0,0)';
    } else {
      upper.style.transformOrigin = '50% 50%';
      upper.style.transform = 'translate3d(' + upperX + 'px,0,0)';
      upper.style.filter = 'none';
      pageStageShadow.style.opacity = String(Math.min(0.68, progress * 0.82));
      pageStageShadow.style.transform = 'translate3d(' + upperX + 'px,0,0)';
    }
  }

  function animatePageStage(commit, notify) {
    if (!pageStageActive) return;
    var baseDuration = state.transitionDurationMs;
    var remaining = commit ? 1 - pageStageProgress : pageStageProgress;
    var duration = Math.max(Math.min(visualMillis(110), baseDuration), Math.round(baseDuration * Math.max(0.3, remaining)));
    if (pageStageDurationOverride > 0) {
      duration = Math.min(duration, pageStageDurationOverride);
      pageStageDurationOverride = 0;
    }
    var easing = state.transition === 'curl' ? 'cubic-bezier(.18,.78,.16,1)' : 'cubic-bezier(.2,.72,.2,1)';
    pageStageCurrent.style.transition = 'transform ' + duration + 'ms ' + easing + ', clip-path ' + duration + 'ms ' + easing + ', filter ' + duration + 'ms ease';
    pageStageTarget.style.transition = 'transform ' + duration + 'ms ' + easing + ', clip-path ' + duration + 'ms ' + easing + ', filter ' + duration + 'ms ease';
    pageStageShadow.style.transition = 'transform ' + duration + 'ms ' + easing + ', opacity ' + duration + 'ms ease';
    void pageStage.offsetWidth;
    var destination = commit ? 1 : 0;
    var animationGeneration = pageStageGeneration;
    requestAnimationFrame(function () {
      if (!pageStageActive || animationGeneration !== pageStageGeneration) return;
      updatePageStage(destination, undefined, true);
    });
    clearTimeout(state.animationTimer);
    state.animationTimer = setTimeout(function () {
      if (!pageStageActive || animationGeneration !== pageStageGeneration) return;
      var settledPage = commit ? pageStageTo : pageStageFrom;
      state.page = settledPage;
      settlePageStage(settledPage);
      if (commit && notify !== false) {
        post('page', currentPagePayload());
      }
    }, duration + 24);
  }

  function moveToPage(page, notify) {
    var notificationSerial = ++pageNotifySerial;
    var previousPage = state.page;
    var targetPage = Math.max(0, Math.min(page, state.total - 1));
    var shouldAnimate = notify !== false && previousPage !== targetPage;
    var adjacent = Math.abs((state.pageOffsets[targetPage] || 0) - (state.pageOffsets[previousPage] || 0)) === 1;
    var canStage = shouldAnimate && adjacent && (state.transition === 'slide' || state.transition === 'curl') &&
      state.flow === 'paginated' && !state.fixed;
    if (canStage && preparePageStage(targetPage)) {
      state.page = targetPage;
      animatePageStage(true, notify);
      return;
    }
    if (pageStageActive && pageStageTo === targetPage) {
      state.page = targetPage;
      animatePageStage(true, notify);
      return;
    }
    state.page = targetPage;
    var body = document.body;
    clearTimeout(state.animationTimer);
    if (state.fixed) {
      // 固定排版整页的缩放/偏移由 paginate() 的 fixed 分支负责；翻页或再次 configure
      // 进入这里时不能覆盖 transform，否则整页会丢掉缩放（页边距看起来“不生效”）。
      clearPageStage();
      body.style.visibility = 'visible';
      body.style.transition = 'none';
      body.style.opacity = '1';
      window.scrollTo(0, 0);
    } else if (state.flow === 'scrolled') {
      clearPageStage();
      body.style.visibility = 'visible';
      body.style.transition = 'none';
      body.style.opacity = '1';
      body.style.transform = '';
      var metrics = scrollMetrics();
      window.scrollTo(0, Math.min(metrics.maxScrollY, state.page * metrics.clientHeight));
    } else {
      var x = pageX(state.page);
      window.scrollTo(0, 0);
      if (shouldAnimate && state.transition === 'fade') {
        var fadeOutDuration = Math.max(1, Math.round(state.transitionDurationMs / 2));
        var fadeInDuration = Math.max(1, state.transitionDurationMs - fadeOutDuration);
        body.style.transition = 'opacity ' + fadeOutDuration + 'ms ease-out';
        body.style.opacity = '0';
        state.animationTimer = setTimeout(function () {
          body.style.transition = 'none';
          body.style.transform = 'translate3d(' + x + 'px,0,0)';
          void body.offsetWidth;
          body.style.transition = 'opacity ' + fadeInDuration + 'ms ease-in';
          body.style.opacity = '1';
          state.animationTimer = setTimeout(function () { body.style.transition = 'none'; }, fadeInDuration);
        }, fadeOutDuration);
      } else {
        body.style.opacity = '1';
        body.style.transition = 'none';
        body.style.transform = 'translate3d(' + x + 'px,0,0)';
      }
    }
    if (notify !== false) {
      var notifyPage = function () {
        if (notificationSerial !== pageNotifySerial || state.page !== targetPage) return;
        post('page', currentPagePayload());
      };
      if (state.transition === 'none' && state.flow === 'paginated') {
        requestAnimationFrame(function () {
          void body.offsetWidth;
          requestAnimationFrame(notifyPage);
        });
      } else {
        notifyPage();
      }
    }
  }

  function syncToPage(page) {
    var notificationSerial = ++pageNotifySerial;
    var targetPage = Math.max(0, Math.min(page, state.total - 1));
    var body = document.body;
    clearTimeout(state.animationTimer);
    cancelImageLongPress();
    imageLongPressTriggered = false;
    touchPaging = false;
    clearPageStage();
    state.page = targetPage;
    body.style.visibility = 'visible';
    body.style.transition = 'none';
    body.style.opacity = '1';
    if (state.fixed) {
      window.scrollTo(0, 0);
    } else if (state.flow === 'scrolled') {
      body.style.transform = '';
      var metrics = scrollMetrics();
      window.scrollTo(0, Math.min(metrics.maxScrollY, state.page * metrics.clientHeight));
    } else {
      window.scrollTo(0, 0);
      body.style.transform = 'translate3d(' + pageX(state.page) + 'px,0,0)';
    }
    requestAnimationFrame(function () {
      void body.offsetWidth;
      requestAnimationFrame(function () {
        if (notificationSerial !== pageNotifySerial || state.page !== targetPage) return;
        post('page', currentPagePayload());
      });
    });
  }

  function turnByDirection(direction, manual) {
    if (manual) {
      setAutoScrollSpeed(0);
      post('manualScroll', {});
    }
    direction = Number(direction) < 0 ? -1 : 1;
    // Do not queue input behind a running transition. Finalize the already
    // committed page synchronously, then start the next adjacent animation.
    var interrupted = settleActivePageStageForInput(true);
    if (interrupted) pageStageDurationOverride = visualMillis(state.transition === 'curl' ? 190 : 150);
    var target = state.page + direction;
    if (target >= 0 && target < state.total) moveToPage(target, true);
    else post('chapterTurn', { direction: direction });
  }

  function fulfillPreparedPageRequest() {
    var request = state.pendingPreparedPage;
    if (!request || !state.ready || state.paginating || state.stableLayoutRevision !== state.layoutRevision) return false;
    var serial = state.prepareSerial;
    moveToPage(request.page, false);
    function publish() {
      if (serial !== state.prepareSerial || state.pendingPreparedPage !== request ||
          state.stableLayoutRevision !== state.layoutRevision) return;
      state.pendingPreparedPage = null;
      loadTiming.prepareMs = traceNow() - (request.requestedAt || 0);
      post('pagePrepared', withLoadTiming({
        configurationGeneration: state.configurationGeneration,
        layoutRevision: state.layoutRevision,
        requestToken: request.token,
        pageIndex: state.page,
        pageCount: state.total,
        reverseAxis: state.reverseAxis,
        pageSerial: pageNotifySerial,
        locator: currentLocator()
      }));
    }
    if (request.useVisualFence && state.nativePaging && state.flow === 'paginated') publish();
    else requestAnimationFrame(function () { requestAnimationFrame(publish); });
    return true;
  }

  function preparePage(page, requestToken, useVisualFence) {
    state.prepareSerial += 1;
    state.pendingPreparedPage = {
      page: Math.max(0, Number(page) || 0),
      token: Number(requestToken) || 0,
      useVisualFence: useVisualFence === true,
      requestedAt: traceNow()
    };
    fulfillPreparedPageRequest();
  }

  function snapBackPage() {
    if (pageStageActive) {
      animatePageStage(false, false);
      return;
    }
    var body = document.body;
    body.style.transition = 'transform ' + visualMillis(190) + 'ms cubic-bezier(.2,.72,.2,1)';
    body.style.transform = 'translate3d(' + pageX(state.page) + 'px,0,0)';
    clearTimeout(state.animationTimer);
    state.animationTimer = setTimeout(function () { body.style.transition = 'none'; }, visualMillis(210));
  }

"""

    private const val READER_SCRIPT_PART_1B = """
  var initialMediaStarted = false;
  function settleMedia(deferOffscreenStartImages) {
    var imageJobs = Array.prototype.map.call(document.images || [], function (image) {
      if (image.complete) return Promise.resolve();
      // The author already marked these images as lazy. At the start of a scrolling
      // chapter, an explicitly sized image more than a viewport ahead can paint later.
      if (deferOffscreenStartImages && image.loading === 'lazy' &&
          /^[1-9][0-9]*${'$'}/.test(image.getAttribute('width') || '') &&
          /^[1-9][0-9]*${'$'}/.test(image.getAttribute('height') || '') &&
          image.getBoundingClientRect().top > 2 * window.innerHeight) return Promise.resolve();
      if (image.decode) return image.decode().catch(function () {});
      return new Promise(function (resolve) {
        image.addEventListener('load', resolve, { once: true });
        image.addEventListener('error', resolve, { once: true });
      });
    });
    var fontJob = document.fonts && document.fonts.ready ? document.fonts.ready.catch(function () {}) : Promise.resolve();
    loadTiming.images = imageJobs.length;
    var settled = Promise.all([fontJob, Promise.all(imageJobs)]).then(function () {
      loadTiming.mediaSettled = traceNow();
    });
    // 个别 WebView/损坏媒体会让 decode() 或 fonts.ready 永不结束。分页不能因此永久
    // 卡在不可见状态；超时后先显示页面，媒体完成加载时浏览器仍会正常补画。
    var timeout = new Promise(function (resolve) { setTimeout(resolve, 1800); });
    return Promise.race([settled, timeout]);
  }

  function startInitialMedia(deferOffscreenStartImages) {
    if (initialMediaStarted) return;
    initialMediaStarted = true;
    settleMedia(deferOffscreenStartImages).then(function () {
      state.mediaSettled = true;
      if (state.configured) paginateAfterInitialFonts();
    });
  }

  // 阅读器覆盖字体由 configure 注入，排版用到它时才开始加载；先按回退字体分页再在
  // 字体到达后整章重排，会让首屏和每个预加载页都多付一次分页。首次分页前先让布局
  // 发起实际用到的字体请求，并短暂等待它们完成。
  var initialFontWait = null;
  function paginateAfterInitialFonts() {
    if (state.ready || loadTiming.paginations > 0) { paginate(state.pendingProgression); return; }
    if (initialFontWait) return;
    var job = null;
    try {
      if (document.body) void document.body.offsetHeight;
      if (document.fonts && document.fonts.status === 'loading' && document.fonts.ready) {
        job = document.fonts.ready.catch(function () {});
      }
    } catch (_) {}
    if (!job) { paginate(state.pendingProgression); return; }
    initialFontWait = Promise.race([job, new Promise(function (resolve) { setTimeout(resolve, 700); })])
      .then(function () {
        initialFontWait = null;
        if (!state.ready && !state.paginating && loadTiming.paginations === 0) paginate(state.pendingProgression);
      });
  }

  function pixels(value) {
    var number = parseFloat(value || '0');
    return Number.isFinite(number) ? number : 0;
  }

  function capturePublisherBox(body) {
    if (state.publisherBox) return;
    var style = window.getComputedStyle(body);
    state.publisherBox = {
      marginTop: pixels(style.marginTop), marginRight: pixels(style.marginRight),
      marginBottom: pixels(style.marginBottom), marginLeft: pixels(style.marginLeft),
      paddingTop: pixels(style.paddingTop), paddingRight: pixels(style.paddingRight),
      paddingBottom: pixels(style.paddingBottom), paddingLeft: pixels(style.paddingLeft),
      inline: {
        boxSizing: body.style.boxSizing, margin: body.style.margin, padding: body.style.padding,
        width: body.style.width, height: body.style.height, maxHeight: body.style.maxHeight,
        minHeight: body.style.minHeight, columnWidth: body.style.columnWidth,
        columnGap: body.style.columnGap, columnFill: body.style.columnFill
      }
    };
  }

  function restorePublisherBox(body) {
    var box = state.publisherBox;
    if (!box) return;
    Object.keys(box.inline).forEach(function (name) { body.style[name] = box.inline[name]; });
  }

  function hasPublisherBackgroundImage(style) {
    var image = String(style && style.backgroundImage || 'none');
    return image !== 'none' && image !== '';
  }

  function publisherHasPaint(style) {
    var image = String(style && style.backgroundImage || 'none');
    var color = String(style && style.backgroundColor || 'transparent').replace(/\s+/g, '');
    return image !== 'none' && image !== '' ||
      !/^(transparent|rgba(0,0,0,0))$/i.test(color);
  }

  /**
   * 选择原书背景的实际绘制源。
   *
   * body 绘制在 html 之上；只要 html/body 任意一边有图片或渐变，就必须把它当成
   * 原书背景保留下来，不能因为另一边只是白色纯色就误判为“没有背景图”。
   */
  function publisherBackgroundSource(rootStyle, bodyStyle) {
    if (hasPublisherBackgroundImage(bodyStyle)) return bodyStyle;
    if (hasPublisherBackgroundImage(rootStyle)) return rootStyle;
    if (publisherHasPaint(rootStyle)) return rootStyle;
    if (publisherHasPaint(bodyStyle)) return bodyStyle;
    return null;
  }

  /**
   * 合并 html/body 的背景参数：图片/尺寸/位置等取实际图片源，底色优先取该源的
   * 不透明色，再回退到 html/body 的纯色底，避免透明照片失去原书纸张底色。
   */
  function publisherBackgroundComputed(rootStyle, bodyStyle) {
    var source = publisherBackgroundSource(rootStyle, bodyStyle);
    if (!source) return null;
    var color = String(source.backgroundColor || '');
    if (!isOpaqueBackgroundColor(color)) {
      if (isOpaqueBackgroundColor(rootStyle.backgroundColor)) {
        color = rootStyle.backgroundColor;
      } else if (isOpaqueBackgroundColor(bodyStyle.backgroundColor)) {
        color = bodyStyle.backgroundColor;
      }
    }
    return {
      color: color || source.backgroundColor,
      image: source.backgroundImage,
      size: source.backgroundSize,
      position: source.backgroundPosition,
      repeat: source.backgroundRepeat,
      attachment: source.backgroundAttachment,
      origin: source.backgroundOrigin,
      clip: source.backgroundClip,
      blendMode: source.backgroundBlendMode
    };
  }

  function capturePublisherBackground(body) {
    if (state.publisherBackground) return;
    var root = document.documentElement;
    var rootStyle = window.getComputedStyle(root);
    var bodyStyle = window.getComputedStyle(body);
    var source = publisherBackgroundSource(rootStyle, bodyStyle);
    // Only an image/gradient counts as the book's own background. A plain paper
    // color should not hide the reader background the user picked.
    state.publisherHasImageBackground = hasPublisherBackgroundImage(source);
    var computed = publisherBackgroundComputed(rootStyle, bodyStyle);
    state.publisherBackground = {
      fromBody: source === bodyStyle,
      computed: computed,
      rootPriority: Array.prototype.reduce.call(root.style, function (result, name) {
        result[name] = root.style.getPropertyPriority(name); return result;
      }, {}),
      rootInline: {
        backgroundColor: root.style.backgroundColor,
        backgroundImage: root.style.backgroundImage,
        backgroundSize: root.style.backgroundSize,
        backgroundPosition: root.style.backgroundPosition,
        backgroundRepeat: root.style.backgroundRepeat,
        backgroundAttachment: root.style.backgroundAttachment,
        backgroundOrigin: root.style.backgroundOrigin,
        backgroundClip: root.style.backgroundClip,
        backgroundBlendMode: root.style.backgroundBlendMode
      },
      bodyInline: {
        backgroundColor: body.style.getPropertyValue('background-color'),
        backgroundImage: body.style.getPropertyValue('background-image'),
        position: body.style.getPropertyValue('position'),
        zIndex: body.style.getPropertyValue('z-index')
      },
      bodyPriority: {
        backgroundColor: body.style.getPropertyPriority('background-color'),
        backgroundImage: body.style.getPropertyPriority('background-image'),
        position: body.style.getPropertyPriority('position'),
        zIndex: body.style.getPropertyPriority('z-index')
      }
    };
  }

  function restoreInlineProperty(style, name, value, priority) {
    if (value) style.setProperty(name, value, priority || '');
    else style.removeProperty(name);
  }

  function publisherBackgroundLayer() {
    var layer = document.getElementById('lumi-publisher-background');
    if (layer) return layer;
    layer = document.createElementNS(
      document.documentElement.namespaceURI || 'http://www.w3.org/1999/xhtml',
      'div'
    );
    layer.id = 'lumi-publisher-background';
    layer.setAttribute('aria-hidden', 'true');
    document.documentElement.insertBefore(layer, document.body);
    return layer;
  }

  function sizePublisherBackgroundLayer(layer) {
    var backgroundHeight = !state.fixed && state.flow === 'scrolled'
      ? Math.max(state.viewportHeight, window.innerHeight || 0)
      : state.viewportHeight;
    var declarations = {
      position: 'fixed', top: '0px', right: 'auto', bottom: 'auto', left: '0px',
      width: state.viewportWidth + 'px', height: backgroundHeight + 'px',
      minWidth: '0px', minHeight: '0px', maxWidth: 'none', maxHeight: 'none',
      boxSizing: 'border-box', margin: '0px', padding: '0px', border: '0px',
      overflow: 'hidden', transform: 'none', pointerEvents: 'none', zIndex: '0'
    };
    Object.keys(declarations).forEach(function (name) {
      layer.style.setProperty(name.replace(/[A-Z]/g, function (letter) {
        return '-' + letter.toLowerCase();
      }), declarations[name], 'important');
    });
  }

  function restorePublisherBackground() {
    var saved = state.publisherBackground;
    var layer = document.getElementById('lumi-publisher-background');
    if (layer) layer.style.setProperty('display', 'none', 'important');
    if (!saved) return;
    var root = document.documentElement;
    var body = document.body;
    Object.keys(saved.rootInline).forEach(function (name) {
      var cssName = name.replace(/[A-Z]/g, function (c) { return '-' + c.toLowerCase(); });
      restoreInlineProperty(root.style, cssName, saved.rootInline[name], saved.rootPriority[cssName]);
    });
    restoreInlineProperty(body.style, 'background-color', saved.bodyInline.backgroundColor, saved.bodyPriority.backgroundColor);
    restoreInlineProperty(body.style, 'background-image', saved.bodyInline.backgroundImage, saved.bodyPriority.backgroundImage);
    restoreInlineProperty(body.style, 'position', saved.bodyInline.position, saved.bodyPriority.position);
    restoreInlineProperty(body.style, 'z-index', saved.bodyInline.zIndex, saved.bodyPriority.zIndex);
  }

  /**
   * 把书籍自带的图片/渐变背景搬进一个随视口大小、位置固定的图层。
   *
   * 分页与上下滚动都要用：分页时页面是横向排开的，直接画在 body 上只能盖住第一页；
   * 上下滚动时文档有几十屏高，`background-size: cover` 会把底图放大到整篇文档，
   * 于是看起来"底图错位/被拉伸"。
   */
  function applyPublisherBackgroundLayer() {
    var saved = state.publisherBackground;
    restorePublisherBackground();
    if (!state.preservePublisherBackground) return;
    var root = document.documentElement;
    var rootStyle = window.getComputedStyle(root);
    var bodyStyle = window.getComputedStyle(document.body);
    var source = publisherBackgroundSource(rootStyle, bodyStyle);
    var computed = publisherBackgroundComputed(rootStyle, bodyStyle) ||
      (saved && saved.computed ? saved.computed : null);
    // Solid-only book paper must not cover the reader background.
    state.publisherHasImageBackground = hasPublisherBackgroundImage(source) ||
      !!(computed && hasPublisherBackgroundImage({ backgroundImage: computed.image }));
    if (!state.publisherHasImageBackground || !computed) return;
    root.style.setProperty('background-color', 'transparent', 'important');
    root.style.setProperty('background-image', 'none', 'important');
    var layer = publisherBackgroundLayer();
    sizePublisherBackgroundLayer(layer);
    layer.style.setProperty('background-color', computed.color, 'important');
    layer.style.setProperty('background-image', computed.image, 'important');
    layer.style.setProperty('background-size', computed.size, 'important');
    layer.style.setProperty('background-position', computed.position, 'important');
    layer.style.setProperty('background-repeat', computed.repeat, 'important');
    layer.style.setProperty('background-attachment', 'scroll', 'important');
    layer.style.setProperty('background-origin', computed.origin, 'important');
    layer.style.setProperty('background-clip', computed.clip, 'important');
    layer.style.setProperty('background-blend-mode', computed.blendMode, 'important');
    layer.style.setProperty('display', 'block', 'important');
    document.body.style.setProperty('background-color', 'transparent', 'important');
    document.body.style.setProperty('background-image', 'none', 'important');
    document.body.style.setProperty('position', 'relative');
    document.body.style.setProperty('z-index', '1');
  }

  function isMediaOnlyPage() {
    return document.body.getAttribute('data-lumi-media-only') === 'true';
  }

  function readerBox() {
    if (document.body.getAttribute('data-lumi-cover') === 'true' || isMediaOnlyPage() ||
        document.body.getAttribute('data-lumi-full-window') === 'true') {
      return { top: 0, right: 0, bottom: 0, left: 0 };
    }
    var box = state.publisherBox;
    // Reflowable books use the reader's horizontal insets as their outer
    // content boundary. Publisher html/body spacing varies between books and
    // must not be added to an identical theme setting. Fixed layouts retain
    // that spacing because it belongs to their authored design coordinates.
    var publisherHorizontalInset = state.fixed ? Math.max(0,
      (box.marginLeft + box.paddingLeft + box.marginRight + box.paddingRight) / 2) : 0;
    return {
      top: box.marginTop + box.paddingTop + state.insets.top,
      right: publisherHorizontalInset + state.insets.right,
      bottom: box.marginBottom + box.paddingBottom + state.insets.bottom,
      left: publisherHorizontalInset + state.insets.left
    };
  }

  function clearPublisherRootHorizontalInset() {
    var root = document.documentElement;
    root.style.setProperty('margin-left', '0px', 'important');
    root.style.setProperty('margin-right', '0px', 'important');
    root.style.setProperty('padding-left', '0px', 'important');
    root.style.setProperty('padding-right', '0px', 'important');
  }

  // 铺满宽的图需要把「正文列之外的空间」还回去，所以把两侧与顶部留白写成变量给 CSS 用。
  function setInsetVariables(body, inset) {
    body.style.setProperty('--lumi-inset-left', inset.left + 'px');
    body.style.setProperty('--lumi-inset-right', inset.right + 'px');
    body.style.setProperty('--lumi-inset-top', inset.top + 'px');
    body.style.setProperty('--lumi-inset-bottom', inset.bottom + 'px');
  }

  // Evaluate the real cascade at the current column width. A small publisher float
  // can keep text wrapping; oversized/unknown floats retain the safe block fallback.
  function fitPublisherFloats() {
    var floats = document.body.querySelectorAll('[data-lumi-floated-media="true"]');
    var box = readerBox();
    var width = Math.max(1, state.viewportWidth - box.left - box.right);
    var height = Math.max(1, state.viewportHeight - box.top - box.bottom);
    for (var i = 0; i < floats.length; i++) floats[i].setAttribute('data-lumi-bounded-float', 'true');
    for (var j = 0; j < floats.length; j++) {
      var node = floats[j];
      var style = getComputedStyle(node);
      var rect = node.getBoundingClientRect();
      var media = node.querySelector('img,svg,video,canvas');
      var mediaHeight = media ? media.getBoundingClientRect().height : 0;
      var marginWidth = (parseFloat(style.marginLeft) || 0) + (parseFloat(style.marginRight) || 0);
      var fits = /^(left|right)$/.test(style.cssFloat) && rect.width > 0 &&
        rect.width + marginWidth <= width * 0.55 && rect.height <= height &&
        Math.max(node.scrollHeight, mediaHeight) <= height + 1;
      if (!fits) node.removeAttribute('data-lumi-bounded-float');
    }
  }

  function applyPaginationBox(body) {
    var inset = readerBox();
    var horizontalInset = Math.min(state.viewportWidth - 1, Math.max(0, inset.left + inset.right));
    clearPublisherRootHorizontalInset();
    body.style.setProperty('--lumi-page-height', state.viewportHeight + 'px');
    body.style.setProperty(
      '--lumi-content-height',
      Math.max(1, Math.round(state.viewportHeight - inset.top - inset.bottom)) + 'px'
    );
    setInsetVariables(body, inset);
    body.style.setProperty('--lumi-column-gap', horizontalInset + 'px');
    body.style.boxSizing = 'border-box';
    body.style.margin = '0px';
    body.style.padding = inset.top + 'px ' + inset.right + 'px ' + inset.bottom + 'px ' + inset.left + 'px';
    body.style.width = state.viewportWidth + 'px';
    body.style.minHeight = '0px';
    body.style.columnWidth = Math.max(1, state.viewportWidth - horizontalInset) + 'px';
    body.style.columnGap = horizontalInset + 'px';
    body.style.columnFill = 'auto';
    state.pageStep = state.viewportWidth;
  }

  function applyScrolledBox(body) {
    var inset = readerBox();
    var scrollInset = scrollContentInsets();
    inset.top += scrollInset.top;
    inset.bottom += scrollInset.bottom;
    clearPublisherRootHorizontalInset();
    setInsetVariables(body, inset);
    body.style.removeProperty('--lumi-page-height');
    body.style.removeProperty('--lumi-column-gap');
    body.style.boxSizing = 'border-box';
    body.style.margin = '0px';
    body.style.padding = inset.top + 'px ' + inset.right + 'px ' + inset.bottom + 'px ' + inset.left + 'px';
    body.style.width = '100%';
    // The fixed background layer and media-page rules provide viewport height
    // where it is needed; ordinary short chapters should keep their real height.
    body.style.minHeight = '0px';
  }

  // Keep viewport margins outside the original book subtree.
  function scrollContentInsets() {
    var height = Math.max(1, state.viewportHeight);
    var top = Math.min(height - 1, state.scrollViewportInsets.top);
    return {top: top, bottom: Math.min(height - top - 1, state.scrollViewportInsets.bottom)};
  }
  function isScrollContentPoint(y) {
    if (state.flow !== 'scrolled') return true;
    var inset = scrollContentInsets();
    return y >= inset.top && y < state.viewportHeight - inset.bottom;
  }
  var scrollHeaderPaint = new Map();
  function syncScrollViewportMasks() {
    scrollHeaderPaint.forEach(function (properties, node) {
      properties.forEach(function (property) {
        restoreInlineProperty(node.style, property[0], property[1], property[2]);
      });
    });
    scrollHeaderPaint.clear();
    var existing = document.getElementById('lumi-scroll-viewport-masks');
    if (existing) existing.remove();
    var inset = scrollContentInsets();
    if (state.flow !== 'scrolled' || (!inset.top && !inset.bottom)) return;
    document.body.style.setProperty('z-index', '1');
    document.body.style.setProperty('position', state.fixed ? 'fixed' : 'relative');
    // WebView may scroll on its compositor before JS/clip-path animations catch
    // up. Fixed copies of the PAPER cover those frames; they never track scrollY.
    // Keep the margin paper above the SVG underline layer as well as the text.
    var masks = document.createElementNS(document.documentElement.namespaceURI, 'div');
    masks.id = 'lumi-scroll-viewport-masks';
    masks.setAttribute('aria-hidden', 'true');
    masks.style.cssText = 'position:fixed!important;inset:0!important;pointer-events:none!important;z-index:2147483001!important;';
    var width = state.viewportWidth, height = state.viewportHeight;
    [inset.top ? [0, height - inset.top] : null,
      inset.bottom ? [height - inset.bottom, 0] : null].forEach(function (edges) {
      if (!edges) return;
      var strip = document.createElementNS(document.documentElement.namespaceURI, 'div');
      strip.style.cssText = 'position:fixed!important;top:0!important;left:0!important;' +
        'width:' + width + 'px!important;height:' + height + 'px!important;' +
        'margin:0!important;padding:0!important;border:0!important;box-sizing:border-box!important;' +
        'pointer-events:auto!important;clip-path:inset(' + edges[0] + 'px 0px ' + edges[1] + 'px 0px)!important;' +
        'background:' + state.scrollViewportBackgroundColor + '!important;';
      [document.documentElement, document.body].forEach(function (source) {
        var style = getComputedStyle(source);
        var paint = document.createElementNS(document.documentElement.namespaceURI, 'div');
        paint.style.cssText = 'position:absolute!important;inset:0!important;pointer-events:none!important;';
        ['background-color','background-image','background-size','background-position','background-repeat',
          'background-origin','background-clip','background-blend-mode'].forEach(function (property) {
          paint.style.setProperty(property, style.getPropertyValue(property), 'important');
        });
        strip.appendChild(paint);
      });
      ['lumi-reader-background', 'lumi-publisher-background'].forEach(function (id) {
        var source = document.getElementById(id);
        if (!source || getComputedStyle(source).display === 'none') return;
        var copy = source.cloneNode(false);
        copy.removeAttribute('id');
        copy.style.setProperty('pointer-events', 'none', 'important');
        strip.appendChild(copy);
      });
      masks.appendChild(strip);
    });
    // Keep explicitly authored top-bleed artwork above the margin paper, while
    // ordinary text/highlights stay below it. Original book nodes never move.
    if (!state.fixed) {
      document.body.querySelectorAll('[data-lumi-bleed="horizontal-top"]').forEach(function (image) {
        if (!/^(IMG|SVG)$/i.test(image.tagName || '')) return;
        var wrapper = image.closest('[data-lumi-media-wrapper="true"]');
        var node = wrapper && !wrapper.textContent.trim() ? wrapper : image;
        if (scrollHeaderPaint.has(node)) return;
        scrollHeaderPaint.set(node, ['position','z-index'].map(function (property) {
          return [property, node.style.getPropertyValue(property), node.style.getPropertyPriority(property)];
        }));
        if (getComputedStyle(node).position === 'static') node.style.setProperty('position', 'relative', 'important');
        node.style.setProperty('z-index', '2147483002', 'important');
      });
    }
    (state.fixed ? document.documentElement : document.body).appendChild(masks);
  }
  // Measure the horizontal layout before restoring the scroll surface in the same frame.
  function measureScrollNumbering() {
    if (state.fixed || isMediaOnlyPage()) return [0];
    var body = document.body, root = document.documentElement;
    var bodyStyle = body.getAttribute('style'), rootStyle = root.getAttribute('style');
    var oldOffsets = state.pageOffsets, oldPage = state.page, oldStep = state.pageStep;
    var oldHeight = state.viewportHeight;
    var starts = [0];
    try {
      clearOverflowFits();
      state.flow = 'paginated';
      var scrollInset = scrollContentInsets();
      state.viewportHeight = Math.max(1, oldHeight - scrollInset.top - scrollInset.bottom);
      state.page = 0;
      state.pageOffsets = [0];
      root.classList.remove('lumi-scrolled');
      root.classList.add('lumi-paginated');
      root.style.overflow = 'hidden';
      applyPaginationBox(body);
      fitPublisherFloats();
      fitReflowableHorizontalOverflow();
      var extent = Math.max(root.scrollWidth, body.scrollWidth, state.viewportWidth);
      state.pageOffsets = collectOccupiedPages(Math.max(0, Math.ceil((extent - 1) / state.pageStep) - 1));
      var index = textIndex(), range = document.createRange(), firstNode = 0;
      for (var page = 1; page < state.pageOffsets.length; page++) {
        var found = index.text.length;
        for (var n = firstNode; n < index.nodes.length; n++) {
          var info = index.nodes[n], length = info.node.nodeValue.length;
          if (!length) continue;
          range.setStart(info.node, length - 1); range.collapse(true);
          if (pageForRange(range) < page) continue;
          var low = 0, high = length - 1;
          while (low < high) {
            var middle = (low + high) >>> 1;
            range.setStart(info.node, middle); range.collapse(true);
            if (pageForRange(range) < page) low = middle + 1; else high = middle;
          }
          found = info.start + low;
          firstNode = n;
          break;
        }
        starts.push(found);
      }
      return starts;
    } finally {
      clearOverflowFits();
      state.flow = 'scrolled'; state.pageOffsets = oldOffsets;
      state.page = oldPage; state.pageStep = oldStep;
      state.viewportHeight = oldHeight;
      root.classList.remove('lumi-paginated'); root.classList.add('lumi-scrolled');
      if (bodyStyle === null) body.removeAttribute('style'); else body.setAttribute('style', bodyStyle);
      if (rootStyle === null) root.removeAttribute('style'); else root.setAttribute('style', rootStyle);
    }
  }

  function scrollMetrics() {
    var root = document.scrollingElement || document.documentElement;
    var fullClientHeight = Math.max(1,
      root.clientHeight || document.documentElement.clientHeight || state.viewportHeight);
    var inset = state.flow === 'scrolled' ? scrollContentInsets() : {top: 0, bottom: 0};
    var clientHeight = Math.max(1, fullClientHeight - inset.top - inset.bottom);
    // Android WebView can retain a taller layout viewport after its host is
    // resized. The root scrollHeight is then at least innerHeight even though
    // there is no content to scroll. Subtract that layout viewport floor while
    // keeping clientHeight as the visible-page size.
    var layoutHeight = Math.max(fullClientHeight, window.innerHeight || 0);
    var scrollHeight = Math.max(
      root.scrollHeight || 0,
      document.documentElement.scrollHeight || 0,
      document.body ? document.body.scrollHeight || 0 : 0,
      clientHeight
    );
    var tolerance = Math.max(2, Math.ceil(window.devicePixelRatio || 1));
    var maxScrollY = Math.max(0, scrollHeight - layoutHeight);
    var scrollY = Math.max(0, root.scrollTop || window.scrollY || 0);
    var nonScrollable = maxScrollY <= tolerance;
    return {
      root: root,
      clientHeight: clientHeight,
      layoutHeight: layoutHeight,
      scrollHeight: scrollHeight,
      maxScrollY: maxScrollY,
      scrollY: scrollY,
      tolerance: tolerance,
      nonScrollable: nonScrollable,
      pageCount: Math.max(1, Math.ceil(
        (maxScrollY + clientHeight - tolerance) / clientHeight
      ))
    };
  }

  function applyScrollability(metrics) {
    if (metrics.nonScrollable) {
      document.documentElement.style.setProperty('overflow-y', 'hidden', 'important');
    } else {
      document.documentElement.style.removeProperty('overflow-y');
    }
  }

  var overflowFitProperties = [
    'box-sizing', 'max-width', 'min-width', 'width', 'margin-left', 'margin-right',
    'overflow-wrap', 'white-space', 'height', 'max-height', 'overflow-x', 'overflow-y', 'display'
  ];

  function rememberOverflowFit(element) {
    if (element.__lumiOverflowFitOriginal) return;
    var saved = {};
    overflowFitProperties.forEach(function (name) {
      saved[name] = {
        value: element.style.getPropertyValue(name),
        priority: element.style.getPropertyPriority(name)
      };
    });
    element.__lumiOverflowFitOriginal = saved;
    element.setAttribute('data-lumi-overflow-fit', 'true');
  }

  function clearOverflowFits() {
    document.querySelectorAll('[data-lumi-overflow-fit="true"]').forEach(function (element) {
      var saved = element.__lumiOverflowFitOriginal;
      if (saved) {
        overflowFitProperties.forEach(function (name) {
          var original = saved[name] || { value: '', priority: '' };
          restoreInlineProperty(element.style, name, original.value, original.priority);
        });
      }
      try { delete element.__lumiOverflowFitOriginal; } catch (_) {
        element.__lumiOverflowFitOriginal = null;
      }
      element.removeAttribute('data-lumi-overflow-fit');
    });
  }

  function overflowFitRects(element) {
    var rects = Array.prototype.slice.call(element.getClientRects()).filter(function (rect) {
      return rect.width > 0 && rect.height > 0;
    });
    return rects.length ? rects : [element.getBoundingClientRect()];
  }

  function rectOverflowsReaderBox(rect, inset, availableWidth, tolerance) {
    if (rect.width > availableWidth + tolerance) return true;
    if (state.flow === 'scrolled') {
      return rect.left < inset.left - tolerance ||
        rect.right > state.viewportWidth - inset.right + tolerance;
    }
    var step = Math.max(1, state.pageStep || state.viewportWidth);
    var localLeft = ((rect.left % step) + step) % step;
    return localLeft < inset.left - tolerance ||
      localLeft + rect.width > state.viewportWidth - inset.right + tolerance;
  }

  function shouldFitOverflowElement(element, style) {
    if (!element || element === document.body || element.closest('[id^="lumi-"]')) return false;
    if (element.closest('[data-lumi-bleed]') || element.closest('[data-lumi-cover-container="true"]') ||
        element.closest('[data-lumi-media-only="true"]')) return false;
    if (/^(SCRIPT|STYLE|LINK|META|IMG|SVG|VIDEO|CANVAS|PICTURE|SOURCE|IFRAME|MATH|TABLE|PRE|CODE|KBD|SAMP|TBODY|THEAD|TFOOT|TR|TD|TH)$/.test(
        String(element.tagName || '').toUpperCase())) return false;
    if (style.position === 'absolute' || style.position === 'fixed') return false;
    return style.display !== 'inline' && style.display !== 'contents' &&
      style.display !== 'table-row' && style.display !== 'table-cell' && style.display !== 'none';
  }

  function shouldFitOverflowText(element) {
    var current = element;
    while (current && current !== document.body) {
      if (current.id && String(current.id).indexOf('lumi-') === 0) return false;
      if (current.hasAttribute('data-lumi-bleed') ||
          current.hasAttribute('data-lumi-cover-container') ||
          current.hasAttribute('data-lumi-media-only')) return false;
      if (/^(SCRIPT|STYLE|NOSCRIPT|PRE|CODE|KBD|SAMP|TABLE|TBODY|THEAD|TFOOT|TR|TD|TH|IMG|SVG|VIDEO|CANVAS|PICTURE|SOURCE|IFRAME|MATH)$/.test(
          String(current.tagName || '').toUpperCase())) return false;
      var style = window.getComputedStyle(current);
      if (style.display === 'none' || style.position === 'absolute' || style.position === 'fixed') return false;
      current = current.parentElement;
    }
    return true;
  }

  function overflowTextTarget(node) {
    var current = node.parentElement;
    var fallback = current;
    while (current && current !== document.body) {
      var style = window.getComputedStyle(current);
      if (style.whiteSpace === 'nowrap') return current;
      if (style.display !== 'inline' && style.display !== 'contents') return current;
      current = current.parentElement;
    }
    return current || fallback;
  }

  function textNodeOverflowsReaderBox(node, inset, availableWidth, tolerance, range) {
    range.selectNodeContents(node);
    return Array.prototype.some.call(range.getClientRects(), function (rect) {
      return rect.width > 0 && rect.height > 0 &&
        rectOverflowsReaderBox(rect, inset, availableWidth, tolerance);
    });
  }

  function fitReflowableTextOverflow(inset, availableWidth, tolerance) {
    // Live ranges are updated on every splitText/insertBefore during alignment.
    // Reuse a temporary range for each scan instead of leaving one per node.
    var range = document.createRange();
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    var node;
    while ((node = walker.nextNode())) {
      if (!node.nodeValue || !node.nodeValue.trim()) continue;
      var parent = node.parentElement;
      if (!parent || !shouldFitOverflowText(parent)) continue;
      if (!textNodeOverflowsReaderBox(node, inset, availableWidth, tolerance, range)) continue;
      var target = overflowTextTarget(node);
      if (!target || !shouldFitOverflowText(target)) continue;
      rememberOverflowFit(target);
      var style = window.getComputedStyle(target);
      target.style.setProperty('overflow-wrap', 'anywhere', 'important');
      if (style.whiteSpace === 'nowrap') {
        target.style.setProperty('white-space', 'normal', 'important');
      }
    }
  }

  // A publisher's fixed-height quotation can cut through a line when the
  // reader changes font or spacing. Only relax a box that actually cuts text.
  function clipsProseLine(element, style) {
    if (state.flow !== 'paginated' || !state.writingMode.startsWith('horizontal') ||
        !/^(hidden|clip)$/.test(style.overflowY) || !element.matches('p,div,blockquote,section,article,li') ||
        element.clientHeight < pixels(style.fontSize) || element.scrollHeight <= element.clientHeight ||
        element.closest('[hidden],[aria-hidden="true"],[data-lumi-footnote-body],figure,nav,table') ||
        element.querySelector('img,svg,video,canvas,math,table,pre') || element.getClientRects().length !== 1) return false;
    var bottom = element.getBoundingClientRect().top + element.clientTop + element.clientHeight;
    var walker = document.createTreeWalker(element, NodeFilter.SHOW_TEXT);
    var range = document.createRange();
    var node;
    while ((node = walker.nextNode())) {
      if (!node.data.trim()) continue;
      range.selectNodeContents(node);
      if (Array.prototype.some.call(range.getClientRects(), function (rect) {
        return rect.width > 0 && rect.top < bottom && rect.bottom > bottom + 1;
      })) return true;
    }
    return false;
  }

  // Chromium can treat overflow:hidden as one unbreakable column item.
  // Keep its formatting context while allowing long prose to fragment.
  function allowProsePagination(element, style, availableHeight) {
    if (style.overflowY !== 'hidden' || style.display !== 'block' ||
        !element.matches('blockquote,p,div,section,article') ||
        element.offsetHeight <= availableHeight || element.getClientRects().length !== 1 ||
        element.closest('[hidden],[aria-hidden="true"],[data-lumi-footnote-body],figure,nav,table') ||
        !element.textContent.trim()) return;
    rememberOverflowFit(element);
    element.style.setProperty('overflow', 'visible', 'important');
    element.style.setProperty('display', 'flow-root', 'important');
  }

  function fitReflowableHorizontalOverflow() {
    clearOverflowFits();
    if (state.fixed || !document.body || isMediaOnlyPage()) return;
    var inset = readerBox();
    var availableWidth = Math.max(1, state.viewportWidth - inset.left - inset.right);
    var availableHeight = state.viewportHeight - inset.top - inset.bottom;
    var tolerance = Math.max(2, Math.ceil(window.devicePixelRatio || 1));
    Array.prototype.forEach.call(document.body.querySelectorAll('*'), function (element) {
      var style = window.getComputedStyle(element);
      if (!shouldFitOverflowElement(element, style)) return;
      if (clipsProseLine(element, style)) {
        rememberOverflowFit(element);
        element.style.setProperty('height', 'auto', 'important');
        element.style.setProperty('max-height', 'none', 'important');
      }
      if (state.flow === 'paginated' && state.writingMode.startsWith('horizontal')) {
        allowProsePagination(element, style, availableHeight);
      }
      var overflows = overflowFitRects(element).some(function (rect) {
        return rectOverflowsReaderBox(rect, inset, availableWidth, tolerance);
      });
      if (!overflows) return;
      rememberOverflowFit(element);
      element.style.setProperty('box-sizing', 'border-box', 'important');
      element.style.setProperty('max-width', '100%', 'important');
      element.style.setProperty('min-width', '0px', 'important');
      element.style.setProperty('margin-left', 'auto', 'important');
      element.style.setProperty('margin-right', 'auto', 'important');
      var stillOverflows = overflowFitRects(element).some(function (rect) {
        return rect.width > availableWidth + tolerance;
      });
      if (stillOverflows) element.style.setProperty('width', '100%', 'important');
    });
    fitReflowableTextOverflow(inset, availableWidth, tolerance);
  }

  var firstTextByColumn = null;
  function collectOccupiedPages(maxPhysicalPage, firstText) {
    var range = document.createRange();
    var occupied = { 0: true };
    function mark(rect) {
      if (!rect || rect.width <= 0 || rect.height <= 0) return;
      var page = Math.floor((Math.abs(rect.left) + 0.5) / Math.max(1, state.pageStep));
      if (page >= 0 && page <= maxPhysicalPage) {
        occupied[page] = true;
        if (firstText && node && !firstText[page]) firstText[page] = node;
      }
    }
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
    var node;
    while ((node = walker.nextNode())) {
      if (!node.nodeValue || !node.nodeValue.trim()) continue;
      var parent = node.parentElement;
      if (!parent || /^(script|style|noscript)$/i.test(parent.tagName)) continue;
      range.selectNodeContents(node);
      Array.prototype.forEach.call(range.getClientRects(), mark);
    }
    document.querySelectorAll('img,svg,video,canvas,math,table,pre,hr').forEach(function (element) {
      Array.prototype.forEach.call(element.getClientRects(), mark);
    });
    return Object.keys(occupied).map(Number).sort(function (a, b) { return a - b; });
  }

  function paginate(restoreProgression, insetAnchor) {
    if (state.paginating) return;
    state.fixed = document.body.getAttribute('data-lumi-layout') === 'pre_paginated';
    if (state.fixed && state.nativeViewport &&
        (state.nativeViewport.width < 2 || state.nativeViewport.height < 2)) return;
    if (state.ready && state.flow === 'scrolled' && !state.fixed && !insetAnchor && !state.pendingLocator) {
      state.pendingLocator = currentLocator();
    }
    clearTimeout(resizeTimer);
    state.layoutRevision += 1;
    firstTextByColumn = null;
    pagedTextIndex = null;
    state.stableLayoutRevision = -1;
    state.paginating = true;
    // A page animation owns geometry from before this layout. Clear it before
    // moving to the new page, even if its destination has the same page index.
    touchPaging = false;
    clearPageStage();
    groupLongLineBreakRuns();
    var paginateStarted = traceNow();
    var body = document.body;
    var hadReaderLineSpacing = readerSpacingSplits.length > 0 || readerLineSpacing.length > 0;
    clearReaderLineSpacing();
    clearOverflowFits();
    applyPendingRuleStyles();
    // Insets cannot change footnote references or bodies. Keep document setup
    // out of the live margin path, especially for chapters with many notes.
    if (!insetAnchor) {
      markFootnoteMarkers();
      resolveFootnoteBodies();
    }
    capturePublisherBox(body);
    capturePublisherBackground(body);
    restorePublisherBox(body);
    restorePublisherBackground();
    body.style.transform = '';
    body.style.marginLeft = '';
    window.scrollTo(0, 0);
    state.viewportWidth = viewportWidth();
    state.viewportHeight = viewportHeight();
    if (state.viewportWidth < 2) {
      state.paginating = false;
      requestAnimationFrame(function () { paginate(restoreProgression); });
      return;
    }
    updateReadingAxis();
    state.fixed = body.getAttribute('data-lumi-layout') === 'pre_paginated';
    // 固定版式保留出版方设计坐标，由 fixed 分支统一缩放。flow 仍保留用户选择；
    // 只有文档实际被识别为单媒体页时，触摸层才会把跨页手势解释为切换 spine 项。
    document.documentElement.classList.toggle('lumi-paginated', !state.fixed && state.flow === 'paginated');
    document.documentElement.classList.toggle('lumi-scrolled', !state.fixed && state.flow === 'scrolled');
    document.documentElement.classList.toggle('lumi-fixed-layout', state.fixed);
    if (isMediaOnlyPage()) {
      var svgMedia = body.querySelector('[data-lumi-cover-media="true"]');
      if (!svgMedia) svgMedia = body.querySelector('svg');
      if (!state.fixed && svgMedia) {
        var scrollingImage = state.flow === 'scrolled';
        var mediaWrapper = svgMedia.parentElement;
        while (mediaWrapper && mediaWrapper !== body) {
          mediaWrapper.style.setProperty('position', 'static', 'important');
          mediaWrapper.style.setProperty('width', '100%', 'important');
          mediaWrapper.style.setProperty('height', scrollingImage ? 'auto' : '100%', 'important');
          mediaWrapper.style.setProperty('overflow', 'visible', 'important');
          mediaWrapper.style.setProperty('transform', 'none', 'important');
          mediaWrapper = mediaWrapper.parentElement;
        }
        svgMedia.style.setProperty('object-fit', state.imagePageCrop && !scrollingImage
          ? 'cover' : 'contain', 'important');
        svgMedia.style.setProperty('object-position', 'center center', 'important');
        svgMedia.style.setProperty('position', scrollingImage ? 'static' : 'absolute', 'important');
        svgMedia.style.setProperty('width', '100%', 'important');
        svgMedia.style.setProperty('height', scrollingImage ? 'auto' : '100%', 'important');
        svgMedia.style.setProperty('transform', 'none', 'important');
      }
      if (svgMedia && svgMedia.tagName.toLowerCase() === 'svg') {
        var onlyImage = svgMedia.querySelectorAll('image').length === 1 &&
          !svgMedia.querySelector('text, foreignObject, path, rect, circle, ellipse, polygon, polyline, line');
        var innerImage = onlyImage ? svgMedia.querySelector('image') : null;
        if (innerImage && !svgMedia.hasAttribute('viewBox')) {
          var imageWidth = parseFloat(innerImage.getAttribute('width'));
          var imageHeight = parseFloat(innerImage.getAttribute('height'));
          if (imageWidth > 0 && imageHeight > 0 &&
              !/%/.test(innerImage.getAttribute('width') + innerImage.getAttribute('height'))) {
            svgMedia.setAttribute('viewBox', '0 0 ' + imageWidth + ' ' + imageHeight);
          }
        }
        var aspect = state.imagePageCrop && !state.fixed && state.flow !== 'scrolled'
          ? 'xMidYMid slice' : 'xMidYMid meet';
        svgMedia.setAttribute('preserveAspectRatio', aspect);
        svgMedia.querySelectorAll('image').forEach(function (image) {
          image.setAttribute('preserveAspectRatio', aspect);
        });
      }
    }
    if (state.fixed) {
      if (state.flow === 'scrolled') applyPublisherBackgroundLayer();
      var viewport = document.querySelector('meta[name="viewport"]');
      var content = viewport ? viewport.getAttribute('content') || '' : '';
      var widthMatch = content.match(/(?:^|,)\s*width\s*=\s*([0-9.]+)/i);
      var heightMatch = content.match(/(?:^|,)\s*height\s*=\s*([0-9.]+)/i);
      var svg = document.querySelector('svg[viewBox]');
      var viewBox = svg ? (svg.getAttribute('viewBox') || '').trim().split(/\s+/).map(Number) : [];
      var designWidth = widthMatch ? parseFloat(widthMatch[1]) : (viewBox.length === 4 ? viewBox[2] : body.scrollWidth);
      var designHeight = heightMatch ? parseFloat(heightMatch[1]) : (viewBox.length === 4 ? viewBox[3] : body.scrollHeight);
      if (!state.fixedDesignSize) {
        state.fixedDesignSize = { width: Math.max(1, designWidth), height: Math.max(1, designHeight) };
      }
      designWidth = state.fixedDesignSize.width;
      designHeight = state.fixedDesignSize.height;
      if (isMediaOnlyPage() && svgMedia) {
        var wrapper = svgMedia.parentElement;
        while (wrapper && wrapper !== body) {
          wrapper.style.setProperty('position', 'static', 'important');
          wrapper.style.setProperty('width', '100%', 'important');
          wrapper.style.setProperty('height', '100%', 'important');
          wrapper.style.setProperty('overflow', 'visible', 'important');
          wrapper.style.setProperty('transform', 'none', 'important');
          wrapper = wrapper.parentElement;
        }
        svgMedia.style.setProperty('position', 'static', 'important');
        svgMedia.style.setProperty('width', '100%', 'important');
        svgMedia.style.setProperty('height', '100%', 'important');
        svgMedia.style.setProperty('max-width', 'none', 'important');
        svgMedia.style.setProperty('max-height', 'none', 'important');
        svgMedia.style.setProperty('object-fit', 'contain', 'important');
        svgMedia.style.setProperty('object-position', 'center center', 'important');
        svgMedia.style.setProperty('transform', 'none', 'important');
      }
      // 固定排版书籍也要尊重阅读器的页边距设置：先把整页缩放塞进“视口减去 insets”的盒子，
      // 再按 insets 偏移。整页图页（封面/插图页）的 insets 为 0，仍然满屏。
      var fixedInset = readerBox();
      if (state.flow === 'scrolled') {
        var scrollInset = scrollContentInsets();
        fixedInset.top += scrollInset.top;
        fixedInset.bottom += scrollInset.bottom;
      }
      var availableWidth = Math.max(1, state.viewportWidth - fixedInset.left - fixedInset.right);
      var availableHeight = Math.max(1, state.viewportHeight - fixedInset.top - fixedInset.bottom);
      // 「整页图裁切填满」开启时按较大的比例缩放（铺满屏幕、裁掉溢出），否则等比塞进盒子。
      var cropping = state.imagePageCrop && isMediaOnlyPage();
      var widthRatio = availableWidth / Math.max(1, designWidth);
      var heightRatio = availableHeight / Math.max(1, designHeight);
      var scale = cropping ? Math.max(widthRatio, heightRatio) : Math.min(widthRatio, heightRatio);
      var offsetX = (availableWidth - designWidth * scale) / 2;
      var offsetY = (availableHeight - designHeight * scale) / 2;
      // 裁切时居中偏移为负（页面比视口大），必须原样保留，否则被钳成 0 后只裁右下角。
      // Keep the publisher page on whole CSS pixels. A fractional fixed
      // translation is rasterized differently from selection handles in WebView
      // and makes selected text appear to jump by a couple of physical pixels.
      var fixedLeft = Math.round(fixedInset.left + (cropping ? offsetX : Math.max(0, offsetX)));
      var fixedTop = Math.round(fixedInset.top + (cropping ? offsetY : Math.max(0, offsetY)));
      // transform 只改变视觉尺寸，不改变布局盒。使用 margin 会把未缩放的 860x1146
      // 设计盒继续计入根页面滚动范围。固定定位并锁住根节点，避免内部滚动。
      document.documentElement.style.setProperty('overflow', 'hidden', 'important');
      document.documentElement.style.setProperty('overscroll-behavior', 'none', 'important');
      body.style.setProperty('box-sizing', 'border-box', 'important');
      body.style.setProperty('position', 'fixed', 'important');
      body.style.setProperty('left', fixedLeft + 'px', 'important');
      body.style.setProperty('top', fixedTop + 'px', 'important');
      body.style.setProperty('margin', '0px', 'important');
      body.style.setProperty('width', designWidth + 'px', 'important');
      body.style.setProperty('height', designHeight + 'px', 'important');
      body.style.setProperty('max-width', 'none', 'important');
      body.style.setProperty('max-height', 'none', 'important');
      body.style.setProperty('overflow', 'hidden', 'important');
      body.style.setProperty('transform-origin', 'top left', 'important');
      body.style.setProperty('transform', 'scale(' + scale + ')', 'important');
      window.scrollTo(0, 0);
      state.pageOffsets = [0];
      state.total = 1;
      state.page = 0;
    } else if (state.flow === 'scrolled') {
      document.documentElement.style.removeProperty('overflow');
      document.documentElement.style.removeProperty('overflow-x');
      document.documentElement.style.removeProperty('overflow-y');
      // 上下滚动时原书底图不能直接铺在整篇文档上：带 cover 的底图会被放大到"整本书高度"，
      // 滚动起来就错位/变形。和分页模式一样搬进随视口大小的固定层，每屏都能看到完整底图。
      applyPublisherBackgroundLayer();
      state.numberingStarts = state.typographyPreview ? null : measureScrollNumbering();
      applyScrolledBox(body);
      body.style.height = 'auto';
      body.style.maxHeight = 'none';
      body.style.transform = '';
      body.style.columnWidth = 'auto';
      body.style.columnGap = 'normal';
      fitReflowableHorizontalOverflow();
      adjustReaderPunctuationLines();
      var metrics = scrollMetrics();
      applyScrollability(metrics);
      state.pageOffsets = [0];
      state.total = metrics.pageCount;
      moveToPage(typeof restoreProgression === 'number'
        ? Math.floor(restoreProgression * state.total + 0.000001) : state.page, false);
    } else {
      document.documentElement.style.overflow = 'hidden';
      applyPublisherBackgroundLayer();
      applyPaginationBox(body);
      fitPublisherFloats();
      fitReflowableHorizontalOverflow();
      adjustReaderPunctuationLines();
      var extent = Math.max(document.documentElement.scrollWidth, body.scrollWidth, state.viewportWidth);
      var physicalTotal = Math.max(1, Math.ceil((extent - 1) / state.pageStep));
      firstTextByColumn = [];
      state.pageOffsets = collectOccupiedPages(physicalTotal - 1, firstTextByColumn);
      state.total = Math.max(1, state.pageOffsets.length);
      // Per-line measurement and wrapping is expensive on long chapters. It
      // doesn't change column breaks, so defer it until the slider settles.
      if (!state.typographyPreview) adjustReaderPageBottom();
      var target = typeof restoreProgression === 'number'
        ? pageFromProgression(restoreProgression, state.total, state.restoreProgressionInclusive)
        : state.page;
      moveToPage(target, false);
    }
    var hasReaderLineSpacing = readerSpacingSplits.length > 0 || readerLineSpacing.length > 0;
    if (hadReaderLineSpacing || hasReaderLineSpacing) locatorFrameCache = null;
    if (insetAnchor && state.flow === 'scrolled' && !state.fixed) {
      var liveRange = !hadReaderLineSpacing && !hasReaderLineSpacing && insetAnchor.range &&
        document.body.contains(insetAnchor.range.startContainer) ? insetAnchor.range : null;
      applyLocator(insetAnchor.locator, false, liveRange);
    } else if (insetAnchor) {
      if ((hadReaderLineSpacing || hasReaderLineSpacing) && insetAnchor.locator &&
          typeof insetAnchor.locator.textPosition === 'number') {
        var position = insetAnchor.locator.textPosition;
        var restored = rangeAtOffsets(textIndex(), position, position);
        if (restored) moveToPage(pageForRange(restored), false);
        else state.pendingLocator = insetAnchor.locator;
      } else if (insetAnchor.range && document.body.contains(insetAnchor.range.startContainer)) {
        moveToPage(pageForRange(insetAnchor.range), false);
      } else if (insetAnchor.locator) {
        state.pendingLocator = insetAnchor.locator;
      }
    }
    // 早于分页到达的恢复锚点在这里生效：ready 载荷带回的才是最终页。
    applyPendingLocator();
    // 视口尺寸在分页时才最终确定，这里同步一次阅读器背景层（用户自设的背景图/底色）。
    applyReaderPaperBackground(state.readerBackgroundActive);
    applyReaderPageBackgroundLayer(state.readerBackgroundActive);
    syncScrollViewportMasks();
    body.style.visibility = 'visible';
    // 分页完成后整页容器的尺寸才确定，这时再压制覆盖整页的纯色"纸张"背景。
    neutralizeSolidPagePaint();
    state.ready = true;
    state.paginating = false;
    rebuildHighlightLayer();
    fulfillPreparedPageRequest();
    loadTiming.paginations += 1;
    loadTiming.paginateMs = traceNow() - paginateStarted;
    loadTiming.pages = state.total;
    if (!loadTiming.firstReady) loadTiming.firstReady = traceNow();
    post('ready', withLoadTiming(currentPagePayload()));
    publishStableLayout();
    if (location.hash && !state.initialFragmentApplied) {
      state.initialFragmentApplied = true;
      requestAnimationFrame(function () { window.LumiReader.goToFragment(location.hash); });
    }
  }

  // Measure layout boxes. CSS transforms and page translations can keep
  // changing paint coordinates even when pagination has already settled.
  function publishStableLayout() {
    var revision = state.layoutRevision;
    var generation = state.configurationGeneration;
    function geometry() {
      var values = [viewportWidth(), viewportHeight()];
      [document.body].concat(Array.prototype.slice.call(document.body.querySelectorAll('img,svg,video')))
        .forEach(function (element) {
          values.push(element.offsetLeft || 0, element.offsetTop || 0,
            element.offsetWidth || element.clientWidth, element.offsetHeight || element.clientHeight);
        });
      return values;
    }
    var previous = geometry();
    var unchanged = 0;
    var frames = 0;
    function check() {
      if (revision !== state.layoutRevision || generation !== state.configurationGeneration || state.paginating) return;
      frames += 1;
      var current = geometry();
      var same = previous.length === current.length && current.every(function (value, index) {
        return Math.abs(value - previous[index]) <= 1;
      });
      unchanged = same ? unchanged + 1 : 0;
      previous = current;
      if (unchanged < 2 || !state.mediaSettled) { requestAnimationFrame(check); return; }
      state.stableLayoutRevision = revision;
      loadTiming.stableFrames = frames;
      post('layoutStable', withLoadTiming(currentPagePayload()));
      fulfillPreparedPageRequest();
    }
    requestAnimationFrame(check);
  }

"""

    private const val READER_SCRIPT_PART_2 = """
  function isBionicCjkCharacter(character) {
    var codePoint = character.codePointAt(0);
    return (codePoint >= 0x3400 && codePoint <= 0x4DBF) ||
      (codePoint >= 0x4E00 && codePoint <= 0x9FFF) ||
      (codePoint >= 0xF900 && codePoint <= 0xFAFF) ||
      (codePoint >= 0x20000 && codePoint <= 0x2FA1F) ||
      (codePoint >= 0x3040 && codePoint <= 0x30FF) ||
      (codePoint >= 0x31F0 && codePoint <= 0x31FF) ||
      (codePoint >= 0xFF66 && codePoint <= 0xFF9D) ||
      (codePoint >= 0x1100 && codePoint <= 0x11FF) ||
      (codePoint >= 0x3130 && codePoint <= 0x318F) ||
      (codePoint >= 0xA960 && codePoint <= 0xA97F) ||
      (codePoint >= 0xAC00 && codePoint <= 0xD7AF) ||
      (codePoint >= 0xD7B0 && codePoint <= 0xD7FF);
  }

  function isBionicWordCharacter(character) {
    if (isBionicCjkCharacter(character)) return false;
    if (/[A-Za-z0-9]/.test(character)) return true;
    return character.toLocaleUpperCase() !== character.toLocaleLowerCase();
  }

  var bionicCjkSegmenters = {};

  function bionicCjkLocale(value) {
    if (/[\u3040-\u30ff\u31f0-\u31ff]/.test(value)) return 'ja';
    if (/[\u1100-\u11ff\u3130-\u318f\ua960-\ua97f\uac00-\ud7ff]/.test(value)) return 'ko';
    return 'zh';
  }

  function splitBionicCjkUnits(value) {
    var rawUnits = [];
    var locale = bionicCjkLocale(value);
    try {
      if (typeof Intl !== 'undefined' && typeof Intl.Segmenter === 'function') {
        if (!bionicCjkSegmenters[locale]) {
          bionicCjkSegmenters[locale] = new Intl.Segmenter(locale, { granularity: 'word' });
        }
        Array.from(bionicCjkSegmenters[locale].segment(value)).forEach(function (part) {
          if (part.segment && Array.from(part.segment).some(isBionicCjkCharacter)) rawUnits.push(part.segment);
        });
      }
    } catch (_) { rawUnits = []; }

    // Older WebViews have no Intl.Segmenter. Character units still become 2/3-character
    // gaze chunks below, so the fallback never returns to alternating every character.
    if (!rawUnits.length) rawUnits = Array.from(value);

    var units = [];
    rawUnits.forEach(function (unit) {
      var characters = Array.from(unit);
      if (characters.length <= 4) {
        units.push(unit);
        return;
      }
      for (var index = 0; index < characters.length; index += 3) {
        units.push(characters.slice(index, index + 3).join(''));
      }
    });
    return units;
  }

  function applyBionicReading(enabled) {
    enabled = enabled === true;
    if (!document.body || state.bionicReading === enabled) return;
    state.bionicReading = enabled;

    if (!enabled) {
      document.querySelectorAll('span[data-lumi-bionic-source]').forEach(function (span) {
        if (span.parentNode && span.__lumiSourceNode) {
          span.parentNode.replaceChild(span.__lumiSourceNode, span);
        }
      });
      return;
    }

    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
    var textNodes = [];
    var current = null;
    while ((current = walker.nextNode())) {
      var parent = current.parentElement;
      if (!parent || !current.nodeValue || !current.nodeValue.trim()) continue;
      if (parent.closest('script,style,noscript,textarea,pre,code,svg,math,[data-lumi-bionic]')) continue;
      textNodes.push(current);
    }

    textNodes.forEach(function (textNode) {
      if (!textNode.parentNode) return;
      var characters = Array.from(textNode.nodeValue || '');
      var fragment = document.createDocumentFragment();
      var plainText = '';
      var hasFixation = false;

      function flushPlainText() {
        if (!plainText) return;
        fragment.appendChild(document.createTextNode(plainText));
        plainText = '';
      }

      function appendFixation(value) {
        if (!value) return;
        flushPlainText();
        var span = document.createElement('span');
        span.setAttribute('data-lumi-bionic', '1');
        span.style.setProperty('font-weight', '700', 'important');
        span.textContent = value;
        fragment.appendChild(span);
        hasFixation = true;
      }

      function appendBionicCjkRun(value) {
        var units = splitBionicCjkUnits(value);
        var unitIndex = 0;
        var fixation = true;
        while (unitIndex < units.length) {
          var targetLength = fixation ? 2 : 3;
          var chunk = '';
          var characterCount = 0;
          while (unitIndex < units.length && characterCount < targetLength) {
            var unit = units[unitIndex++];
            chunk += unit;
            characterCount += Array.from(unit).length;
          }
          if (fixation) appendFixation(chunk);
          else plainText += chunk;
          fixation = !fixation;
        }
      }

      var index = 0;
      while (index < characters.length) {
        if (isBionicCjkCharacter(characters[index])) {
          var cjkEnd = index + 1;
          while (cjkEnd < characters.length && isBionicCjkCharacter(characters[cjkEnd])) cjkEnd++;
          appendBionicCjkRun(characters.slice(index, cjkEnd).join(''));
          index = cjkEnd;
          continue;
        }

        if (isBionicWordCharacter(characters[index])) {
          var wordEnd = index + 1;
          while (wordEnd < characters.length && isBionicWordCharacter(characters[wordEnd])) wordEnd++;
          var fixationEnd = index + Math.ceil((wordEnd - index) / 2);
          appendFixation(characters.slice(index, fixationEnd).join(''));
          plainText += characters.slice(fixationEnd, wordEnd).join('');
          index = wordEnd;
          continue;
        }

        plainText += characters[index];
        index++;
      }

      flushPlainText();
      if (hasFixation) {
        var wrapper = document.createElement('span');
        wrapper.setAttribute('data-lumi-bionic-source', '1');
        wrapper.__lumiSourceNode = textNode;
        wrapper.appendChild(fragment);
        textNode.parentNode.replaceChild(wrapper, textNode);
      }
    });
  }

  function convertChineseText(value, mapping) {
    if (!mapping || !value) return value || '';
    return Array.from(value).map(function (character) {
      return mapping[character] || character;
    }).join('');
  }

  function normalizeQuoteCharacters(value) {
    return convertChineseText(convertChineseText(String(value || ''), state.chineseMap),
      state.halfPunctuationMap);
  }

  function readerCharacterMap(source, target) {
    if (!source || !target) return null;
    source = Array.from(source);
    target = Array.from(target);
    var map = Object.create(null);
    for (var index = 0; index < Math.min(source.length, target.length); index++) {
      map[source[index]] = target[index];
    }
    return map;
  }

  function applyReaderTextConversion(config) {
    var width = document.body.getAttribute('data-lumi-layout') === 'pre_paginated' ?
      'default' : config.punctuationWidth;
    var key = [config.chineseMode, width, config.bionicReading === true].join('|');
    if (state.textConversionKey === key) return;
    state.textConversionKey = key;
    // Bionic reading replaces text nodes. Remove the rule wrappers before changing
    // that structure, then rebuild them from the saved locators during pagination.
    clearRuleInlineStyles();
    ruleStylesDirty = true;
    // Restore the original text nodes before changing width or script under bionic spans.
    applyBionicReading(false);
    var chineseMap = config.chineseMode === 'simplified' || config.chineseMode === 'traditional' ?
      readerCharacterMap(config.chineseSource, config.chineseTarget) : null;
    var halfMap = readerCharacterMap(config.fullPunctuation, config.halfPunctuation);
    var punctuationMap = width === 'half' ? halfMap : (width === 'full' ?
      readerCharacterMap(config.halfPunctuation, config.fullPunctuation) : null);
    state.chineseMap = chineseMap;
    state.halfPunctuationMap = halfMap;

    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
    var textNodes = [];
    var current = null;
    while ((current = walker.nextNode())) {
      var parent = current.parentElement;
      if (!parent || !current.nodeValue) continue;
      if (parent.closest('script,style,noscript,textarea,pre,code,svg,math,' +
          '#lumi-page-stage,#lumi-footnote-popover')) continue;
      textNodes.push(current);
    }
    textNodes.forEach(function (textNode) {
      if (typeof textNode.__lumiOriginalText !== 'string') {
        textNode.__lumiOriginalText = textNode.nodeValue || '';
      }
      var converted = convertChineseText(textNode.__lumiOriginalText, chineseMap);
      converted = convertChineseText(converted, punctuationMap);
      if (converted !== textNode.nodeValue) textNode.nodeValue = converted;
    });
    applyBionicReading(config.bionicReading === true);
  }

  function readerFontWeightDescriptor(value) {
    var descriptor = String(value || '400');
    return /^\d+(?:\.\d+)?(?: \d+(?:\.\d+)?)?$/.test(descriptor) ? descriptor : '400';
  }

  function primaryFontFamily(value) {
    var match = /^\s*(?:"([^"]*)"|'([^']*)'|([^,]+))/.exec(value);
    return match ? (match[1] || match[2] || match[3] || '').trim().toLowerCase() : '';
  }

  function publisherWeightFamilies() {
    var families = new Set();
    if (document.fonts) document.fonts.forEach(function (face) {
      if (face.status !== 'error' && readerFontWeightDescriptor(face.weight).includes(' ')) {
        families.add(primaryFontFamily(face.family));
      }
    });
    return families;
  }

  function applyReaderOverrides(config) {
    var existing = document.getElementById('lumi-reader-overrides');
    var family = config.fontFamily ? String(config.fontFamily) : '';
    var fontUrl = config.fontUrl ? String(config.fontUrl) : '';
    var fallbackKey = JSON.stringify([family, config.fontSystemSerifFallback === true, !!fontUrl]);
    if (fallbackKey !== ruleFallbackKey) {
      ruleFallbackKey = fallbackKey;
      ruleStylesDirty = true;
    }
    var bodyFontWeight = Math.max(100, Math.min(900, Number(config.bodyFontWeight) || 400));
    var textAlignment = String(config.textAlignment || '');
    // 原排版的「自然对齐」保留书籍 CSS（包括标题居中、段落继承和署名右对齐）。
    // 只有用户明确选择的对齐方式才覆盖原书；恢复自然对齐时也要移除旧覆盖。
    if (!/^(left|center|right|justify)$/.test(textAlignment)) textAlignment = '';
    var legacyAlignment = state.fixed || getComputedStyle(document.body).writingMode.indexOf('horizontal') !== 0;
    setReaderAlignment(legacyAlignment ? '' : textAlignment);
    var letterSpacingDp = Number(config.letterSpacingDp);
    var hasLetterSpacing = Number.isFinite(letterSpacingDp);
    var lineHeight = Number(config.lineHeight);
    var hasLineHeight = config.lineHeight != null && Number.isFinite(lineHeight);
    // Foreign-language mode: every line gets a fixed band below it for glosses.
    var glossBandPx = Number(config.glossBandPx);
    var hasGlossBand = Number.isFinite(glossBandPx) && glossBandPx > 0;
    state.glossBandPx = hasGlossBand ? Math.min(80, glossBandPx) : 0;
    state.pageBottomAligned = config.pageBottomAligned === true;
    var paragraphSpacingDp = Number(config.paragraphSpacingDp);
    var hasParagraphSpacing = config.paragraphSpacingDp != null && Number.isFinite(paragraphSpacingDp) &&
      !state.fixed && !isMediaOnlyPage();
    setReaderParagraphSpacing(hasParagraphSpacing);
    var firstLineIndent = Number(config.firstLineIndent);
    var hasFirstLineIndent = config.firstLineIndent != null && Number.isFinite(firstLineIndent);
    var fontWeightDescriptor = readerFontWeightDescriptor(config.fontWeightDescriptor);
    var variableOverride = fontUrl && fontWeightDescriptor.includes(' ');
    var publisherVariable = !family && bodyFontWeight !== 400 ? publisherWeightFamilies() : new Set();
    var hasOutline = bodyFontWeight > 400 && !variableOverride;
    if (!family && !textAlignment && !hasOutline && !publisherVariable.size && !hasLetterSpacing &&
        !hasLineHeight && !hasGlossBand && !hasParagraphSpacing && !hasFirstLineIndent) {
      if (existing) existing.remove();
      updatePublisherWeightTargets(publisherVariable);
      return;
    }
    var style = existing || document.createElement('style');
    style.id = 'lumi-reader-overrides';
    var rules = '';
    // Only a face with a wght axis may declare a weight range.
    if (fontUrl) {
      rules += '@font-face{font-family:"Lumi Reader Override";src:url(' + JSON.stringify(fontUrl) + ');font-style:normal;font-weight:' + fontWeightDescriptor + ';font-display:swap;}';
    }
    if (config.fontItalicUrl) {
      rules += '@font-face{font-family:"Lumi Reader Override";src:url(' + JSON.stringify(String(config.fontItalicUrl)) + ');font-style:italic;font-weight:' + fontWeightDescriptor + ';font-display:swap;}';
    }
    var textSelector = 'body,p,div,section,article,aside,header,footer,nav,h1,h2,h3,h4,h5,h6,' +
      'span,a,li,dt,dd,td,th,blockquote,figcaption,label';
    if (family) {
      var fontStack = config.fontSystemSerifFallback
        ? (fontUrl ? JSON.stringify(family) + ', serif' : 'serif')
        : JSON.stringify(family);
      rules += textSelector + '{font-family:' + fontStack + ' !important;}';
    }
    if (hasLetterSpacing) {
      letterSpacingDp = Math.max(-8, Math.min(16, letterSpacingDp));
      var tracking = letterSpacingDp.toFixed(3) + 'px';
      if (letterSpacingDp < 0) tracking = 'max(' + tracking + ', ${MIN_READER_LETTER_SPACING_EM}em)';
      rules += textSelector + '{letter-spacing:' + tracking + ' !important;}';
    }
    if (hasGlossBand) {
      var glossLineHeight = hasLineHeight ? Math.max(0.5, Math.min(2.5, lineHeight)) : 1.5;
      rules += textSelector + '{line-height:calc(' + glossLineHeight.toFixed(3) + 'em + ' +
        Math.min(80, glossBandPx).toFixed(2) + 'px) !important;}';
    } else if (hasLineHeight) {
      lineHeight = Math.max(0.5, Math.min(2.5, lineHeight));
      rules += textSelector + '{line-height:' + lineHeight.toFixed(3) + ' !important;}';
    }
    if (hasParagraphSpacing) {
      paragraphSpacingDp = Math.max(0, Math.min(30, paragraphSpacingDp));
      rules += 'body{--lumi-paragraph-gap:' + paragraphSpacingDp.toFixed(3) + 'px !important;}';
    }
    if (hasFirstLineIndent) {
      firstLineIndent = Math.max(0, Math.min(4, firstLineIndent));
      rules += 'p{text-indent:' + firstLineIndent.toFixed(3) + 'em !important;}';
    }
    if (variableOverride && bodyFontWeight !== 400) {
      rules += textSelector + '{font-weight:' + bodyFontWeight + ' !important;}';
    }
    if (hasOutline) {
      // Synthetic font-weight switches to a single bold face. Stroke adds ink without changing advances.
      var outline = ((bodyFontWeight - 400) / 500 * 0.055).toFixed(5);
      rules += textSelector + '{-webkit-text-stroke:' + outline + 'em currentColor !important;}';
      rules += 'body [data-lumi-rule-font]{-webkit-text-stroke-width:0 !important;}';
    }
    if (publisherVariable.size) {
      // Set the axis directly so static descendants retain their inherited CSS font-weight.
      rules += '[data-lumi-publisher-vf]{font-variation-settings:"wght" ' + bodyFontWeight + ' !important;' +
        (hasOutline ? '-webkit-text-stroke-width:0 !important;' : '') + '}';
      rules += 'body [data-lumi-rule-font],body [data-lumi-bionic]{font-variation-settings:normal !important;}';
    if (legacyAlignment && textAlignment) rules += textSelector + '{text-align:' + textAlignment + ' !important;}';
    }
    if (style.textContent !== rules) style.textContent = rules;
    if (!existing) document.head.appendChild(style);
    updatePublisherWeightTargets(publisherVariable);
  }

  function updatePublisherWeightTargets(families) {
    var marker = 'data-lumi-publisher-vf';
    if (!families.size) {
      document.querySelectorAll('[' + marker + ']').forEach(function (element) { element.removeAttribute(marker); });
      return;
    }
    var changes = [];
    document.querySelectorAll('body, body *').forEach(function (element) {
      if (element.namespaceURI !== 'http://www.w3.org/1999/xhtml') return;
      var variable = families.has(primaryFontFamily(getComputedStyle(element).fontFamily));
      if (element.hasAttribute(marker) !== variable) changes.push([element, variable]);
    });
    changes.forEach(function (change) { change[0].toggleAttribute(marker, change[1]); });
  }

  /**
   * Auto text color only applies where the reader background is visible.
   * Both automatic and explicit reader colors replace dark neutral text only;
   * publisher accent colors survive every theme, including custom backgrounds.
   */
  var overriddenTextColors = new Map();

  function restoreReaderTextColors() {
    overriddenTextColors.forEach(function (saved, element) {
      restoreInlineProperty(element.style, 'color', saved.value, saved.priority);
    });
    overriddenTextColors.clear();
    var existing = document.getElementById('lumi-reader-auto-text');
    if (existing) existing.remove();
  }

  function applyReaderAutoTextColor(config, readerBackgroundActive) {
    var color = config && config.autoTextColor ? String(config.autoTextColor) : '';
    var explicit = config && config.textColor ? String(config.textColor) : '';
    if (!explicit && (!readerBackgroundActive || !color)) return;
    // Read every publisher color before changing any ancestor's inheritance.
    // Pin colored descendants to their original computed color so mixed text,
    // nested emphasis, inline !important and stylesheet colors all survive.
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null);
    var elements = new Set();
    var node;
    while ((node = walker.nextNode())) {
      var parent = node.parentElement;
      if (!parent || !node.nodeValue || !node.nodeValue.trim() ||
          parent.closest('script,style,noscript,svg,math,#lumi-page-stage,#lumi-footnote-popover')) continue;
      elements.add(parent);
    }
    var replacements = [];
    var publisherPaperCache = new Map();
    elements.forEach(function (element) {
      var publisherColor = getComputedStyle(element).color;
      var match = String(publisherColor || '').match(/rgba?\(([^)]+)\)/i);
      if (!match) return;
      var channels = match[1].split(',').map(function (value) { return Number(value.trim()); });
      if (channels.length < 3 || channels.some(function (value) { return !Number.isFinite(value); })) return;
      var maximum = Math.max.apply(null, channels.slice(0, 3));
      var spread = maximum - Math.min.apply(null, channels.slice(0, 3));
      var luminance = channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
      var darkNeutral = spread <= 16 && spread <= maximum * 0.15 && luminance < 150 &&
        (channels.length < 4 || channels[3] > 0);
      // An image/gradient supplies its own paper and contrast, even when it is
      // painted on a chapter container rather than on html/body.
      var publisherPaper = false;
      if (state.preservePublisherBackground && !explicit) {
        var ancestors = [];
        for (var ancestor = element; ancestor; ancestor = ancestor.parentElement) {
          if (publisherPaperCache.has(ancestor)) {
            publisherPaper = publisherPaperCache.get(ancestor); break;
          }
          ancestors.push(ancestor);
          if (hasPublisherBackgroundImage(getComputedStyle(ancestor))) {
            publisherPaper = true; break;
          }
        }
        ancestors.forEach(function (ancestor) { publisherPaperCache.set(ancestor, publisherPaper); });
      }
      replacements.push([element, darkNeutral && !publisherPaper ? (explicit || color) : publisherColor]);
    });
    replacements.forEach(function (replacement) {
      var element = replacement[0];
      overriddenTextColors.set(element, {
        value: element.style.getPropertyValue('color'), priority: element.style.getPropertyPriority('color')
      });
      element.style.setProperty('color', replacement[1], 'important');
    });
  }

  /**
   * 自定义阅读背景时，让 html 自己画出这个底色。
   *
   * 只把底色交给 WebView 本体的话，页面自身（或 WebView 内部白色画布）会把底色
   * 盖掉，表现为翻页动画期间有底色、翻完页又变回白色。这里用 !important 规则
   * 让文档层直接铺出底色，body 保持透明以免再叠一层。
   */
  function applyReaderPaperBackground(active) {
    var existing = document.getElementById('lumi-reader-paper');
    if (active) {
      document.documentElement.style.setProperty('background-color',
        state.readerBackgroundHasImage ? 'transparent' : (state.readerBackgroundColor || '#ffffff'), 'important');
      document.documentElement.style.setProperty('background-image', 'none', 'important');
      document.body.style.setProperty('background-color', 'transparent', 'important');
      document.body.style.setProperty('background-image', 'none', 'important');
    }
    // 背景是图片时不能在文档层铺底色：底色会盖住 WebView 下方的图片层，
    // 页面就只剩纯色（表现为"设置了图片背景还是白色/纯色"）。
    var color = active && !state.readerBackgroundHasImage && state.readerBackgroundColor
      ? String(state.readerBackgroundColor)
      : '';
    if (!color) {
      if (existing) existing.remove();
      return;
    }
    var style = existing || document.createElement('style');
    style.id = 'lumi-reader-paper';
    style.textContent =
      'html{background-color:' + color + ' !important;background-image:none !important;}' +
      'html body{background-color:transparent !important;background-image:none !important;}';
    if (!existing) document.head.appendChild(style);
  }

  /**
   * 书籍把白色（或其它纯色）铺在整页容器上时，同样属于"纸张底色"，不是内容背景，
   * 应当让位给用户设置的背景。只处理覆盖整页、且背景是纯色（无图片/渐变）的元素，
   * 图片、渐变、以及书内局部色块都保留。
   */
  var overriddenPagePaint = new Map();
  function neutralizeSolidPagePaint() {
    if (!state.readerBackgroundActive || !state.readerBackgroundColor) return;
    var body = document.body;
    if (!body) return;
    var viewportWidth = state.viewportWidth || document.documentElement.clientWidth;
    var viewportHeight = state.viewportHeight || document.documentElement.clientHeight;
    if (!(viewportWidth > 2) || !(viewportHeight > 2)) return;
    var nodes = body.querySelectorAll('*');
    for (var i = 0; i < nodes.length; i++) {
      var element = nodes[i];
      var tag = String(element.tagName || '').toUpperCase();
      if (tag === 'IMG' || tag === 'SVG' || tag === 'VIDEO' || tag === 'CANVAS' ||
          tag === 'PICTURE' || tag === 'IFRAME') continue;
      if (element.closest('svg,picture,video,canvas')) continue;
      if (element.closest('#lumi-scroll-viewport-masks')) continue;
      if (element.id && element.id.indexOf('lumi-') === 0) continue;
      var style = window.getComputedStyle(element);
      var image = String(style.backgroundImage || 'none');
      if (state.preservePublisherBackground && image !== 'none' && image !== '') continue;
      var color = String(style.backgroundColor || '').replace(/\s+/g, '');
      if (!isOpaqueBackgroundColor(color) && !(!state.preservePublisherBackground && image !== 'none')) continue;
      var rect = element.getBoundingClientRect();
      if (!(rect.width >= viewportWidth * 0.9) || !(rect.height >= viewportHeight * 0.9)) continue;
      if (!overriddenPagePaint.has(element)) {
        overriddenPagePaint.set(element, ['background-color', 'background-image'].map(function (name) {
          return [name, element.style.getPropertyValue(name), element.style.getPropertyPriority(name)];
        }));
      }
      element.style.setProperty('background-color', 'transparent', 'important');
      if (!state.preservePublisherBackground) element.style.setProperty('background-image', 'none', 'important');
      element.setAttribute('data-lumi-solid-page-paint', 'true');
    }
  }

  function restoreSolidPagePaint() {
    overriddenPagePaint.forEach(function (properties, element) {
      properties.forEach(function (property) {
        restoreInlineProperty(element.style, property[0], property[1], property[2]);
      });
      element.removeAttribute('data-lumi-solid-page-paint');
    });
    overriddenPagePaint.clear();
  }

  /**
   * 把用户背景图画进页面内部（铺满视口的固定层），而不是只放在 WebView 下面。
   *
   * 页面之间要能互相遮挡：透明页在滑动翻页时会同时看到前后两页的文字。
   * 画在页面里之后，每个页面自带不透明背景，快照与翻页动画也天然一致。
   */
  function applyReaderPageBackgroundLayer(active) {
    var layer = document.getElementById('lumi-reader-background');
    var url = active && !state.readerBackgroundInHost && state.readerBackgroundHasImage && state.readerBackgroundUrl
      ? String(state.readerBackgroundUrl)
      : '';
    if (!url) {
      if (layer) {
        layer.style.setProperty('display', 'none', 'important');
      }
      return;
    }
    if (!layer) {
      layer = document.createElementNS(
        document.documentElement.namespaceURI || 'http://www.w3.org/1999/xhtml',
        'div'
      );
      layer.id = 'lumi-reader-background';
      layer.setAttribute('aria-hidden', 'true');
      document.documentElement.insertBefore(layer, document.body);
    }
    var width = state.viewportWidth || window.innerWidth;
    var height = !state.fixed && state.flow === 'scrolled'
      ? Math.max(state.viewportHeight || 0, window.innerHeight || 0)
      : (state.viewportHeight || window.innerHeight);
    layer.style.cssText = 'position:fixed !important;left:0 !important;top:0 !important;' +
      'width:' + width + 'px !important;height:' + height + 'px !important;' +
      'z-index:0 !important;pointer-events:none !important;overflow:hidden !important;' +
      'background-color:' + (state.readerBackgroundColor || 'transparent') + ' !important;' +
      'background-image:url("' + url + '") !important;' +
      'background-size:cover !important;background-position:center !important;' +
      'background-repeat:no-repeat !important;' +
      'opacity:' + state.readerBackgroundOpacity + ' !important;' +
      'filter:blur(' + state.readerBackgroundBlurDp + 'px) !important;';
    layer.style.setProperty('display', 'block', 'important');
    // 静态内容默认画在定位元素下面，给 body 提一层，文字才不会被背景层盖住。
    if (document.body) {
      document.body.style.setProperty('position', 'relative');
      document.body.style.setProperty('z-index', '1');
    }
  }

  // Only paginated covers use an edge color. Scrolling keeps the reader's
  // background continuous, including when switching from paginated mode.
  function applyCoverBackgroundColor() {
    var existing = document.getElementById('lumi-cover-background');
    var isCover = document.body && document.body.getAttribute('data-lumi-cover') === 'true';
    var color = isCover && state.flow !== 'scrolled' && state.coverBackgroundColor ? String(state.coverBackgroundColor) : '';
    if (!color) {
      if (existing) existing.remove();
      return;
    }
    var style = existing || document.createElement('style');
    style.id = 'lumi-cover-background';
    style.textContent =
      'html{background-color:' + color + ' !important;background-image:none !important;}' +
      'html body{background-color:' + color + ' !important;background-image:none !important;}' +
      'body[data-lumi-cover] [data-lumi-cover-container]{background-color:' + color + ' !important;background-image:none !important;}';
    if (!existing) document.head.appendChild(style);
  }

  // Dim the original page as a whole without filters, which would change the
  // containing block of fixed publisher backgrounds in scrolling documents.
  // A sibling of body also stays outside fixed-layout scaling and page clones.
  function applyPublisherNightShade(active) {
    var shade = document.getElementById('lumi-publisher-night-shade');
    if (!active) {
      if (shade) shade.remove();
      return;
    }
    if (!shade) {
      shade = document.createElementNS(
        document.documentElement.namespaceURI || 'http://www.w3.org/1999/xhtml', 'div');
      shade.id = 'lumi-publisher-night-shade';
      shade.setAttribute('aria-hidden', 'true');
      document.documentElement.appendChild(shade);
    }
    shade.style.cssText = 'display:block !important;position:fixed !important;inset:0 !important;' +
      'margin:0 !important;padding:0 !important;border:0 !important;' +
      'width:auto !important;height:auto !important;min-width:0 !important;min-height:0 !important;' +
      'max-width:none !important;max-height:none !important;box-sizing:border-box !important;' +
      'transform:none !important;filter:none !important;opacity:1 !important;visibility:visible !important;' +
      'background:rgba(0,0,0,0.45) !important;z-index:2147483647 !important;' +
      'pointer-events:none !important;';
  }

  var lastGeometryConfig = null;
  var lastNonInsetConfig = null;
  var lastNonTypographyConfig = null;
  function nonTypographyConfigKey(config) {
    var values = Object.assign({}, config);
    ['letterSpacingDp', 'lineHeight', 'glossBandPx', 'paragraphSpacingDp', 'pageBottomAligned', 'textZoom', 'typographyPreview',
      'typographyLocator', 'configurationGeneration', 'progressionValue',
      'restoreProgressionInclusive'].forEach(function (key) { delete values[key]; });
    return JSON.stringify(values);
  }
  function nonInsetConfigKey(config) {
    var values = {};
    Object.keys(config).sort().forEach(function (key) {
      if (['configurationGeneration', 'insets', 'scrollViewportInsets', 'progressionValue', 'restoreProgressionInclusive',
          'typographyPreview', 'typographyLocator'].indexOf(key) < 0) {
        values[key] = config[key];
      }
    });
    return JSON.stringify(values);
  }

  function configureInsets(insets, scrollInsets, viewportBackgroundColor) {
    insets = insets || {};
    state.insets = {
      top: Math.max(0, Number(insets.top) || 0), right: Math.max(0, Number(insets.right) || 0),
      bottom: Math.max(0, Number(insets.bottom) || 0), left: Math.max(0, Number(insets.left) || 0)
    };
    scrollInsets = scrollInsets || {};
    state.scrollViewportInsets = {
      top: Math.max(0, Number(scrollInsets.top) || 0),
      bottom: Math.max(0, Number(scrollInsets.bottom) || 0)
    };
    state.scrollViewportBackgroundColor = String(viewportBackgroundColor || '#ffffff');
  }
  function geometryConfigKey(config) {
    var geometry = {};
    var paintKeys = ['configurationGeneration', 'theme', 'backgroundColor', 'autoTextColor', 'textColor',
      'backgroundImage', 'backgroundInHost', 'backgroundUrl', 'backgroundImageOpacity', 'backgroundImageBlurDp',
      'coverBackgroundColor', 'publisherPaintOnly', 'preservePublisherBackground',
      'scrollViewportBackgroundColor',
      'progressionValue', 'restoreProgressionInclusive', 'transition', 'transitionDurationMs', 'visualDurationScale',
      'edgeTapLeft', 'edgeTapRight', 'canTurnPrevious', 'canTurnNext', 'longPressSelectionRange',
      'typographyPreview', 'typographyLocator'];
    Object.keys(config).sort().forEach(function (key) {
      if (paintKeys.indexOf(key) < 0) geometry[key] = config[key];
    });
    // Reapply bottom alignment even if the last preview and final value match.
    if (config.typographyPreview && config.pageBottomAligned) geometry.pageBottomAligned = false;
    return JSON.stringify(geometry);
  }

  function configure(config) {
    closeFootnotePopover(true);
    config = config || {};
    if (state.configured && config.configurationGeneration &&
        config.configurationGeneration === state.configurationGeneration) return;
    if (!loadTiming.configured) loadTiming.configured = traceNow();
    // Paint-only suites keep the layout revision, but their pixels still need
    // a new compositor fence. Never report the previous configuration as ready.
    state.stableLayoutRevision = -1;
    state.prepareSerial += 1;
    var geometryKey = geometryConfigKey(config);
    var geometryChanged = lastGeometryConfig !== geometryKey;
    lastGeometryConfig = geometryKey;
    var typographyKey = nonTypographyConfigKey(config);
    var typographyOnly = state.ready && !state.fixed && geometryChanged && lastNonTypographyConfig === typographyKey;
    lastNonTypographyConfig = typographyKey;
    var finishingTypography = state.typographyPreview && config.typographyPreview !== true;
    state.typographyPreview = config.typographyPreview === true;
    var nonInsetKey = nonInsetConfigKey(config);
    var insetsOnly = state.ready && geometryChanged && lastNonInsetConfig === nonInsetKey;
    lastNonInsetConfig = nonInsetKey;
    if (insetsOnly || typographyOnly) {
      // The document structure is unchanged. Preserve the same text as CSS reflows.
      var anchor = (typographyOnly && config.typographyLocator) || currentLocator();
      var node = nodeAtPath(anchor.domPath || []);
      var range = null;
      if (node && node.nodeType === Node.TEXT_NODE) {
        range = document.createRange();
        range.setStart(node, Math.min(anchor.textOffset || 0, node.nodeValue.length));
        range.collapse(true);
      }
      var progression = state.total > 1 ? state.page / (state.total - 1) : 0;
      state.configurationGeneration = Number(config.configurationGeneration) || state.configurationGeneration + 1;
      state.restoreProgressionInclusive = config.restoreProgressionInclusive === true;
      configureInsets(config.insets, config.scrollViewportInsets, config.scrollViewportBackgroundColor);
      if (typographyOnly) applyReaderOverrides(config);
      paginate(progression, { range: range, locator: anchor });
      return;
    }
    if (state.ready && !geometryChanged && finishingTypography) {
      state.configurationGeneration = Number(config.configurationGeneration) || state.configurationGeneration + 1;
      if (state.flow === 'scrolled' && !state.fixed && !isMediaOnlyPage()) {
        state.numberingStarts = measureScrollNumbering();
      }
      post('page', currentPagePayload());
      publishStableLayout();
      return;
    }
    // Work on a copy: publisher-only must win even if a caller supplies night colors.
    config = Object.assign({}, config);
    var palette = {night:['#111111','#e8e8ea'], sepia:['#f5e6d3','#3e2723'],
      green:['#e8f5e9','#1b5e20'], sepia_dark:['#2b2118','#e8d5bc'], green_dark:['#142a1a','#c8e6c9']};
    var publisherNightShade = config.publisherPaintOnly && config.theme === 'publisher_night';
    if (config.publisherPaintOnly) {
      config.theme = 'day'; config.textColor = null; config.autoTextColor = null;
      config.backgroundColor = null; config.coverBackgroundColor = null;
      config.backgroundImage = false; config.backgroundUrl = null;
    } else {
      var colors = palette[config.theme] || ['#ffffff','#333333'];
      config.backgroundColor = config.backgroundColor || colors[0];
      config.autoTextColor = config.autoTextColor || colors[1];
    }
    restoreSolidPagePaint();
    restoreReaderTextColors();
    document.documentElement.classList.remove('lumi-night', 'lumi-sepia', 'lumi-green', 'lumi-sepia-dark', 'lumi-green-dark');
    state.configurationGeneration = Number(config.configurationGeneration) || state.configurationGeneration + 1;
    state.fixed = document.body.getAttribute('data-lumi-layout') === 'pre_paginated';
    state.nativeViewport = config.viewport || null;
    var liveLocator = state.ready && geometryChanged ? currentLocator() : null;
    var liveProgression = state.ready && state.total > 1 ? state.page / (state.total - 1) : undefined;
    state.progression = config.progression === 'rtl' ? 'rtl' : 'ltr';
    state.flow = config.flow === 'scrolled' ? 'scrolled' : 'paginated';
    state.transition = config.transition === 'fade' ? 'fade' :
      (config.transition === 'none' ? 'none' : (config.transition === 'curl' ? 'curl' : (config.transition === 'wave' ? 'wave' : 'slide')));
    state.visualDurationScale = Number(config.visualDurationScale) > 0 ? Number(config.visualDurationScale) : 1;
    document.documentElement.style.setProperty('--lumi-motion-scale', String(state.visualDurationScale));
    state.transitionDurationMs = Math.max(1, Math.min(1200,
      Math.round(Number(config.transitionDurationMs) || (state.transition === 'fade' ? 400 : (state.transition === 'curl' ? 800 : 260)))));
    state.nativePaging = config.nativePaging === true;
    state.edgeTapLeft = Number(config.edgeTapLeft) > 0 ? 1 : -1;
    state.edgeTapRight = Number(config.edgeTapRight) < 0 ? -1 : 1;
    state.customTapZones = config.customTapZones === true;
    state.longPressSelectionRange = config.longPressSelectionRange || 'word';
    state.canTurnPrevious = config.canTurnPrevious !== false;
    state.canTurnNext = config.canTurnNext !== false;
    configureInsets(config.insets, config.scrollViewportInsets, config.scrollViewportBackgroundColor);
    state.pendingProgression = typeof liveProgression === 'number' ? liveProgression :
      (typeof config.progressionValue === 'number' ? config.progressionValue : undefined);
    // 书籍原排版的进度分数按"页尾"保存（(pageIndex + 1) / totalPages），
    // 自研引擎用 ceil(f * N - ε) - 1 反解；这里同步这套语义，否则固定差一页。
    state.restoreProgressionInclusive = config.restoreProgressionInclusive === true;
    state.preservePublisherBackground = config.publisherPaintOnly === true ||
      config.preservePublisherBackground !== false;
    // 整页图页是否按屏幕比例裁切铺满（默认等比留白）。
    state.imagePageCrop = config.imagePageCrop === true;
    document.documentElement.classList.toggle('lumi-crop-page-image', state.imagePageCrop);
    // 「原排版」套装：阅读器完全不参与配色，原书自己的底色与文字颜色照原样渲染。
    state.publisherPaintOnly = config.publisherPaintOnly === true;
    state.readerBackgroundColor = config.backgroundColor ? String(config.backgroundColor) : null;
    state.coverBackgroundColor = config.coverBackgroundColor ? String(config.coverBackgroundColor) : null;
    state.autoTextColor = config.autoTextColor ? String(config.autoTextColor) : null;
    state.readerBackgroundHasImage = config.backgroundImage === true;
    state.readerBackgroundInHost = config.backgroundInHost === true;
    state.readerBackgroundUrl = config.backgroundUrl ? String(config.backgroundUrl) : null;
    state.readerBackgroundOpacity = typeof config.backgroundImageOpacity === 'number'
      ? Math.max(0, Math.min(1, config.backgroundImageOpacity)) : 1;
    state.readerBackgroundBlurDp = typeof config.backgroundImageBlurDp === 'number'
      ? Math.max(0, Math.min(40, config.backgroundImageBlurDp)) : 0;
    state.configured = true;
    capturePublisherBackground(document.body);
    // The reader background shows whenever the book has no image/gradient of its
    // own, or when the user forces their background over the book's.
    var readerBackgroundActive = !state.publisherPaintOnly &&
      (!state.preservePublisherBackground || !state.publisherHasImageBackground);
    state.readerBackgroundActive = readerBackgroundActive;
    document.documentElement.classList.toggle(
      'lumi-ignore-publisher-background',
      readerBackgroundActive
    );
    applyReaderPaperBackground(readerBackgroundActive);
    if (readerBackgroundActive) {
      neutralizeSolidPagePaint();
    } else {
      restoreSolidPagePaint();
    }
    applyReaderPageBackgroundLayer(readerBackgroundActive);
    applyCoverBackgroundColor();
    applyPublisherNightShade(publisherNightShade);
    applyReaderOverrides(config);
    if (geometryChanged) {
      pagedTextIndex = null;
      firstTextByColumn = null;
      clearReaderLineSpacing();
      applyReaderTextConversion(config);
    }
    applyReaderAutoTextColor(
      publisherNightShade
        ? Object.assign({}, config, { textColor: '#e8e8ea' })
        : config,
      readerBackgroundActive
    );
    if (readerBackgroundActive) {
      if (config.theme === 'night') document.documentElement.classList.add('lumi-night');
      if (config.theme === 'sepia') document.documentElement.classList.add('lumi-sepia');
      if (config.theme === 'green') document.documentElement.classList.add('lumi-green');
      if (config.theme === 'sepia_dark') document.documentElement.classList.add('lumi-sepia-dark');
      if (config.theme === 'green_dark') document.documentElement.classList.add('lumi-green-dark');
    }
    startInitialMedia(!state.fixed && state.flow === 'scrolled' && config.deferOffscreenStartImages === true);
    if (geometryChanged && (state.ready || state.mediaSettled)) {
      if (liveLocator) state.pendingLocator = liveLocator;
      paginateAfterInitialFonts();
    } else if (state.ready) {
      applyPublisherBackgroundLayer();
      applyReaderPaperBackground(readerBackgroundActive);
      applyReaderPageBackgroundLayer(readerBackgroundActive);
      applyCoverBackgroundColor();
      syncScrollViewportMasks();
      // New configuration identity, same geometry; native still waits for compositor readiness.
      post('page', currentPagePayload());
      publishStableLayout();
    }
  }

  // Reusing an unchanged document does not paginate, so it has no new stable
  // event. A navigation must explicitly ask for the current layout's status.
  function reportLayoutStatus() {
    if (state.ready && !state.paginating && state.stableLayoutRevision === state.layoutRevision) {
      post('layoutStable', currentPagePayload());
    }
  }

  var autoReadingTouchDown = false;
  var autoReadingResumeAfter = 0;
  var autoReadingObservedY = 0;
  document.addEventListener('touchstart', function () {
    autoReadingTouchDown = true;
  }, { passive: true, capture: true });
  function releaseAutoReadingTouch(event) {
    autoReadingTouchDown = !!(event.touches && event.touches.length);
    autoReadingResumeAfter = Date.now() + 700;
  }
  document.addEventListener('touchend', releaseAutoReadingTouch, { passive: true, capture: true });
  document.addEventListener('touchcancel', releaseAutoReadingTouch, { passive: true, capture: true });

  function setAutoScrollSpeed(speed) {
    speed = Math.max(0, Number(speed) || 0);
    if (Math.abs(state.autoScrollSpeed - speed) < 0.01) return;
    state.autoScrollSpeed = speed;
    if (state.autoScrollFrame) cancelAnimationFrame(state.autoScrollFrame);
    state.autoScrollFrame = 0;
    state.autoScrollLastTime = 0;
    if (!speed) return flushScrollPosition();
    if (state.flow !== 'scrolled' || state.fixed) return;
    var tick = function (time) {
      if (!state.autoScrollSpeed || state.flow !== 'scrolled' || state.fixed) {
        state.autoScrollFrame = 0;
        return;
      }
      // Loading/repagination can temporarily report a one-screen document.
      if (!state.ready || state.paginating) {
        state.autoScrollLastTime = 0;
        state.autoScrollFrame = requestAnimationFrame(tick);
        return;
      }
      // Keep speed while touch input and its inertial scroll temporarily own the viewport.
      var observedY = window.scrollY;
      if (autoReadingTouchDown || (Date.now() < autoReadingResumeAfter &&
          Math.abs(observedY - autoReadingObservedY) > 0.1)) {
        autoReadingResumeAfter = Date.now() + 700;
      }
      autoReadingObservedY = observedY;
      var selection = window.getSelection && window.getSelection();
      if (autoReadingTouchDown || Date.now() < autoReadingResumeAfter ||
          (selection && !selection.isCollapsed) || document.getElementById('lumi-footnote-popover')) {
        state.autoScrollLastTime = 0;
        state.autoScrollFrame = requestAnimationFrame(tick);
        return;
      }
      if (state.autoScrollLastTime) {
        var elapsed = Math.min(100, time - state.autoScrollLastTime);
        window.scrollBy(0, elapsed * state.autoScrollSpeed / 1000);
      }
      state.autoScrollLastTime = time;
      var metrics = scrollMetrics();
      // maxScrollY already excludes the viewport height; compare scroll offsets.
      if (metrics.nonScrollable || metrics.scrollY >= metrics.maxScrollY - 1) {
        state.autoScrollSpeed = 0;
        state.autoScrollFrame = 0;
        flushScrollPosition();
        post('autoScrollEnd', {});
        return;
      }
      state.autoScrollFrame = requestAnimationFrame(tick);
    };
    state.autoScrollFrame = requestAnimationFrame(tick);
  }

"""

private const val READER_SCRIPT_PART_2B = """
  function rangeFromPageLocator(target) {
    var range = null;
    if (target.listeningAnchor && typeof target.textPosition === 'number') {
      var listeningIndex = textIndex();
      // Measure one character rather than a caret at a column boundary.
      var listeningOffset = Math.max(0, Math.min(listeningIndex.text.length - 1, target.textPosition));
      range = rangeAtOffsets(listeningIndex, listeningOffset, listeningOffset + 1);
      if (range && !range.getClientRects().length) range = null;
    }
    if (!range && Number(target.version || 1) >= 2 && target.exact) range = quoteRange(target);
    if (!range && (readerSpacingSplits.length || readerLineSpacing.length) && typeof target.textPosition === 'number') {
      range = rangeAtOffsets(textIndex(), target.textPosition, target.textPosition);
    }
    var node = !range ? nodeAtPath(target.domPath || []) : null;
    if (!range && node && node.nodeType === Node.TEXT_NODE) {
      try {
        range = document.createRange();
        range.setStart(node, Math.min(target.textOffset || 0, node.nodeValue.length));
        range.collapse(true);
      } catch (_) { range = null; }
    }
    if (!range && target.replacementAnchor && typeof target.textPosition === 'number') {
      var index = textIndex();
      var position = Math.max(0, Math.min(index.text.length, target.textPosition));
      range = rangeAtOffsets(index, position, position);
    }
    return range || quoteRange(target);
  }

  /** 文字锚点换算成页号；锚点不可用时返回 null。 */
  function pageFromLocator(target) {
    if (!target) return null;
    var image = comicImageElement(target.comicImage);
    if (image && !target.exact) return pageForRange(image);
    var range = rangeFromPageLocator(target);
    return range ? pageForRange(range) : fallbackPageFromLocator(target);
  }

  function fallbackPageFromLocator(target) {
    if (typeof target.progression === 'number') {
      return Math.round(target.progression * Math.max(0, state.total - 1));
    }
    return null;
  }

  function restore(target) {
    if (!target) return false;
    // 文档还没分页时页数只有 1，这时取页会被夹到第 0 页、精确锚点被丢掉；
    // 先存起来，等 paginate() 算完页数再应用。
    if (!state.ready) {
      state.pendingLocator = target;
      return true;
    }
    return applyLocator(target, true);
  }

  function applyLocator(target, notify, liveRange) {
    if (state.flow === 'scrolled' && !state.fixed && restoreScrollLocator(target, notify, liveRange)) return true;
    var page = pageFromLocator(target);
    if (page == null) return false;
    moveToPage(page, notify);
    return true;
  }

  function restoreScrollLocator(target, notify, liveRange) {
    var metrics = scrollMetrics();
    var top = scrollContentInsets().top;
    var image = comicImageElement(target.comicImage);
    var hasOffset = Number.isFinite(target.scrollAnchorOffset);
    var hasFraction = Number.isFinite(target.scrollFraction);
    var offset = hasOffset ? target.scrollAnchorOffset : 0;
    var destination;
    // At chapter start, keep anything before the first text anchor in view
    // even when a cover or other leading content changes size after reflow.
    if (target.scrollFraction === 0) {
      destination = 0;
    } else if (image) {
      var imageRect = image.getBoundingClientRect();
      var imageFraction = Math.max(0, Math.min(1, Number(target.comicImage.scroll) || 0));
      destination = metrics.scrollY + imageRect.top - top + imageRect.height * imageFraction - offset;
    } else if (hasOffset || !hasFraction) {
      var range = liveRange || rangeFromPageLocator(target);
      if (range) {
        if (!target.listeningAnchor) range.collapse(true);
        var rect = range.getClientRects()[0];
        if (rect && rect.height > 0) {
          destination = metrics.scrollY + rect.top - top - offset;
        }
      }
    }
    if (destination === undefined && hasFraction) destination = metrics.maxScrollY * target.scrollFraction;
    if (destination === undefined) return false;
    document.body.style.visibility = 'visible';
    window.scrollTo(0, Math.max(0, Math.min(metrics.maxScrollY, destination)));
    state.page = scrollPageIndex(scrollMetrics());
    ++pageNotifySerial;
    if (notify) post('page', currentPagePayload());
    return true;
  }

  /** 分页完成后应用早于分页到达的恢复锚点（不额外发页通知，由 ready 载荷带回最终页）。 */
  function applyPendingLocator() {
    var pending = state.pendingLocator;
    if (!pending) return;
    state.pendingLocator = null;
    applyLocator(pending, false);
  }

  function goToProgression(fraction) {
    var normalized = Number(fraction);
    if (!isFinite(normalized)) normalized = 0;
    normalized = Math.max(0, Math.min(1, normalized));
    moveToPage(Math.floor(normalized * state.total), true);
  }

  /**
   * 进度分数换算成页号。
   *
   * `inclusive` 用于"页尾"语义的存档（书籍原排版）：分数 f = (pageIndex + 1) / totalPages 时
   * pageIndex = ceil(f * totalPages - ε) - 1；否则按"页首"语义直接取整。
   */
  function pageFromProgression(fraction, total, inclusive) {
    var value = Number(fraction);
    if (!isFinite(value)) value = 0;
    value = Math.max(0, Math.min(1, value));
    var scaled = value * Math.max(1, total);
    if (inclusive) return Math.max(0, Math.ceil(scaled - 0.000001) - 1);
    return Math.max(0, Math.floor(scaled + 0.000001));
  }

  function pageText(pageIndex) {
    var targetPage = Math.max(0, Math.min(Number(pageIndex) || 0, state.total - 1));
    var index = textIndex();
    var pageStarts = [];
    pageStarts[0] = 0;
    function logicalPageForRect(rect) {
      var physicalPage = physicalPageForRect(rect);
      return state.flow === 'scrolled' ? physicalPage : logicalPageForPhysical(physicalPage);
    }
    function characterPage(node, offset) {
      var range = document.createRange();
      range.setStart(node, offset);
      range.setEnd(node, Math.min(node.nodeValue.length, offset + 1));
      var rects = range.getClientRects();
      for (var r = 0; r < rects.length; r++) {
        if (rects[r].width > 0 || rects[r].height > 0) return logicalPageForRect(rects[r]);
      }
      range.collapse(true);
      return pageForRange(range);
    }
    for (var i = 0; i < index.nodes.length; i++) {
      var info = index.nodes[i];
      if (!info.node.nodeValue || !info.node.nodeValue.trim()) continue;
      var range = document.createRange();
      range.selectNodeContents(info.node);
      var rects = range.getClientRects();
      var nodePages = {};
      for (var r = 0; r < rects.length; r++) {
        var rectPage = logicalPageForRect(rects[r]);
        nodePages[rectPage] = true;
      }
      var pages = Object.keys(nodePages).map(Number);
      if (pages.length <= 1) {
        var onlyPage = pages.length ? pages[0] : characterPage(info.node, 0);
        if (typeof pageStarts[onlyPage] !== 'number') pageStarts[onlyPage] = info.start;
        continue;
      }
      pages.sort(function (a, b) { return a - b; });
      if (typeof pageStarts[pages[0]] !== 'number') pageStarts[pages[0]] = info.start;
      for (var p = 1; p < pages.length; p++) {
        var requestedPage = pages[p];
        var low = 0;
        var high = info.node.nodeValue.length;
        while (low < high) {
          var middle = Math.floor((low + high) / 2);
          if (characterPage(info.node, middle) < requestedPage) low = middle + 1;
          else high = middle;
        }
        while (low > 0 && characterPage(info.node, low - 1) >= requestedPage) low--;
        if (typeof pageStarts[requestedPage] !== 'number') {
          pageStarts[requestedPage] = info.start + low;
        }
      }
    }
    var previousStart = 0;
    for (var page = 0; page < state.total; page++) {
      var candidate = typeof pageStarts[page] === 'number' ? pageStarts[page] : previousStart;
      pageStarts[page] = Math.max(previousStart, Math.min(index.text.length, candidate));
      previousStart = pageStarts[page];
    }
    var startOffset = pageStarts[targetPage];
    var endOffset = targetPage + 1 < state.total ? pageStarts[targetPage + 1] : index.text.length;
    return {
      pageIndex: targetPage,
      pageCount: state.total,
      text: index.text.substring(startOffset, endOffset),
      chapterText: index.text,
      startCharacterOffset: startOffset,
      endCharacterOffset: endOffset
    };
  }

  function clearSearchHighlight() {
    clearTimeout(searchHighlightTimer);
    searchHighlightTimer = 0;
    if (!state.searchHighlight) return;
    state.searchHighlight = null;
    rebuildHighlightLayer();
  }

  function findText(target, requestToken) {
    clearSearchHighlight();
    var range = target && target.exact ? quoteRange(target) : null;
    if (!range) {
      post('searchResult', { requestToken: Number(requestToken), found: false });
      return false;
    }
    var page = Math.max(0, Math.min(state.total - 1, pageForRange(range)));
    moveToPage(page, true);
    state.searchHighlight = Object.assign({}, target);
    rebuildHighlightLayer();
    searchHighlightTimer = setTimeout(function () {
      searchHighlightTimer = 0;
      if (!state.searchHighlight) return;
      state.searchHighlight = null;
      rebuildHighlightLayer();
    }, visualMillis(2000));
    post('searchResult', {
      requestToken: Number(requestToken), found: true, pageIndex: page,
      pageCount: state.total, reverseAxis: state.reverseAxis, locator: currentLocator()
    });
    return true;
  }

  function annotationLayer(id) {
    var existing = document.getElementById(id);
    if (existing) existing.remove();
    var layer = document.createElement('div');
    layer.id = id;
    layer.setAttribute('aria-hidden', 'true');
    layer.style.width = Math.max(document.body.offsetWidth, document.body.scrollWidth, 1) + 'px';
    layer.style.height = Math.max(document.body.offsetHeight, document.body.scrollHeight, 1) + 'px';
    document.body.style.isolation = 'isolate';
    document.body.insertBefore(layer, document.body.firstChild);
    return layer;
  }

  function mergeHighlightRects(rects, vertical) {
    rects.sort(function (a, b) {
      return vertical ? (a.left - b.left || a.top - b.top) : (a.top - b.top || a.left - b.left);
    });
    var merged = [];
    rects.forEach(function (rect) {
      var previous = merged.length ? merged[merged.length - 1] : null;
      var sameTrack = previous && (vertical
        ? Math.abs(previous.left - rect.left) <= 2 && Math.abs(previous.right - rect.right) <= 2
        : Math.abs(previous.top - rect.top) <= 2 && Math.abs(previous.bottom - rect.bottom) <= 2);
      var touches = previous && (vertical ? rect.top <= previous.bottom + 2 : rect.left <= previous.right + 2);
      if (sameTrack && touches) {
        previous.left = Math.min(previous.left, rect.left);
        previous.top = Math.min(previous.top, rect.top);
        previous.right = Math.max(previous.right, rect.right);
        previous.bottom = Math.max(previous.bottom, rect.bottom);
      } else {
        merged.push({ left: rect.left, top: rect.top, right: rect.right, bottom: rect.bottom });
      }
    });
    return merged;
  }

  // User-tuned note geometry (CSS px). Missing values keep the original look.
  function annotationGeometry(geometry) {
    function num(value, fallback) {
      var n = Number(value);
      return isFinite(n) ? n : fallback;
    }
    geometry = geometry || {};
    return {
      highlightWidth: num(geometry.highlightWidth, 0),
      highlightHeight: num(geometry.highlightHeight, 0),
      highlightOffset: num(geometry.highlightOffset, 0),
      underlineThickness: Math.max(0.1, num(geometry.underlineThickness, 1)),
      underlineOffset: num(geometry.underlineOffset, 0)
    };
  }

  function shapeHighlightRects(rects, vertical, geometry) {
    var g = annotationGeometry(geometry);
    var inlinePadding = Math.max(0, 3 + g.highlightWidth);
    var blockInset = 1.5 - g.highlightHeight;
    var minimumBlockGap = Math.max(0, blockInset * 2);
    var tracks = [];
    rects.forEach(function (rect) {
      var previous = tracks.length ? tracks[tracks.length - 1] : null;
      var sameTrack = previous && (vertical
        ? Math.abs(previous.start - rect.left) <= 2 && Math.abs(previous.end - rect.right) <= 2
        : Math.abs(previous.start - rect.top) <= 2 && Math.abs(previous.end - rect.bottom) <= 2);
      if (sameTrack) {
        previous.rects.push(rect);
        previous.start = Math.min(previous.start, vertical ? rect.left : rect.top);
        previous.end = Math.max(previous.end, vertical ? rect.right : rect.bottom);
      } else {
        tracks.push({
          start: vertical ? rect.left : rect.top,
          end: vertical ? rect.right : rect.bottom,
          rects: [rect]
        });
      }
    });
    tracks.forEach(function (track) {
      track.center = (track.start + track.end) / 2;
    });
    tracks.forEach(function (track, index) {
      var previous = index > 0 ? tracks[index - 1] : null;
      var next = index + 1 < tracks.length ? tracks[index + 1] : null;
      var minimumStart = previous
        ? (previous.center + track.center + minimumBlockGap) / 2
        : -Infinity;
      var maximumEnd = next
        ? (track.center + next.center - minimumBlockGap) / 2
        : Infinity;
      track.rects.forEach(function (rect) {
        if (vertical) {
          rect.top -= inlinePadding;
          rect.bottom += inlinePadding;
          rect.left = Math.max(rect.left + blockInset, minimumStart);
          rect.right = Math.min(rect.right - blockInset, maximumEnd);
        } else {
          rect.left -= inlinePadding;
          rect.right += inlinePadding;
          rect.top = Math.max(rect.top + blockInset, minimumStart);
          rect.bottom = Math.min(rect.bottom - blockInset, maximumEnd);
        }
        // Positive offset moves toward the underline side: down, or left in vertical text.
        if (vertical) {
          rect.left -= g.highlightOffset;
          rect.right -= g.highlightOffset;
        } else {
          rect.top += g.highlightOffset;
          rect.bottom += g.highlightOffset;
        }
      });
    });
    return rects;
  }

  // Locators and gloss matches always have text endpoints. Visit only nodes
  // between them, even when the common ancestor is a whole chapter.
  function forEachTextSegment(range, visit) {
    if (range.collapsed) return;
    var node = range.startContainer;
    if (node === range.endContainer) {
      visit(node, range.startOffset, range.endOffset);
      return;
    }
    var walker = document.createTreeWalker(range.commonAncestorContainer, NodeFilter.SHOW_TEXT);
    walker.currentNode = node;
    while (node) {
      var start = node === range.startContainer ? range.startOffset : 0;
      var end = node === range.endContainer ? range.endOffset : node.nodeValue.length;
      if (end > start) visit(node, start, end);
      if (node === range.endContainer) break;
      node = walker.nextNode();
    }
  }

  function textRectsForRange(range) {
    if (!range || range.collapsed) return [];
    if (range.lumiTextRects) return range.lumiTextRects;
    var rects = [];
    var textRange = document.createRange();
    forEachTextSegment(range, function (node, start, end) {
      if (!node.nodeValue.substring(start, end).trim()) return;
      textRange.setStart(node, start);
      textRange.setEnd(node, end);
      Array.prototype.forEach.call(textRange.getClientRects(), function (rect) {
        if (rect.width > 0 && rect.height > 0) rects.push(rect);
      });
    });
    // Badges, backgrounds and underlines share one short-lived Range.
    range.lumiTextRects = rects;
    return rects;
  }

  function scrollBoundaryState() {
    var metrics = scrollMetrics();
    return {
      atTop: metrics.nonScrollable || metrics.scrollY <= metrics.tolerance,
      atBottom: metrics.nonScrollable ||
        metrics.scrollY >= metrics.maxScrollY - metrics.tolerance
    };
  }

  function resetScrolledChapterDrag(animate) {
    clearTimeout(scrollChapterAnimationTimer);
    scrollChapterTurnPending = false;
    scheduleTtsScrollSettled();
    var body = document.body;
    if (body) {
      body.style.transition = animate
        ? 'transform ' + visualMillis(190) + 'ms cubic-bezier(.2,.72,.2,1)'
        : 'none';
      if (!state.fixed) body.style.transform = '';
      body.style.opacity = '1';
      if (animate) {
        scrollChapterAnimationTimer = setTimeout(function () {
          if (body.isConnected) body.style.transition = 'none';
        }, visualMillis(210));
      }
    }
    scrollChapterDragDirection = 0;
    scrollChapterDragOffset = 0;
    touchPaging = false;
    var masks = document.getElementById('lumi-scroll-viewport-masks');
    if (masks && !state.fixed && masks.parentNode !== body) {
      var restoreMasks = function () {
        if (masks.isConnected && state.flow === 'scrolled' && !scrollChapterDragOffset) body.appendChild(masks);
      };
      if (animate) setTimeout(restoreMasks, visualMillis(210)); else restoreMasks();
    }

  }

  function updateScrolledChapterDrag(offset) {
    var body = document.body;
    if (!body) return;
    var masks = document.getElementById('lumi-scroll-viewport-masks');
    if (masks && masks.parentNode === body) document.documentElement.appendChild(masks);
    var limit = Math.max(96, state.viewportHeight * 0.34);
    var distance = Math.min(Math.abs(offset), limit);
    var signedDistance = scrollChapterDragDirection * distance;
    scrollChapterDragOffset = signedDistance;
    body.style.visibility = 'visible';
    body.style.transition = 'none';
    body.style.transform = 'translate3d(0,' + signedDistance + 'px,0)';
    // The publisher page stays opaque even while the next chapter is still loading.
    body.style.opacity = '1';
  }

  function completeScrolledChapterTurn() {
    var direction = scrollChapterDragDirection;
    if (!direction || scrollChapterTurnPending) return;
    scrollChapterTurnPending = true;
    clearTimeout(scrollChapterAnimationTimer);
    // Keep the dragged page visible while native prepares the next chapter.
    // Native presents the two ready WebViews, then resets this hidden document.
    touchPaging = false;
    post('chapterTurn', { direction: direction < 0 ? 1 : -1, animated: true });
  }

  function appendUnderlineRange(layer, range, color, mode, geometry) {
    if (!range) return 0;
    var g = annotationGeometry(geometry);
    var patternScale = Math.max(1, g.underlineThickness);
    var layerRect = layer.getBoundingClientRect();
    var scaleX = layer.offsetWidth > 0 ? layerRect.width / layer.offsetWidth : 1;
    var scaleY = layer.offsetHeight > 0 ? layerRect.height / layer.offsetHeight : scaleX;
    if (!isFinite(scaleX) || scaleX <= 0) scaleX = 1;
    if (!isFinite(scaleY) || scaleY <= 0) scaleY = scaleX;
    var vertical = state.writingMode.indexOf('vertical') === 0 || state.writingMode.indexOf('sideways') === 0;
    var count = 0;
    var rects = textRectsForRange(range).map(function (rect) {
      return { left: rect.left, top: rect.top, right: rect.right, bottom: rect.bottom };
    });
    mergeHighlightRects(rects, vertical).forEach(function (rect) {
      var width = (rect.right - rect.left) / scaleX;
      var height = (rect.bottom - rect.top) / scaleY;
      if (width <= 0 || height <= 0) return;
      var svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
      svg.setAttribute('class', 'lumi-underline-block');
      svg.style.left = ((rect.left - layerRect.left) / scaleX) + 'px';
      svg.style.top = ((rect.top - layerRect.top) / scaleY) + 'px';
      var band = 8 * patternScale;
      var svgWidth = vertical ? band : width;
      var svgHeight = vertical ? height : band;
      svg.setAttribute('width', svgWidth);
      svg.setAttribute('height', svgHeight);
      svg.setAttribute('viewBox', '0 0 ' + svgWidth + ' ' + svgHeight);
      svg.style.width = svgWidth + 'px';
      svg.style.height = svgHeight + 'px';
      var path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
      var d = '';
      var center = band / 2;
      var length = vertical ? height : width;
      function point(along, across) {
        return vertical ? across.toFixed(2) + ' ' + along.toFixed(2) : along.toFixed(2) + ' ' + across.toFixed(2);
      }
      if (Number(mode) === 1 || Number(mode) === 2 || Number(mode) === 4) {
        var doubleGap = 1.25 * patternScale;
        var first = Number(mode) === 2 ? center - doubleGap : center;
        d = 'M' + point(0, first) + ' L' + point(length, first);
        if (Number(mode) === 2) d += ' M' + point(0, center + doubleGap) + ' L' + point(length, center + doubleGap);
        if (Number(mode) === 4) path.setAttribute('stroke-dasharray', (4 * patternScale) + ' ' + (3 * patternScale));
      } else {
        for (var along = 0; along < length; along += 1) {
          var across = center + Math.sin(along / 11 * Math.PI * 2) * 0.7 * patternScale;
          d += (along === 0 ? 'M' : 'L') + point(along, across) + ' ';
        }
        d += ' L' + point(length, center);
      }
      if (vertical) {
        // Put the entire stroke outside the glyph box, with room for double/wavy lines.
        svg.style.left = (((rect.left - layerRect.left) / scaleX) - svgWidth - g.underlineOffset) + 'px';
      } else {
        svg.style.top = (((rect.bottom - layerRect.top) / scaleY) + g.underlineOffset) + 'px';
      }
      path.setAttribute('d', d);
      path.setAttribute('fill', 'none');
      path.setAttribute('stroke', color);
      path.setAttribute('stroke-width', String(g.underlineThickness));
      path.setAttribute('stroke-linecap', 'round');
      svg.appendChild(path);
      layer.pending.appendChild(svg);
      count += 1;
    });
    return count;
  }

"""

// 单个 Kotlin 字符串常量超过 64KB 会被编译器拒绝（UTF8 string too large），
// 阅读脚本因此拆成多段，运行时再拼接。
private const val READER_SCRIPT_PART_3 = """
  function appendHighlightRange(layer, range, color, extraClass, outlineColor, geometry, singleBlock, lineBand) {
    if (!range) return 0;
    var layerRect = layer.getBoundingClientRect();
    var scaleX = layer.offsetWidth > 0 ? layerRect.width / layer.offsetWidth : 1;
    var scaleY = layer.offsetHeight > 0 ? layerRect.height / layer.offsetHeight : scaleX;
    if (!isFinite(scaleX) || scaleX <= 0) scaleX = 1;
    if (!isFinite(scaleY) || scaleY <= 0) scaleY = scaleX;
    var vertical = state.writingMode.indexOf('vertical') === 0 || state.writingMode.indexOf('sideways') === 0;
    var paged = state.flow !== 'scrolled' && !state.fixed;
    var pageBounds = new Map();
    var rects = textRectsForRange(range).map(function (rect) {
      var bounds = {
        left: (rect.left - layerRect.left) / scaleX,
        top: (rect.top - layerRect.top) / scaleY,
        right: (rect.right - layerRect.left) / scaleX,
        bottom: (rect.bottom - layerRect.top) / scaleY
      };
      if (singleBlock || lineBand) {
        // Paginated columns share the layer. Keep one frame per page of the spoken range.
        var page = 0;
        if (paged) {
          page = lineBand ? Math.floor((bounds.left + bounds.right) / 2 / Math.max(1, state.pageStep)) :
            physicalPageForRect({ left: (rect.left + rect.right) / 2 });
        }
        var previous = pageBounds.get(page);
        if (previous) {
          previous.left = Math.min(previous.left, bounds.left);
          previous.top = Math.min(previous.top, bounds.top);
          previous.right = Math.max(previous.right, bounds.right);
          previous.bottom = Math.max(previous.bottom, bounds.bottom);
        } else {
          pageBounds.set(page, bounds);
        }
      }
      return bounds;
    });
    var merged = singleBlock || lineBand
      ? Array.from(pageBounds.values(), function (bounds) {
          if (!lineBand) return shapeHighlightRects([bounds], vertical, geometry)[0];
          bounds.left -= vertical ? 3 : 6;
          bounds.right += vertical ? 3 : 6;
          bounds.top -= vertical ? 6 : 3;
          bounds.bottom += vertical ? 6 : 3;
          return bounds;
        })
      : shapeHighlightRects(mergeHighlightRects(rects, vertical), vertical, geometry);
    merged.forEach(function (rect) {
      if (rect.right <= rect.left || rect.bottom <= rect.top) return;
      var block = document.createElement('span');
      block.className = 'lumi-highlight-block' + (extraClass ? ' ' + extraClass : '');
      block.style.left = rect.left + 'px';
      block.style.top = rect.top + 'px';
      block.style.width = (rect.right - rect.left) + 'px';
      block.style.height = (rect.bottom - rect.top) + 'px';
      block.style.backgroundColor = (outlineColor && extraClass !== 'note-frame') || lineBand ? 'transparent' : color;
      if (outlineColor) {
        block.style.border = '1px solid ' + outlineColor;
        block.style.boxSizing = 'border-box';
      }
      var radius = Math.min((rect.right - rect.left) / 2, (rect.bottom - rect.top) / 2);
      block.style.borderRadius = Math.min(lineBand ? 20 : 6, radius) + 'px';
      if (lineBand === "focus") {
        block.style.borderRadius = "0";
        if (vertical) {
          block.style.top = "0";
          block.style.height = "100%";
        } else {
          block.style.left = Math.floor((rect.left + rect.right) / 2 / Math.max(1, state.pageStep)) * state.pageStep + "px";
          block.style.width = state.pageStep + "px";
        }
        block.style.boxShadow = "0 0 0 200vmax " + color;
      } else if (lineBand) {
        block.style.boxShadow = 'inset 0 0 0 2px ' + color + ', inset 0 0 6px ' + color;
      }
      layer.pending.appendChild(block);
    });
    return merged.length;
  }

  function clearRuleInlineStyles() {
    firstTextByColumn = null;
    pagedTextIndex = null;
    var parents = new Set();
    Array.from(document.querySelectorAll('[data-lumi-rule-style="true"]')).reverse().forEach(function (span) {
      var parent = span.parentNode;
      if (!parent) return;
      while (span.firstChild) parent.insertBefore(span.firstChild, span);
      parent.removeChild(span);
      parents.add(parent);
    });
    parents.forEach(function (parent) {
      for (var node = parent.firstChild; node; node = node.nextSibling) {
        if (node.nodeType !== Node.TEXT_NODE) continue;
        var next;
        while ((next = node.nextSibling) && next.nodeType === Node.TEXT_NODE) {
          var original = node.__lumiOriginalText;
          var nextOriginal = next.__lumiOriginalText;
          if (original != null || nextOriginal != null) {
            node.__lumiOriginalText = (original == null ? node.nodeValue : original) +
              (nextOriginal == null ? next.nodeValue : nextOriginal);
          }
          node.appendData(next.nodeValue);
          parent.removeChild(next);
        }
      }
    });
  }

  function splitRuleText(node, offset) {
    var suffix = node.splitText(offset);
    var original = node.__lumiOriginalText;
    if (original == null) return suffix;
    // Character conversion is one-to-one in code points, even across UTF-16 widths.
    var source = Array.from(original);
    var split = Array.from(node.nodeValue).length;
    node.__lumiOriginalText = source.slice(0, split).join('');
    suffix.__lumiOriginalText = source.slice(split).join('');
    return suffix;
  }

  function needsRuleWrapper(style, includePaint) {
    return Number(style.fontWeight) >= 600 || style.italic === true || !!style.fontFamily ||
      (includePaint && /^#[0-9a-f]{6,8}$/i.test(style.textColor || ''));
  }

  // Resolve every rule before splitting any text. A live Range loses its endpoints
  // when an earlier match moves the same node under a new wrapper.
  function collectRuleSegments(range, style, byNode) {
    forEachTextSegment(range, function (node, start, end) {
      var segments = byNode.get(node);
      if (!segments) byNode.set(node, segments = []);
      segments.push({ start: start, end: end, style: style });
    });
  }

  function applyNodeRules(segments, node, includePaint) {
    if (segments.length === 1 && segments[0].start === 0 && segments[0].end === node.length) {
      applyRuleInlineStyle(node, segments[0].style, includePaint);
      return;
    }
    // Split from right to left so every remaining boundary is still an offset
    // in the original node. Overlaps retain the rule order and nested styles.
    var edges = new Map();
    function edge(at) {
      if (!edges.has(at)) edges.set(at, { starts: [], ends: [] });
      return edges.get(at);
    }
    segments.forEach(function (s, order) {
      s.order = order;
      edge(s.start).starts.push(s);
      edge(s.end).ends.push(s);
    });
    var active = new Set();
    var offsets = Array.from(edges.keys()).sort(function (a, b) { return a - b; });
    if (offsets[offsets.length - 1] < node.length) splitRuleText(node, offsets[offsets.length - 1]);
    for (var i = offsets.length - 2; i >= 0; i--) {
      var boundary = edges.get(offsets[i + 1]);
      boundary.starts.forEach(function (s) { active.delete(s); });
      boundary.ends.forEach(function (s) { active.add(s); });
      var start = offsets[i];
      var target = start ? splitRuleText(node, start) : node;
      Array.from(active).sort(function (a, b) { return a.order - b.order; }).forEach(function (s) {
        applyRuleInlineStyle(target, s.style, includePaint);
      });
    }
  }

  function applyRuleInlineStyle(target, style, includePaint) {
    var hasColor = /^#[0-9a-f]{6,8}$/i.test(style.textColor || '');
    var hasFontFamily = typeof style.fontFamily === 'string' && style.fontFamily.length > 0;
    var span = document.createElement('span');
    span.setAttribute('data-lumi-rule-style', 'true');
    if (hasFontFamily || Number(style.fontWeight) >= 600) span.setAttribute('data-lumi-rule-font', '');
    if (hasFontFamily || Number(style.fontWeight) >= 600) {
      var weight = Math.max(100, Math.min(900, Number(style.fontWeight) || 400));
      span.style.setProperty('font-weight', String(weight), 'important');
    }
    if (style.italic === true) span.style.setProperty('font-style', 'italic', 'important');
    if (hasFontFamily) {
      var family = /^(serif|sans-serif|monospace)$/.test(style.fontFamily)
        ? style.fontFamily : JSON.stringify(style.fontFamily);
      if (style.fontUrl) {
        // Let the original text font supply characters absent from the rule face.
        var inheritedFamily = getComputedStyle(target.parentElement).fontFamily;
        if (inheritedFamily && inheritedFamily !== family) family += ', ' + inheritedFamily;
      }
      span.style.setProperty('font-family', family, 'important');
    }
    if (includePaint && hasColor) span.style.setProperty('color', style.textColor, 'important');
    target.parentNode.insertBefore(span, target);
    span.appendChild(target);
  }

  var ruleStylesDirty = false;
  var ruleFallbackKey = '';
  var highlightItemsKey = '[]';
  var ruleLayoutKey = '[]';

  function applyPendingRuleStyles() {
    if (!ruleStylesDirty || !document.body) return;
    ruleStylesDirty = false;
    try {
      var fontStyleElement = document.getElementById('lumi-rule-fonts');
      var fontCss = [];
      var registeredFamilies = new Set();
      (state.highlightItems || []).forEach(function (item) {
        var style = item && item.ruleStyle;
        if (!style || !style.fontFamily || !style.fontUrl) return;
        if (registeredFamilies.has(style.fontFamily)) return;
        registeredFamilies.add(style.fontFamily);
        var family = JSON.stringify(style.fontFamily);
        var url = JSON.stringify(style.fontUrl);
        var weight = readerFontWeightDescriptor(style.fontWeightDescriptor);
        fontCss.push('@font-face{font-family:' + family + ';src:url(' + url + ');font-weight:' + weight + ';font-display:swap;}');
      });
      if (fontCss.length) {
        if (!fontStyleElement) {
          fontStyleElement = document.createElement('style');
          fontStyleElement.id = 'lumi-rule-fonts';
          (document.head || document.documentElement).appendChild(fontStyleElement);
        }
        var nextFontCss = fontCss.join('\n');
        if (fontStyleElement.textContent !== nextFontCss) fontStyleElement.textContent = nextFontCss;
      } else if (fontStyleElement) fontStyleElement.remove();
      clearRuleInlineStyles();
      var includePaint = !(window.CSS && CSS.highlights && window.Highlight);
      var index = null;
      var byNode = new Map();
      (state.highlightItems || []).forEach(function (item) {
        try {
          if (!item || !item.ruleStyle || !needsRuleWrapper(item.ruleStyle, includePaint)) return;
          if (!index) index = textIndex();
          var range = rangeFromLocators(item.start, item.end, item.exact, index) ||
            (item.exact && !item.start ? quoteRange({ exact: item.exact }, index) : null);
          if (range) collectRuleSegments(range, item.ruleStyle, byNode);
        } catch (_) { post('highlightDiagnostic', { stage: 'inline', failed: true }); }
      });
      byNode.forEach(function (segments, node) { applyNodeRules(segments, node, includePaint); });
    } catch (_) { post('highlightDiagnostic', { stage: 'inline', failed: true }); }
  }

  function rebuildHighlightLayer() {
    var started = Date.now();
    try { return renderHighlightLayer(); }
    catch (_) { post('highlightDiagnostic', { stage: 'paint', failed: true }); return false; }
    finally { post('highlightDiagnostic', { stage: 'paint', durationMs: Date.now() - started,
      count: (state.highlightItems || []).length }); }
  }

  function renderHighlightLayer() {
    if (!document.body) return false;
    applyPendingRuleStyles();
    // Build the chapter text index once after rule wrappers have been applied.
    // Bionic reading splits text into many nodes, so rebuilding this index for
    // every saved highlight made chapter redraw cost grow with both node and
    // highlight counts.
    var chapterTextIndex = state.highlightItems.length || state.ttsHighlight ||
      state.searchHighlight || state.dictionarySelection ? textIndex() : null;
    var layer = annotationLayer('lumi-highlight-layer');
    var underlineLayer = annotationLayer('lumi-underline-layer');
    // Keep geometry reads together. Inserting each mark before measuring the
    // next one forces the browser to lay out the page repeatedly.
    layer.pending = document.createDocumentFragment();
    underlineLayer.pending = document.createDocumentFragment();
    if (window.CSS && CSS.highlights) {
      Array.from(CSS.highlights.keys()).forEach(function (key) {
        if (String(key).indexOf('lumi-rule-') === 0) CSS.highlights.delete(key);
      });
    }
    var oldRuleStyle = document.getElementById('lumi-rule-highlight-styles');
    if (oldRuleStyle) oldRuleStyle.remove();
    var ruleCss = [];
    (state.highlightItems || []).forEach(function (item, itemIndex) {
      try {
      if (!item) return;
      var range = rangeFromLocators(item.start, item.end, item.exact, chapterTextIndex);
      if (!range && !item.start && item.exact) {
        var quote = Object.assign({}, item.start || {}, { exact: item.exact });
        range = quoteRange(quote, chapterTextIndex);
      }
      if (!range) return;
      var color = /^#[0-9a-f]{6,8}$/i.test(item.color || '') ? item.color : '#66ffeb3b';
      if (item.noteKey) {
        var lines = textRectsForRange(range);
        var last = lines[lines.length - 1];
        if (last) {
          var origin = layer.getBoundingClientRect();
          var scale = layer.offsetWidth ? origin.width / layer.offsetWidth : 1;
          var verticalNote = /vertical|sideways/.test(state.writingMode);
          var badge = document.createElement('span');
          badge.className = 'lumi-highlight-block lumi-note-marker';
          badge.dataset.noteKey = item.noteKey;
          badge.style.left = ((verticalNote ? last.left : last.right) - origin.left) / (scale || 1) + 'px';
          badge.style.top = ((verticalNote ? last.bottom : last.top) - origin.top) / (scale || 1) + 'px';
          badge.style.width = '14px';
          badge.style.height = '14px';
          badge.style.opacity = '.58';
          badge.style.color = getComputedStyle(document.body).color;
          badge.innerHTML = '<svg width="14" height="14" viewBox="0 0 16 16" stroke="currentColor" fill="none" stroke-width="1.3"><path d="M2 2H14V11H8L5 14V11H2Z M4 5H12 M4 8H10"/></svg>';
          layer.pending.appendChild(badge);
        }
      }
      if (item.type === 'frame') {
        appendHighlightRange(layer, range, color.slice(0, 7) + '19', 'note-frame',
          color.slice(0, 7) + 'd2', state.annotationGeometry);
        return;
      }
      if (item.ruleStyle) {
        var style = item.ruleStyle;
        var hasRuleColor = /^#[0-9a-f]{6,8}$/i.test(style.textColor || '');
        var hasMarkColor = /^#[0-9a-f]{6,8}$/i.test(style.highlightColor || '');
        var ruleColor = hasRuleColor ? style.textColor : null;
        var markColor = hasMarkColor ? style.highlightColor : color;
        var markFillColor = markColor;
        var markHex = /^#([0-9a-f]{6})([0-9a-f]{2})?$/i.exec(markColor || '');
        if (markHex) {
          var rgb = markHex[1];
          markFillColor = 'rgba(' + parseInt(rgb.slice(0, 2), 16) + ',' +
            parseInt(rgb.slice(2, 4), 16) + ',' + parseInt(rgb.slice(4, 6), 16) + ',.34)';
        }
        if (window.CSS && CSS.highlights && window.Highlight) {
          var name = 'lumi-rule-' + itemIndex;
          var declarations = [];
          if (ruleColor) declarations.push('color:' + ruleColor);
          if (declarations.length) {
            CSS.highlights.set(name, new Highlight(range));
            ruleCss.push('::highlight(' + name + '){' + declarations.join(';') + '}');
          }
          if (style.highlightMode !== 2) {
            appendHighlightRange(layer, range, markFillColor, null,
              style.highlightMode === 1 ? markColor : null, state.annotationGeometry);
          }
          if (item.type === 'underline') {
            appendUnderlineRange(underlineLayer, range, markColor, style.underlineMode, state.annotationGeometry);
          }
        } else {
          if (style.highlightMode !== 2) {
            appendHighlightRange(layer, range, markFillColor, null,
              style.highlightMode === 1 ? markColor : null, state.annotationGeometry);
          }
          if (item.type === 'underline') {
            appendUnderlineRange(underlineLayer, range, markColor, style.underlineMode, state.annotationGeometry);
          }
        }
        return;
      }
      if (item.type === 'underline') {
        appendUnderlineRange(underlineLayer, range, color, 3, state.annotationGeometry);
      } else {
        appendHighlightRange(layer, range, color, null, null, state.annotationGeometry);
      }
      } catch (_) { post('highlightDiagnostic', { stage: 'item', failed: true }); }
    });
    if (ruleCss.length) {
      var ruleStyleElement = document.createElement('style');
      ruleStyleElement.id = 'lumi-rule-highlight-styles';
      ruleStyleElement.textContent = ruleCss.join('\n');
      (document.head || document.documentElement).appendChild(ruleStyleElement);
    }
    if (state.ttsHighlight) {
      var tts = state.ttsHighlight;
      var ttsRange = rangeAtOffsets(chapterTextIndex, tts.start, tts.end);
      if (ttsRange && tts.shade) appendHighlightRange(
        layer, ttsRange, tts.shade, 'lumi-tts-highlight-block', null, null, true, 'focus'
      );
      if (ttsRange) appendHighlightRange(
        layer, ttsRange, tts.color, 'lumi-tts-highlight-block', null, null, true, tts.lineBand
      );
    }
    if (state.searchHighlight && state.searchHighlight.exact) {
      var searchRange = quoteRange(state.searchHighlight, chapterTextIndex);
      if (searchRange) appendHighlightRange(
        layer, searchRange, 'rgba(255,193,7,.62)', 'lumi-search-highlight-block'
      );
    }
    if (state.dictionarySelection) {
      var dictionaryRange = rangeFromLocators(
        state.dictionarySelection.start,
        state.dictionarySelection.end,
        state.dictionarySelection.exact,
        chapterTextIndex
      );
      if (dictionaryRange) appendHighlightRange(
        layer, dictionaryRange, 'rgba(255,193,7,.42)', 'lumi-dictionary-selection-block'
      );
    }
    layer.appendChild(layer.pending);
    underlineLayer.appendChild(underlineLayer.pending);
    try { renderGlossLayer(); } catch (_) { post('highlightDiagnostic', { stage: 'gloss', failed: true }); }
    return true;
  }

  // Foreign-language mode: interlinear glosses. Mirrors vocabulary/WordMatcher.kt and
  // ReaderGlossPainter.kt so both renderers gloss the same words the same way.
  var UNSPACED_SCRIPT = /[぀-ヿ㐀-䶿一-鿿฀-๿]/;
  var GLOSS_TOKEN = /[\p{L}\p{N}\p{M}]+(?:['’\-][\p{L}\p{N}\p{M}]+)*/gu;
  var GLOSS_PART_BOUNDARY = / (?=[a-z]{1,5}\.)/;
  var glossKeyCache = null;

  function glossInflections(word) {
    var out = [];
    var w = word.replace(/’/g, "'");
    function add(base) { if (base.length >= 2 && base !== word && out.indexOf(base) < 0) out.push(base); }
    function undouble(stem) {
      var last = stem.charAt(stem.length - 1);
      return stem.length >= 3 && last === stem.charAt(stem.length - 2) && 'aeiouls'.indexOf(last) < 0
        ? stem.slice(0, -1) : null;
    }
    function ends(suffix) { return w.length > suffix.length && w.slice(-suffix.length) === suffix; }
    function stemmed(cut) {
      var stem = w.slice(0, -cut);
      add(stem); add(stem + 'e');
      var u = undouble(stem);
      if (u) add(u);
    }
    if (ends("'s")) add(w.slice(0, -2));
    if (ends("s'")) add(w.slice(0, -1));
    if (w.length < 4) return out;
    if (ends('ies')) add(w.slice(0, -3) + 'y');
    if (ends('ves')) { add(w.slice(0, -3) + 'f'); add(w.slice(0, -3) + 'fe'); }
    if (ends('es')) add(w.slice(0, -2));
    if (ends('s') && !ends('ss')) add(w.slice(0, -1));
    if (ends('ied')) add(w.slice(0, -3) + 'y');
    if (ends('ed')) stemmed(2);
    if (ends('ying')) add(w.slice(0, -4) + 'ie');
    if (ends('ing')) stemmed(3);
    if (ends('ier')) add(w.slice(0, -3) + 'y');
    if (ends('iest')) add(w.slice(0, -4) + 'y');
    if (ends('er')) stemmed(2);
    if (ends('est')) stemmed(3);
    if (ends('ily')) add(w.slice(0, -3) + 'y');
    if (ends('ly')) add(w.slice(0, -2));
    return out;
  }

  function glossKey(value) {
    var text = String(value);
    try { text = text.normalize('NFKC'); } catch (_) {}
    return text.toLowerCase();
  }

  function escapeGlossPattern(part) {
    return part.replace(/[.*+?^$\{\}()|[\]\\]/g, '\\$&');
  }

  function findGlossMatches(text, forms) {
    var result = [];
    var phraseHeads = Object.create(null);
    var unspaced = [];
    Object.keys(forms).forEach(function (form) {
      if (UNSPACED_SCRIPT.test(form)) unspaced.push(form);
      else if (form.indexOf(' ') > 0) {
        var head = form.slice(0, form.indexOf(' '));
        (phraseHeads[head] = phraseHeads[head] || []).push(form);
      }
    });
    Object.keys(phraseHeads).forEach(function (head) {
      phraseHeads[head].sort(function (a, b) { return b.length - a.length; });
    });
    GLOSS_TOKEN.lastIndex = 0;
    var match;
    while ((match = GLOSS_TOKEN.exec(text))) {
      var token = match[0];
      if (UNSPACED_SCRIPT.test(token)) continue;
      var start = match.index;
      var key = glossKey(token);
      var phrases = phraseHeads[key];
      var matchedPhrase = false;
      if (phrases) {
        for (var p = 0; p < phrases.length && !matchedPhrase; p++) {
          var pattern = new RegExp(phrases[p].split(' ').map(escapeGlossPattern).join('\\s+') +
            '(?![\\p{L}\\p{N}])', 'iuy');
          pattern.lastIndex = start;
          var phraseMatch = pattern.exec(text);
          if (phraseMatch) {
            result.push({ start: start, end: start + phraseMatch[0].length, text: forms[phrases[p]] });
            GLOSS_TOKEN.lastIndex = start + phraseMatch[0].length;
            matchedPhrase = true;
          }
        }
      }
      if (matchedPhrase) continue;
      var gloss = forms[key];
      if (gloss == null) {
        var candidates = glossInflections(key);
        for (var c = 0; c < candidates.length && gloss == null; c++) gloss = forms[candidates[c]];
      }
      if (gloss != null) result.push({ start: start, end: start + token.length, text: gloss });
    }
    if (unspaced.length) {
      unspaced.sort(function (a, b) { return b.length - a.length; });
      var taken = result.map(function (r) { return [r.start, r.end]; });
      var lower = text.toLowerCase();
      unspaced.forEach(function (form) {
        var from = 0;
        while (true) {
          var at = lower.indexOf(form, from);
          if (at < 0) break;
          var end = at + form.length;
          var overlaps = taken.some(function (t) { return at < t[1] && end > t[0]; });
          if (!overlaps) { result.push({ start: at, end: end, text: forms[form] }); taken.push([at, end]); }
          from = end;
        }
      });
    }
    result.sort(function (a, b) { return a.start - b.start; });
    return result;
  }

  function glossTextIndex() {
    var blocks = new WeakMap();
    blocks.set(document.body, document.body);
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, {
      acceptNode: function (node) {
        if (node.nodeType === Node.TEXT_NODE) return NodeFilter.FILTER_ACCEPT;
        if (node.matches('script,style,noscript,rt,rp,#lumi-gloss-layer,#lumi-highlight-layer,#lumi-underline-layer')) {
          return NodeFilter.FILTER_REJECT;
        }
        var display = getComputedStyle(node).display;
        if (display === 'none') return NodeFilter.FILTER_REJECT;
        var inline = /^(inline|contents|ruby)$/.test(display);
        blocks.set(node, inline ? blocks.get(node.parentElement) : node);
        return node.matches('br,hr') ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
      }
    });
    var nodes = [];
    var text = '';
    var previousBlock = null;
    var node;
    while ((node = walker.nextNode())) {
      if (node.nodeType !== Node.TEXT_NODE) { previousBlock = null; continue; }
      var value = node.nodeValue;
      if (!value.length) continue;
      var block = blocks.get(node.parentElement);
      // Separate paragraphs and explicit breaks without splitting words across inline markup.
      if (nodes.length && block !== previousBlock) text += '\u0000';
      nodes.push({ node: node, start: text.length, end: text.length + value.length });
      text += value;
      previousBlock = block;
    }
    return { nodes: nodes, text: text };
  }

  function glossRangeLocator(index) {
    var nodes = index.nodes;
    return function (start, end) {
      var low = 0, high = nodes.length - 1, found = -1;
      while (low <= high) {
        var mid = (low + high) >> 1;
        if (nodes[mid].end <= start) low = mid + 1;
        else if (nodes[mid].start > start) high = mid - 1;
        else { found = mid; break; }
      }
      if (found < 0) return null;
      var startInfo = nodes[found];
      var endInfo = startInfo;
      for (var i = found; i < nodes.length && nodes[i].start < end; i++) endInfo = nodes[i];
      if (end > endInfo.end) return null;
      var range = document.createRange();
      range.setStart(startInfo.node, start - startInfo.start);
      range.setEnd(endInfo.node, end - endInfo.start);
      return range;
    };
  }

  function fitGlossText(text, available, measure) {
    if (available <= 0 || !text) return '';
    if (measure(text) <= available) return text;
    var parts = text.split(GLOSS_PART_BOUNDARY);
    for (var count = parts.length - 1; count >= 1; count--) {
      var candidate = parts.slice(0, count).join(' ');
      if (measure(candidate) <= available) return candidate;
    }
    var first = parts[0] || text;
    var low = 0, high = first.length;
    while (low < high) {
      var mid = (low + high + 1) >> 1;
      if (measure(first.slice(0, mid) + '…') <= available) low = mid; else high = mid - 1;
    }
    if (low > 0 && /[\uD800-\uDBFF]/.test(first.charAt(low - 1))) low--;
    if (low > 0) return first.slice(0, low).replace(/\s+$/, '') + '…';
    return String.fromCodePoint(first.codePointAt(0));
  }

  function renderGlossLayer() {
    var old = document.getElementById('lumi-gloss-layer');
    var style = state.glossStyle;
    var forms = state.glossForms;
    var vertical = state.writingMode.indexOf('vertical') === 0 || state.writingMode.indexOf('sideways') === 0;
    if (!style || !(style.bandPx > 0) || !forms || vertical || state.fixed || !document.body) {
      if (old) old.remove();
      return;
    }
    var index = glossTextIndex();
    var matches = findGlossMatches(index.text, forms);
    if (!matches.length) { if (old) old.remove(); return; }
    var layer = annotationLayer('lumi-gloss-layer');
    var layerRect = layer.getBoundingClientRect();
    var scaleX = layer.offsetWidth > 0 ? layerRect.width / layer.offsetWidth : 1;
    var scaleY = layer.offsetHeight > 0 ? layerRect.height / layer.offsetHeight : scaleX;
    if (!isFinite(scaleX) || scaleX <= 0) scaleX = 1;
    if (!isFinite(scaleY) || scaleY <= 0) scaleY = scaleX;
    // Text zoom also scales overlay text: calibrate canvas measurement against the DOM once.
    var fontPx = Number(style.fontPx) || 10;
    var probe = document.createElement('lumi-gloss');
    probe.style.fontSize = fontPx + 'px';
    probe.style.visibility = 'hidden';
    probe.textContent = 'Mmmmmmmmmm释义';
    layer.appendChild(probe);
    var canvas = document.createElement('canvas').getContext('2d');
    canvas.font = fontPx + 'px sans-serif';
    var probeWidth = canvas.measureText(probe.textContent).width;
    var probeRect = probe.getBoundingClientRect();
    var zoom = probeWidth > 0 ? (probeRect.width / scaleX) / probeWidth : 1;
    var glossHeight = probeRect.height / scaleY;
    probe.remove();
    if (!isFinite(zoom) || zoom <= 0) zoom = 1;
    var measure = function (value) { return canvas.measureText(value).width * zoom; };
    var locate = glossRangeLocator(index);
    var gap = Number(style.gapPx) || 2;
    var paged = state.flow === 'paginated';
    var inset = readerBox();
    var pageStep = Math.max(1, state.pageStep);
    var items = [];
    matches.forEach(function (m) {
      var range = locate(m.start, m.end);
      if (!range) return;
      var rects = textRectsForRange(range);
      if (!rects.length) return;
      var rect = rects[0];
      var block = range.startContainer.parentElement;
      while (block && block !== document.body && getComputedStyle(block).display.indexOf('inline') === 0) {
        block = block.parentElement;
      }
      var blockRect = block ? block.getBoundingClientRect() : rect;
      var left = (rect.left - layerRect.left) / scaleX;
      var right = (rect.right - layerRect.left) / scaleX;
      var top = (rect.bottom - layerRect.top) / scaleY + gap;
      var limit = (Math.min(blockRect.right, rect.left + state.viewportWidth) - layerRect.left) / scaleX + 12;
      // A fragmented paragraph's bounding box can span several columns. Use the
      // word's column in layer coordinates, which stay stable when the page turns.
      var column = paged ? Math.floor((left + right) / 2 / pageStep) : 0;
      if (paged) {
        limit = Math.min(limit, (column + 1) * pageStep - inset.right);
        if (top + glossHeight > state.viewportHeight - inset.bottom) return;
      }
      items.push({
        column: column, left: left, right: right, top: top, limit: limit,
        text: m.text
      });
    });
    items.sort(function (a, b) { return (a.column - b.column) || (a.top - b.top) || (a.left - b.left); });
    var fragment = document.createDocumentFragment();
    items.forEach(function (item, i) {
      var next = items[i + 1];
      var sameLine = next && next.column === item.column && Math.abs(next.top - item.top) < 2 &&
        next.left > item.left && next.left < item.limit;
      var limit = sameLine ? next.left - gap * 2 : item.limit;
      limit = Math.min(Math.max(limit, item.right), item.limit);
      var available = limit - item.left;
      var text = fitGlossText(item.text, available, measure);
      if (!text) return;
      var width = measure(text);
      var element = document.createElement('lumi-gloss');
      element.textContent = text;
      element.style.left = item.left + 'px';
      element.style.top = item.top + 'px';
      element.style.maxWidth = Math.max(available, width) + 'px';
      element.style.overflow = 'hidden';
      if (width > available) {
        element.style.transformOrigin = 'left center';
        element.style.transform = 'scaleX(' + (available / width) + ')';
      }
      element.style.fontSize = fontPx + 'px';
      element.style.color = String(style.color || 'rgba(0,0,0,.6)');
      fragment.appendChild(element);
    });
    layer.appendChild(fragment);
  }

  function setGlosses(forms, style) {
    var nextForms = forms && typeof forms === 'object' ? Object.assign(Object.create(null), forms) : null;
    var nextStyle = style && typeof style === 'object' && style.bandPx > 0 ? style : null;
    var key = JSON.stringify([nextStyle, nextForms]);
    if (key === glossKeyCache) return true;
    glossKeyCache = key;
    state.glossForms = nextForms;
    state.glossStyle = nextStyle;
    if (!document.body || !state.ready) return true;
    try { renderGlossLayer(); } catch (_) { post('highlightDiagnostic', { stage: 'gloss', failed: true }); }
    return true;
  }

  function setHighlights(items, geometry) {
    items = Array.isArray(items) ? items : [];
    // Geometry only repaints the highlight layer; it never joins the layout key below.
    var nextGeometry = annotationGeometry(geometry);
    var key = JSON.stringify([items, nextGeometry]);
    if (key === highlightItemsKey) return true;
    state.annotationGeometry = nextGeometry;
    var nextLayoutKey = JSON.stringify(items.filter(function (item) {
      return item && item.ruleStyle && (
        Number(item.ruleStyle.fontWeight) >= 600 ||
        item.ruleStyle.italic === true ||
        !!item.ruleStyle.fontFamily
      );
    }));
    var layoutChanged = ruleLayoutKey !== nextLayoutKey;
    ruleLayoutKey = nextLayoutKey;
    highlightItemsKey = key;
    state.highlightItems = items;
    // Geometry and paint changes leave the same inline text nodes in place.
    ruleStylesDirty = ruleStylesDirty || layoutChanged || !(window.CSS && CSS.highlights && window.Highlight);
    if (!state.ready) {
      // Start font loading now, but wait for real column dimensions to paint marks.
      applyPendingRuleStyles();
      return true;
    }
    if (layoutChanged && !state.paginating) {
      state.pendingLocator = currentLocator();
      paginate(state.total > 1 ? state.page / (state.total - 1) : 0);
      return true;
    }
    return rebuildHighlightLayer();
  }

  // Highlight layers are pointer-transparent. Resolve a short tap back to the
  // saved annotation range so the native reader can open its annotation menu.
  function annotationAtPoint(x, y) {
    var badges = document.querySelectorAll('.lumi-note-marker');
    var keys = [];
    for (var n = 0; n < badges.length; n++) {
      var bounds = badges[n].getBoundingClientRect();
      if (x >= bounds.left - 5 && x <= bounds.right + 5 && y >= bounds.top - 5 && y <= bounds.bottom + 5)
        keys.push(badges[n].dataset.noteKey);
    }
    if (keys.length) return { noteKeys: keys };
    if (!isScrollContentPoint(y)) return null;
    var items = state.highlightItems || [];
    if (!items.length) return null;
    var index = null;
    var caret = document.caretRangeFromPoint ? document.caretRangeFromPoint(x, y) : null;
    var position = -1;
    var hitSlop = 2;
    function rectContains(rect) {
      return x >= rect.left - hitSlop && x <= rect.right + hitSlop &&
        y >= rect.top - hitSlop && y <= rect.bottom + hitSlop;
    }
    for (var i = 0; i < items.length; i++) {
      var item = items[i];
      if (!item || !item.exact) continue;
      // Rule styling follows normal reader taps. A style snapshot alone does
      // not identify a rule: manual underlines carry one too.
      if (item.generatedByRule === true) continue;
      if (!index) {
        index = textIndex();
        if (caret) position = textOffsetForBoundary(index, caret.startContainer, caret.startOffset);
      }
      var start = item.start && Number(item.start.textPosition);
      var end = item.end && Number(item.end.textPosition);
      var range = rangeFromLocators(item.start, item.end, item.exact, index) ||
        (!item.start ? quoteRange({ exact: item.exact }, index) : null);
      // A transformed/fixed-layout document can expose a caret one glyph away
      // from the painted highlight. Trust the actual range geometry first.
      if (range) {
        var rects = range.getClientRects();
        for (var r = 0; r < rects.length; r++) {
          if (rectContains(rects[r])) return item;
        }
      }
      if (isFinite(position) && isFinite(start) && isFinite(end) &&
          position >= start && position < end) return item;
      // Locators may have stale quote metadata after a publisher text rewrite.
      // The stored text positions still provide a useful range for hit testing.
      if (!range && isFinite(start) && isFinite(end) && end > start) {
        range = rangeAtOffsets(index, start, end);
      }
      if (!range) continue;
      var rects = range.getClientRects();
      for (var r = 0; r < rects.length; r++) {
        if (rectContains(rects[r])) return item;
      }
    }
    return null;
  }

  function postAnnotationSelection(item, x, y) {
    if (item && item.noteKeys) {
      post('noteMarker', { keys: item.noteKeys, x: x / viewportWidth(), y: y / viewportHeight() });
      return true;
    }
    var range = rangeFromLocators(item.start, item.end, item.exact) ||
      quoteRange(Object.assign({}, item.start || {}, { exact: item.exact }));
    if (!range) return false;
    var rects = Array.prototype.slice.call(range.getClientRects()).filter(function (rect) {
      return rect.width > 0 && rect.height > 0 && rect.right > 0 && rect.left < viewportWidth() &&
        rect.bottom > 0 && rect.top < viewportHeight();
    });
    var bounds = rects.length ? {
      left: Math.min.apply(null, rects.map(function (rect) { return rect.left; })),
      right: Math.max.apply(null, rects.map(function (rect) { return rect.right; })),
      top: Math.min.apply(null, rects.map(function (rect) { return rect.top; })),
      bottom: Math.max.apply(null, rects.map(function (rect) { return rect.bottom; }))
    } : { left: x - 1, right: x + 1, top: y - 1, bottom: y + 1 };
    post('selection', {
      text: item.exact,
      start: item.start || {},
      end: item.end || {},
      x: (bounds.left + bounds.right) / 2,
      y: (bounds.top + bounds.bottom) / 2,
      left: bounds.left,
      right: bounds.right,
      top: bounds.top,
      bottom: bounds.bottom,
      annotationOnly: true,
      pixelRatio: Math.max(1, window.devicePixelRatio || 1)
    });
    return true;
  }

  function followTtsHighlight() {
    if (state.flow !== 'scrolled' || state.fixed || !state.ttsHighlight ||
        state.ttsFollowSuspended || ttsManualScrollPending) return;
    var tts = state.ttsHighlight;
    var range = rangeAtOffsets(textIndex(), tts.start, tts.end);
    if (!range) return;
    var rects = Array.prototype.filter.call(range.getClientRects(), function (rect) {
      return rect.width > 0 && rect.height > 0;
    });
    if (!rects.length) return;
    var first = rects[0];
    var last = rects[rects.length - 1];
    var bottom = Math.max(1, viewportHeight() - 104);
    if (last.bottom > bottom || first.top < 0) {
      var targetBottom = last.bottom - first.top > bottom ? first.bottom : last.bottom;
      window.scrollBy(0, targetBottom - bottom);
    }
  }

  function isTtsRangeVisible(start, end) {
    if (state.flow !== 'scrolled' || !state.configured || state.paginating ||
        scrollChapterTurnPending) return null;
    var index = textIndex();
    if (start < 0 || end <= start || end > index.text.length) return null;
    var range = rangeAtOffsets(index, start, end);
    if (!range) return null;
    var inset = scrollContentInsets();
    var top = readerBox().top + inset.top;
    var bottom = viewportHeight() - inset.bottom;
    var right = viewportWidth();
    return Array.prototype.some.call(range.getClientRects(), function (rect) {
      return rect.width > 0 && rect.height > 0 && rect.bottom > top && rect.top < bottom &&
        rect.right > 0 && rect.left < right;
    });
  }

  function scheduleTtsScrollSettled() {
    if (!ttsManualScrollPending || ttsManualScrollDragging) return;
    clearTimeout(ttsScrollSettleTimer);
    var y = window.scrollY;
    ttsScrollSettleTimer = setTimeout(function () {
      if (ttsManualScrollDragging || scrollChapterTurnPending) return;
      if (window.scrollY !== y) {
        scheduleTtsScrollSettled();
        return;
      }
      ttsManualScrollPending = false;
      post('manualScrollSettled', { characterOffset: currentLocator().textPosition });
    }, 100);
  }

  function setTtsHighlight(start, end, color, follow, lineBand, focus) {
    if (start == null && end == null && !state.ttsHighlight) return true;
    var previousKey = JSON.stringify(state.ttsHighlight);
    var index = textIndex();
    var normalizedStart = Number(start);
    var normalizedEnd = Number(end);
    var normalizedColor = String(color || '');
    if (!isFinite(normalizedStart) || !isFinite(normalizedEnd) ||
        normalizedStart < 0 || normalizedEnd <= normalizedStart ||
        normalizedEnd > index.text.length ||
        !/^#[0-9a-f]{6,8}$/i.test(normalizedColor)) {
      state.ttsHighlight = null;
    } else {
      if (typeof focus === "string" && /^#[0-9a-f]{8}$/i.test(focus) && focus.slice(-2) !== "00") {
        var rgb = getComputedStyle(document.body).color.match(/[0-9]+/g);
        if (rgb && rgb.length >= 3) {
          var lightText = rgb[0] * 0.2126 + rgb[1] * 0.7152 + rgb[2] * 0.0722 > 150;
          focus = (lightText ? '#000000' : '#ffffff') + focus.slice(-2);
        }
      }
      state.ttsHighlight = {
        start: Math.floor(normalizedStart),
        end: Math.floor(normalizedEnd),
        color: normalizedColor,
        lineBand: lineBand === true,
        shade: typeof focus === "string" && /^#[0-9a-f]{8}$/i.test(focus) && focus.slice(-2) !== "00" ? focus : null
      };
    }
    if (previousKey === JSON.stringify(state.ttsHighlight)) {
      if (follow) followTtsHighlight();
      return true;
    }
    var rebuilt = rebuildHighlightLayer();
    if (follow) followTtsHighlight();
    return rebuilt;
  }

  function clearDocumentSelection() {
    readerOwnsSelectionHandles = false;
    clearTimeout(selectionDispatchTimer);
    var selection = window.getSelection && window.getSelection();
    if (!selection) return false;
    var hadSelection = !selection.isCollapsed && selection.rangeCount > 0;
    if (!hadSelection) return false;
    var windowX = window.pageXOffset || 0;
    var windowY = window.pageYOffset || 0;
    var scrollRoot = document.scrollingElement || document.documentElement || document.body;
    var rootX = scrollRoot ? scrollRoot.scrollLeft : 0;
    var rootY = scrollRoot ? scrollRoot.scrollTop : 0;
    if (selection.removeAllRanges) selection.removeAllRanges();
    else if (selection.empty) selection.empty();
    var restoreSelectionScroll = function () {
      if (scrollRoot) {
        scrollRoot.scrollLeft = rootX;
        scrollRoot.scrollTop = rootY;
      }
      if (window.scrollTo) window.scrollTo(windowX, windowY);
    };
    restoreSelectionScroll();
    if (window.requestAnimationFrame) window.requestAnimationFrame(restoreSelectionScroll);
    return hadSelection;
  }

  function setDictionarySelection(start, end, exact) {
    if ((!start || !end) && !state.dictionarySelection) return true;
    state.dictionarySelection = start && end ? { start: start, end: end, exact: exact } : null;
    rebuildHighlightLayer();
    if (state.dictionarySelection) clearDocumentSelection();
    return true;
  }

  function interactiveFromTarget(target) {
    if (!target || !target.closest) return null;
    return target.closest(
      'a[href],area[href],button,input,select,textarea,label,summary,img[usemap],img[ismap],' +
      '[contenteditable=""],[contenteditable="true"],[role="button"],[role="link"],' +
      '[role="checkbox"],[role="menuitem"],[role="radio"],[role="switch"],[role="tab"],' +
      '[onclick],[ondblclick],[onmousedown],[onmouseup],[ontouchstart],[ontouchend]'
    );
  }

  function previewImageFromTarget(target) {
    if (!target || !target.closest) return null;
    var image = target.closest('img,image,svg');
    if (image) return image;
    // A publisher may put a transparent caption/link layer over the illustration.
    return target.matches && target.matches('picture,a') && target.querySelector ?
      target.querySelector('img,image,svg') : null;
  }

  function previewImageAt(target, x, y) {
    if (!isScrollContentPoint(y) && !(target && target.closest &&
        target.closest('[data-lumi-bleed="horizontal-top"]'))) return null;
    var image = previewImageFromTarget(target);
    if (image) {
      var bounds = image.getBoundingClientRect();
      if (x >= bounds.left && x <= bounds.right && y >= bounds.top && y <= bounds.bottom) return image;
    }
    var layers = document.elementsFromPoint ? document.elementsFromPoint(x, y) : [];
    for (var i = 0; i < layers.length; i++) {
      if (layers[i] === document.body || layers[i] === document.documentElement) continue;
      image = previewImageFromTarget(layers[i]);
      if (!image) continue;
      var rect = image.getBoundingClientRect();
      if (x >= rect.left && x <= rect.right && y >= rect.top && y <= rect.bottom) return image;
    }
    return null;
  }

  function imageFromTarget(target) {
    var image = previewImageFromTarget(target);
    if (!image) return null;
    var isCoverMedia = image.getAttribute('data-lumi-cover-media') === 'true';
    if ((!isCoverMedia && interactiveFromTarget(image)) || image.hasAttribute('usemap') || image.hasAttribute('ismap')) return null;
    return image;
  }

  function imagePreviewSource(image) {
    var tag = String(image.localName || '').toLowerCase();
    if (tag === 'svg') {
      var embedded = image.querySelectorAll('image');
      if (embedded.length === 1) return imagePreviewSource(embedded[0]);
      return 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(new XMLSerializer().serializeToString(image));
    }
    var source = image.currentSrc || (typeof image.src === 'string' ? image.src : '') ||
      image.getAttribute('src') || image.getAttribute('href') || image.getAttribute('xlink:href') || '';
    if (!String(source).trim()) return '';
    try { return new URL(source, document.baseURI).href; } catch (_) { return String(source).trim(); }
  }

  function postImagePreview(image) {
    if (!image) return false;
    var source = imagePreviewSource(image);
    if (!source) return false;
    var bounds = image.getBoundingClientRect();
    var width = viewportWidth();
    var height = viewportHeight();
    var left = Math.max(0, Math.min(width, bounds.left));
    var right = Math.max(left, Math.min(width, bounds.right));
    var top = Math.max(0, Math.min(height, bounds.top));
    var bottom = Math.max(top, Math.min(height, bounds.bottom));
    post('image', {
      source: source,
      alt: String(image.getAttribute('alt') || ''),
      left: left,
      top: top,
      right: right,
      bottom: bottom,
      naturalWidth: Math.max(0, image.naturalWidth || 0),
      naturalHeight: Math.max(0, image.naturalHeight || 0),
      pixelRatio: Math.max(1, window.devicePixelRatio || 1)
    });
    return true;
  }

  function cancelImageLongPress() {
    clearTimeout(imageLongPressTimer);
    imageLongPressTimer = 0;
    imageLongPressTarget = null;
  }

  function beginImageLongPress(image) {
    cancelImageLongPress();
    if (!image || duokanImageNote(image)) return;
    imageLongPressTarget = image;
    imageLongPressTimer = setTimeout(function () {
      var target = imageLongPressTarget;
      imageLongPressTimer = 0;
      imageLongPressTarget = null;
      if (target && postImagePreview(target)) {
        imageLongPressTriggered = true;
        clearDocumentSelection();
        state.suppressClickUntil = Date.now() + 700;
      }
    }, 520);
  }

  function semanticTokens(element) {
    if (!element || !element.getAttribute) return '';
    var epubType = element.getAttribute('epub:type') || '';
    try {
      epubType += ' ' + (element.getAttributeNS('http://www.idpf.org/2007/ops', 'type') || '');
    } catch (_) {}
    return (epubType + ' ' + (element.getAttribute('role') || '') + ' ' +
      (element.getAttribute('rel') || '') + ' ' + (element.getAttribute('type') || '')).toLowerCase();
  }

  function hasFootnoteSemantics(element, reference) {
    var tokens = semanticTokens(element);
    if (reference && /(^|\s)(noteref|doc-noteref)(\s|$)/.test(tokens)) return true;
    if (!reference && /(^|\s)(footnote|endnote|rearnote|doc-footnote|doc-endnote)(\s|$)/.test(tokens)) return true;
    return false;
  }

  function hasFootnoteHint(value) {
    var candidate = String(value || '');
    return /(^|[\s_#./-])(footnotes?|endnotes?|rearnotes?|notes?|fn|en)([\s_./-]|\d|$)/i.test(candidate) ||
      /(?:footnotebookmark|duokan[-_]footnote|jzyy_[a-z0-9_-]+)/i.test(candidate);
  }

  function isFootnoteBacklinkHint(value) {
    return /footnotebookmark[-_]?(?:start|back)/i.test(String(value || ''));
  }

  function hasFootnoteMarkerLabel(anchor) {
    var label = String(anchor.textContent || '').replace(/\s+/g, '');
    if (!label || label.length > 16) return false;
    if (/^(?:[\[［【〔](?:[0-9０-９]{1,3}|[*＊]{1,3})[\]］】〕])+$/.test(label)) return true;
    if (/^[*＊]{1,3}$/.test(label)) return true;
    return /^[①-⑳]$/.test(label);
  }

  function decodedFragment(url) {
    var fragment = String(url && url.hash || '').replace(/^#/, '');
    if (!fragment) return '';
    try { return decodeURIComponent(fragment); } catch (_) { return fragment; }
  }

  function isSameDocumentLink(anchor, url) {
    var rawHref = String(anchor && anchor.getAttribute && anchor.getAttribute('href') || '').trim();
    // Logical chapters carry a <base> pointing at their physical EPUB document so that
    // images and styles still resolve correctly. A fragment-only href therefore has a
    // different absolute pathname from location.pathname, even though its target lives
    // in this DOM. Preserve the source href distinction before comparing absolute URLs.
    if (rawHref.charAt(0) === '#') return true;
    return !!url && url.origin === location.origin && url.pathname === location.pathname &&
      url.search === location.search;
  }

  function footnoteTarget(documentValue, fragment) {
    if (!documentValue || !fragment) return null;
    var target = documentValue.getElementById(fragment);
    if (target) return target;
    var named = documentValue.getElementsByName ? documentValue.getElementsByName(fragment) : [];
    return named && named.length ? named[0] : null;
  }

  function isFootnoteReference(anchor) {
    if (!anchor || !anchor.href || hasFootnoteSemantics(anchor, false)) return false;
    var url;
    try { url = new URL(anchor.href, document.baseURI); } catch (_) { return false; }
    var fragment = decodedFragment(url);
    if (!fragment) return false;
    // Duokan footnote bodies link back to the source marker via *_start_*.
    if (isFootnoteBacklinkHint(fragment)) return false;
    if (/^jz_[a-z0-9_-]+$/i.test(anchor.id || '') && /^jzyy_[a-z0-9_-]+$/i.test(fragment)) return false;
    // Match the numbered anchor pair without treating ordinary superscript links as notes.
    var numberedNote = /^(wz|wzyy)_([0-9]+_[0-9]+)$/i.exec(anchor.id || '');
    if (numberedNote) {
      var prefix = numberedNote[1].toLowerCase();
      var targetId = fragment.toLowerCase();
      if (prefix === 'wz' && targetId === 'wzyy_' + numberedNote[2]) return true;
      if (prefix === 'wzyy' && targetId === 'wz_' + numberedNote[2]) return false;
    }
    if (hasFootnoteSemantics(anchor, true)) return true;
    if (hasFootnoteMarkerLabel(anchor)) return true;
    if (hasFootnoteHint(anchor.className) || hasFootnoteHint(anchor.id) ||
        hasFootnoteHint(anchor.getAttribute('title')) || hasFootnoteHint(fragment)) return true;
    var sameDocument = isSameDocumentLink(anchor, url);
    var target = sameDocument ? footnoteTarget(document, fragment) : null;
    if (target && (hasFootnoteSemantics(target, false) ||
        hasFootnoteSemantics(target.closest && target.closest('aside,li,section,div'), false))) return true;
    return !!(anchor.closest && anchor.closest('sup') && hasFootnoteHint(fragment));
  }

  /**
   * 给注释引用里的图标打标记，让它们按行内小图排版（CSS 依赖 `data-lumi-footnote-marker`）。
   * 出版社把这些"注"字小图当普通插图（常见 72px），页面的块级图片规则会把它们推到单独
   * 一行并放大，表现为"注释图标位置不对"。
   */
  function duokanImageNote(target) {
    var image = target && target.closest ? target.closest('img.duokan-footnote') : null;
    // A linked image uses the link's rich note body. Ordinary image alt labels
    // are never promoted to notes, nor is alt interpreted as executable HTML.
    return image && !image.closest('a[href]') && String(image.getAttribute('alt') || '').trim() ? image : null;
  }

  function weReadFootnote(target) {
    var marker = target && target.closest ? target.closest('span.reader_footer_note[data-wr-footernote]') : null;
    return marker && !marker.closest('a[href]') && marker.getAttribute('data-wr-footernote').trim() ? marker : null;
  }

  function markFootnoteMarkers() {
    if (!document.body) return;
    var notes = document.body.querySelectorAll('img.duokan-footnote');
    for (var n = 0; n < notes.length; n++) {
      if (duokanImageNote(notes[n])) notes[n].setAttribute('data-lumi-footnote-marker', 'true');
    }
    var markers = document.body.querySelectorAll('span.reader_footer_note[data-wr-footernote]');
    for (var m = 0; m < markers.length; m++) {
      var marker = markers[m];
      if (!weReadFootnote(marker)) continue;
      marker.setAttribute('data-lumi-footnote-ref', 'true');
      marker.setAttribute('role', 'button');
      marker.setAttribute('tabindex', '0');
      if (!marker.hasAttribute('aria-label')) marker.setAttribute('aria-label', 'Note');
    }
    var anchors = document.body.querySelectorAll('a[href]');
    for (var i = 0; i < anchors.length; i++) {
      var anchor = anchors[i];
      if (anchor.getAttribute('data-lumi-footnote-ref') === 'true') continue;
      if (!isFootnoteReference(anchor)) continue;
      anchor.setAttribute('data-lumi-footnote-ref', 'true');
      var images = anchor.querySelectorAll('img');
      for (var j = 0; j < images.length; j++) {
        if (images[j].getAttribute('data-lumi-footnote-illustration') === 'true') {
          images[j].removeAttribute('data-lumi-footnote-marker');
        } else {
          images[j].setAttribute('data-lumi-footnote-marker', 'true');
        }
      }
    }
  }

  function sameDocumentFootnoteUrl(anchor) {
    var url;
    try { url = new URL(anchor.href, document.baseURI); } catch (_) { return null; }
    if (isSameDocumentLink(anchor, url)) return url;
    // An explicit link to the physical chapter may already have its target in this TOC slice.
    var base = new URL(document.baseURI);
    return url.origin === base.origin && url.pathname === base.pathname && url.search === base.search &&
      footnoteTarget(document, decodedFragment(url)) ? url : null;
  }

  /**
   * 注释正文候选块，按文档顺序：
   * 1. 语义上明确标注为注释/尾注的块级元素（`<aside epub:type="footnote">` 等）；
   * 2. 同文档注释引用所指向的正文块 —— 覆盖"段首行内锚点"形态
   *    （`<p class="zs"><a id="id1a">〔1〕</a>注释正文…</p>`），这类段落没有注释语义、
   *    只靠 class 是认不出来的，之前就会一直留在正文里。
   */
  function footnoteBodyCandidates() {
    var result = [];
    if (!document.body) return result;
    var nodes = document.body.querySelectorAll('aside,section,div,blockquote,li,dd,dt,p,td');
    for (var i = 0; i < nodes.length; i++) {
      if (hasFootnoteSemantics(nodes[i], false)) result.push(nodes[i]);
    }
    var anchors = document.body.querySelectorAll('a[href]');
    for (var a = 0; a < anchors.length; a++) {
      var url = sameDocumentFootnoteUrl(anchors[a]);
      if (!url || !isFootnoteReference(anchors[a])) continue;
      var target = footnoteTarget(document, decodedFragment(url));
      var body = footnoteContentElement(target);
      if (body && result.indexOf(body) < 0) result.push(body);
    }
    return result;
  }

  /**
   * 把同文档的注释"引用"与注释"正文"一一配对。
   *
   * 出版方导出常有错漏：注释正文没有 id，或多个引用指向同一段正文（《一生之敌》就是这样）。
   * 先按 fragment 精确配对，再按文档顺序补配，并把引用 href 改写到配对正文的 id 上，
   * 与阅读器排版引擎（EpubParser.alignFootnoteReferences）的规则保持一致。
   * 跨文档引用不在本文档处理，避免误隐藏其它章节内容。
   */
  function pairSameDocumentFootnoteBodies() {
    var pairs = [];
    if (!document.body) return pairs;
    var references = [];
    var anchors = document.body.querySelectorAll('a[href]');
    for (var a = 0; a < anchors.length; a++) {
      if (sameDocumentFootnoteUrl(anchors[a]) && isFootnoteReference(anchors[a])) references.push(anchors[a]);
    }
    if (!references.length) return pairs;
    var candidates = footnoteBodyCandidates().filter(function (node) {
      // 引用所在的段落不是注释正文；单条注释正文过大时也不当作注释，避免误隐藏整章外壳。
      for (var r = 0; r < references.length; r++) {
        if (node === references[r] || node.contains(references[r])) return false;
      }
      return String(node.textContent || '').length <= 16000;
    });
    if (!candidates.length) return pairs;
    var resolvedBodies = references.map(function (anchor) {
      var fragment = decodedFragment(sameDocumentFootnoteUrl(anchor));
      return footnoteContentElement(footnoteTarget(document, fragment));
    });
    var reservedBodies = new Set(resolvedBodies);
    var used = [];
    for (var i = 0; i < references.length; i++) {
      var anchor = references[i];
      var fragment = decodedFragment(sameDocumentFootnoteUrl(anchor));
      // 注释正文可能是"段首行内锚点"所在的段落，先解析成气泡实际展示的那一块再配对
      var resolved = resolvedBodies[i];
      var body = null;
      if (resolved) {
        for (var c = 0; c < candidates.length; c++) {
          if (used.indexOf(c) < 0 && candidates[c] === resolved) {
            body = candidates[c];
            used.push(c);
            break;
          }
        }
      }
      if (!body) {
        for (var n = 0; n < candidates.length; n++) {
          if (used.indexOf(n) >= 0 || reservedBodies.has(candidates[n])) continue;
          body = candidates[n];
          used.push(n);
          break;
        }
        // href 指错或正文缺 id：补配后把引用改写到该正文，气泡才能取到正确内容。
        if (body && fragment !== body.id) {
          if (!body.id) body.id = 'lumi-footnote-auto-' + (i + 1);
          anchor.setAttribute('href', '#' + body.id);
        }
      }
      if (body) pairs.push({ anchor: anchor, body: body });
    }
    return pairs;
  }

  /**
   * 同文档注释正文改由气泡呈现，正文流里不再重复出现（与阅读器排版引擎一致）。
   * 标记由 CSS `[data-lumi-footnote-body="true"]` 隐藏；气泡克隆内容时会去掉该标记。
   */
  function resolveFootnoteBodies() {
    var pairs = pairSameDocumentFootnoteBodies();
    for (var i = 0; i < pairs.length; i++) {
      pairs[i].body.setAttribute('data-lumi-footnote-body', 'true');
    }
    // Hiding note items alone leaves publisher list padding, borders and even
    // glowing box-shadows at chapter end. Collapse only wrappers made entirely
    // of hidden notes, preserving mixed prose, headings and illustrations.
    for (var p = 0; p < pairs.length; p++) {
      var wrapper = pairs[p].body.parentElement;
      while (wrapper && wrapper !== document.body &&
          /^(div|section|article|aside|blockquote|ol|ul|li|dl|dd|dt)$/.test(wrapper.localName)) {
        var notesOnly = Array.from(wrapper.childNodes).every(function (node) {
          if (node.nodeType === Node.COMMENT_NODE) return true;
          if (node.nodeType === Node.TEXT_NODE) return !node.nodeValue.trim();
          return node.nodeType === Node.ELEMENT_NODE &&
            (node.getAttribute('data-lumi-footnote-body') === 'true' ||
              /^(script|style)$/.test(node.localName));
        });
        if (!notesOnly) break;
        wrapper.setAttribute('data-lumi-footnote-body', 'true');
        wrapper = wrapper.parentElement;
      }
    }
  }

  function closeFootnotePopover(immediate) {
    footnoteRequestSerial++;
    var existing = document.getElementById('lumi-footnote-popover');
    if (!existing) return;
    if (immediate) {
      existing.remove();
      document.documentElement.classList.remove('lumi-footnote-open');
      post('footnotePopover', { visible: false });
      return;
    }
    if (existing.getAttribute('data-state') === 'closing') return;
    existing.setAttribute('data-state', 'closing');
    var removed = false;
    var removePopover = function (event) {
      if (event && event.target !== existing) return;
      if (removed) return;
      removed = true;
      if (existing.isConnected) {
        existing.remove();
        document.documentElement.classList.remove('lumi-footnote-open');
        post('footnotePopover', { visible: false });
      }
    };
    existing.addEventListener('animationend', removePopover);
    window.setTimeout(removePopover, visualMillis(220));
  }

  function createFootnotePopover(anchor) {
    closeFootnotePopover(true);
    var popover = document.createElement('aside');
    popover.id = 'lumi-footnote-popover';
    popover.setAttribute('role', 'dialog');
    popover.setAttribute('aria-modal', 'false');
    popover.setAttribute('aria-label', String(anchor.getAttribute('title') || 'Note'));
    popover.innerHTML = '<div id="lumi-footnote-content"><span id="lumi-footnote-loading" aria-hidden="true"></span></div>';
    document.documentElement.appendChild(popover);
    document.documentElement.classList.add('lumi-footnote-open');
    post('footnotePopover', { visible: true });
    positionFootnotePopover(popover, anchor.getBoundingClientRect());
    window.requestAnimationFrame(function () {
      if (popover.isConnected && popover.getAttribute('data-state') !== 'closing') {
        popover.setAttribute('data-state', 'open');
      }
    });
    return popover;
  }

"""
private const val READER_SCRIPT_PART_3B = """
  function positionFootnotePopover(popover, anchorBounds) {
    if (!popover || !anchorBounds) return;
    var width = viewportWidth();
    var height = viewportHeight();
    var gap = 12;
    var edge = 10;
    var popoverWidth = Math.min(popover.offsetWidth || 280, Math.max(112, width - edge * 2));
    var popoverHeight = popover.offsetHeight || 80;
    var anchorCenter = Math.max(edge, Math.min(width - edge, (anchorBounds.left + anchorBounds.right) / 2));
    var left = Math.max(edge, Math.min(width - popoverWidth - edge, anchorCenter - popoverWidth / 2));
    var roomBelow = height - anchorBounds.bottom - gap;
    var placeBelow = roomBelow >= Math.min(popoverHeight, height * 0.34) || anchorBounds.top < height / 2;
    var top = placeBelow ? anchorBounds.bottom + gap : anchorBounds.top - popoverHeight - gap;
    top = Math.max(edge, Math.min(height - popoverHeight - edge, top));
    popover.style.left = Math.round(left) + 'px';
    popover.style.top = Math.round(top) + 'px';
    popover.style.setProperty('--lumi-footnote-arrow-x', Math.max(18, Math.min(popoverWidth - 18, anchorCenter - left)) + 'px');
    popover.setAttribute('data-placement', placeBelow ? 'below' : 'above');
  }

  function sanitizeFootnoteContent(target) {
    var clone = target.cloneNode(true);
    var removable = clone.querySelectorAll('script,style,link,iframe,frame,object,embed,form,input,textarea,select,button');
    Array.prototype.forEach.call(removable, function (node) { node.remove(); });
    var all = [clone].concat(Array.prototype.slice.call(clone.querySelectorAll('*')));
    all.forEach(function (node) {
      if (!node.removeAttribute) return;
      var tokens = semanticTokens(node);
      if (/(^|\s)(backlink|doc-backlink)(\s|$)/.test(tokens)) {
        node.remove();
        return;
      }
      node.removeAttribute('id');
      node.removeAttribute('class');
      node.removeAttribute('style');
      node.removeAttribute('hidden');
      node.removeAttribute('data-lumi-footnote-body');
      node.removeAttribute('aria-hidden');
      node.removeAttribute('href');
      node.removeAttribute('target');
    });
    var holder = document.createElement('div');
    while (clone.firstChild) holder.appendChild(clone.firstChild);
    return holder;
  }

  // Keep at most one parsed source per WebView. Notes from the same chapter
  // share both an in-flight request and its result, without expanding the slice.
  var footnoteSource = null;
  function loadFootnoteTarget(url, fragment, sameDocument) {
    var current = url.origin === location.origin && url.pathname === location.pathname && url.search === location.search;
    if (sameDocument || current) {
      var local = footnoteTarget(document, fragment);
      if (local || current) return Promise.resolve(local);
      // A fragment-only href may point beyond this TOC slice. Its absolute
      // URL resolves via the session's <base> to the complete XHTML chapter.
    }
    if (url.origin !== location.origin) return Promise.resolve(null);
    var resourceUrl = url.href.replace(/#.*$/, '');
    if (!footnoteSource || footnoteSource.url !== resourceUrl) {
      var job = fetch(resourceUrl, { credentials: 'omit' }).then(function (response) {
        return response.ok ? response.text() : null;
      }).then(function (source) {
        return source ? new DOMParser().parseFromString(source, 'text/html') : null;
      }).catch(function () { return null; });
      footnoteSource = { url: resourceUrl, job: job };
    }
    var entry = footnoteSource;
    return entry.job.then(function (parsed) {
      if (!parsed && footnoteSource === entry) footnoteSource = null;
      return footnoteTarget(parsed, fragment);
    });
  }

  /**
   * 注释正文元素。
   *
   * 有些书（如《毛泽东选集》）的注释正文是"段首行内锚点"：
   * `<p class="zs"><a id="id1a">〔1〕</a>注释正文…</p>`，锚点本身只有编号。
   * 这种情况要取它所在的段落，否则气泡里只有"〔1〕"，看起来就是"注释没有内容"。
   */
  function footnoteContentElement(target) {
    if (!target) return null;
    var tag = String(target.tagName || '').toUpperCase();
    var inline = tag === 'A' || tag === 'SPAN' || tag === 'SUP' || tag === 'EM' ||
      tag === 'I' || tag === 'B' || tag === 'STRONG' || tag === 'FONT' || tag === 'SMALL';
    if (!inline) return target;
    var block = target.closest ? target.closest('p,li,dd,dt,td,blockquote,aside,section,div,figure') : null;
    if (!block || block === target) return target;
    return footnoteLeadingText(block, target) ? block : target;
  }

  /** 锚点之前是否只剩注释编号之类的标记（是则说明整块都是注释正文）。 */
  function footnoteLeadingText(block, node) {
    var walker = document.createTreeWalker(block, NodeFilter.SHOW_TEXT, null);
    var text = '';
    var current;
    while ((current = walker.nextNode())) {
      var relation = current.compareDocumentPosition(node);
      if (relation & Node.DOCUMENT_POSITION_CONTAINS) break;
      if (relation & Node.DOCUMENT_POSITION_FOLLOWING) {
        text += String(current.nodeValue || '');
        continue;
      }
      break;
    }
    return /^[\s\[［【〔(（\]］】〕)）\d０-９*＊①-⑳※注:：.、，,；;]*$/.test(text);
  }

  function showPlainFootnote(marker, text) {
    var popover = createFootnotePopover(marker);
    popover.querySelector('#lumi-footnote-content').textContent = text;
    positionFootnotePopover(popover, marker.getBoundingClientRect());
  }

  function showFootnotePopover(anchor) {
    var url;
    try { url = new URL(anchor.href, document.baseURI); } catch (_) { return Promise.resolve(false); }
    var fragment = decodedFragment(url);
    if (!fragment) return Promise.resolve(false);
    var popover = createFootnotePopover(anchor);
    var requestSerial = footnoteRequestSerial;
    var sameDocumentUrl = sameDocumentFootnoteUrl(anchor);
    return loadFootnoteTarget(url, fragment, !!sameDocumentUrl).then(function (target) {
      // A dismissed or superseded request must not trigger fallback navigation.
      if (requestSerial !== footnoteRequestSerial || !popover.isConnected) return true;
      var body = footnoteContentElement(target);
      if (!body) {
        closeFootnotePopover();
        return false;
      }
      var content = popover.querySelector('#lumi-footnote-content');
      var sanitized = sanitizeFootnoteContent(body);
      content.textContent = '';
      while (sanitized.firstChild) content.appendChild(sanitized.firstChild);
      if (!content.textContent.trim() && !content.querySelector('img,svg,math')) {
        closeFootnotePopover();
        return false;
      }
      positionFootnotePopover(popover, anchor.getBoundingClientRect());
      return true;
    });
  }

  var footnoteTouch = null;
  document.addEventListener('touchstart', function (event) {
    if (event.touches.length === 1) footnoteTouch = null;
    var popover = document.getElementById('lumi-footnote-popover');
    if (popover && !footnoteTouch && event.touches.length === 1) {
      var noteFinger = event.touches[0];
      var insideNote = popover.contains(event.target);
      var content = insideNote && event.target.closest('#lumi-footnote-content');
      footnoteTouch = {
        popover: popover, inside: insideNote, content: content,
        x: noteFinger.clientX, y: noteFinger.clientY, lastY: noteFinger.clientY,
        scrollTop: content ? content.scrollTop : 0, axis: null
      };
    }
    if (footnoteTouch && event.touches.length > 1) footnoteTouch.axis = 'blocked';
    var existingSelection = window.getSelection();
    touchStartedWithSelection = !!(existingSelection && !existingSelection.isCollapsed);
    initialSelectionRangeApplied = touchStartedWithSelection;
    selectionTouchEndTime = 0;
    cancelImageLongPress();
    imageLongPressTriggered = false;
    touchPaging = false;
    pageStageDurationOverride = 0;
    if (footnoteTouch || popover) return;
    touchVelocityX = 0;
    if (event.touches.length !== 1) return;
    var touch = event.touches[0];
    touchStartX = touch.clientX;
    touchStartY = touch.clientY;
    touchLastX = touch.clientX;
    touchStartTime = Date.now();
    touchLastTime = touchStartTime;
    if (state.flow === 'scrolled' && !state.fixed && !scrollChapterTurnPending) {
      resetScrolledChapterDrag(false);
      var boundary = scrollBoundaryState();
      scrollChapterStartedAtTop = boundary.atTop;
      scrollChapterStartedAtBottom = boundary.atBottom;
      scrollChapterDragStartY = touchStartY;
      scrollBookEndPosted = false;
    }
    var initialAnchor = event.target && event.target.closest ?
      event.target.closest('a[href],area[href]') : null;
    // Footnote markers are often tiny images wrapped in an anchor. Let their
    // short tap reach the link handler instead of arming image preview.
    beginImageLongPress(
      initialAnchor && isFootnoteReference(initialAnchor) ? null : previewImageAt(event.target, touch.clientX, touch.clientY)
    );
    if (pageStageActive) {
      settleActivePageStageForInput(true);
      pageStageDurationOverride = visualMillis(state.transition === 'curl' ? 210 : 170);
    }
    touchBaseX = state.flow === 'paginated' ? pageX(state.page) : 0;
  }, { passive: true, capture: true });

  document.addEventListener('touchmove', function (event) {
    if (footnoteTouch) {
      var note = footnoteTouch;
      if (event.touches.length !== 1 || !note.inside || !note.popover.isConnected) {
        event.preventDefault();
        return;
      }
      var finger = event.touches[0];
      var noteDx = Math.abs(finger.clientX - note.x);
      var noteDy = Math.abs(finger.clientY - note.y);
      if (!note.axis && Math.max(noteDx, noteDy) >= 6) {
        note.axis = noteDy > noteDx ? 'vertical' : 'blocked';
      }
      if (!note.axis) return;
      event.preventDefault();
      if (note.axis === 'vertical' && note.content) {
        var limit = note.content.scrollHeight - note.content.clientHeight;
        note.scrollTop = Math.max(0, Math.min(limit, note.scrollTop + note.lastY - finger.clientY));
        note.content.scrollTop = note.scrollTop;
        note.lastY = finger.clientY;
      }
      return;
    }
    if (document.getElementById('lumi-footnote-popover')) { event.preventDefault(); return; }
    if (event.touches.length !== 1) { cancelImageLongPress(); return; }
    var touch = event.touches[0];
    var dx = touch.clientX - touchStartX;
    var dy = touch.clientY - touchStartY;
    if (state.flow === 'scrolled' && !state.fixed && Math.abs(dy) >= 12) {
      autoReadingResumeAfter = Date.now() + 700;
    }
    if (state.flow === 'scrolled' && !state.fixed && !ttsManualScrollDragging && Math.abs(dy) >= 12) {
      // Protect the gesture immediately, before the native follow state reaches this document.
      clearTimeout(ttsScrollSettleTimer);
      ttsManualScrollDragging = true;
      ttsManualScrollPending = true;
      post('manualScroll', {});
    }
    if (Math.abs(dx) >= 12 || Math.abs(dy) >= 12) cancelImageLongPress();
    if (state.flow === 'scrolled' && !state.fixed) {
      if (scrollChapterTurnPending) {
        event.preventDefault();
        return;
      }
      var direction = dy < 0 ? -1 : 1;
      var boundary = scrollBoundaryState();
      var canTurn = direction < 0 ? state.canTurnNext : state.canTurnPrevious;
      var atBoundary = direction < 0 ? boundary.atBottom : boundary.atTop;
      // Last chapter: an upward pull that started at the very bottom opens the
      // native "book finished" page instead of a chapter turn.
      if (direction < 0 && !state.canTurnNext && !scrollBookEndPosted &&
          scrollChapterStartedAtBottom && boundary.atBottom &&
          -dy >= 72 && Math.abs(dy) > Math.abs(dx) * 1.5) {
        scrollBookEndPosted = true;
        post('bookEnd', {});
      }
      if (!scrollChapterDragDirection && canTurn && atBoundary &&
          Math.abs(dy) >= 6 && Math.abs(dy) > Math.abs(dx)) {
        scrollChapterDragDirection = direction;
        var startedAtBoundary = direction < 0 ? scrollChapterStartedAtBottom : scrollChapterStartedAtTop;
        scrollChapterDragStartY = startedAtBoundary ? touchStartY : touch.clientY;
      }
      if (scrollChapterDragDirection) {
        var offset = touch.clientY - scrollChapterDragStartY;
        if (offset * scrollChapterDragDirection <= 0) {
          resetScrolledChapterDrag(false);
          return;
        }
        touchPaging = true;
        event.preventDefault();
        updateScrolledChapterDrag(offset);
      }
      return;
    }
    if (state.flow === 'scrolled' && state.fixed && isMediaOnlyPage()) {
      if (Math.abs(dy) >= 6 && Math.abs(dy) > Math.abs(dx)) {
        touchPaging = true;
        event.preventDefault();
      }
      return;
    }
    if (state.flow === 'paginated' && state.fixed && isMediaOnlyPage() &&
        Math.abs(dy) >= 6 && Math.abs(dy) > Math.abs(dx)) {
      // 固定版式不允许 WebView 自己纵向拖动画布。垂直移动只取消本次点击，
      // 横向移动仍继续走下面的 spine 翻页识别。
      touchPaging = true;
      event.preventDefault();
      return;
    }
    if (state.nativePaging || state.flow !== 'paginated' ||
        (state.fixed && !isMediaOnlyPage())) return;
    if (!touchPaging && (Math.abs(dx) < 6 || Math.abs(dx) <= Math.abs(dy))) return;
    touchPaging = true;
    event.preventDefault();
    var now = Date.now();
    var elapsed = Math.max(1, now - touchLastTime);
    touchVelocityX = (touch.clientX - touchLastX) / elapsed;
    touchLastX = touch.clientX;
    touchLastTime = now;
    // 单媒体固定页只识别跨 spine 手势，不改 body.transform；transform 保存着设计画布
    // 的 scale，拖动时覆盖它会让图片在切章前后突然缩放或错位。
    if (state.fixed && isMediaOnlyPage()) return;
    if (state.transition === 'fade' || state.transition === 'none') return;
    var advances = state.reverseAxis ? dx > 0 : dx < 0;
    var targetPage = state.page + (advances ? 1 : -1);
    var effectiveDx = targetPage >= 0 && targetPage < state.total ? dx : dx * 0.28;
    if (targetPage >= 0 && targetPage < state.total && preparePageStage(targetPage)) {
      updatePageStage(Math.abs(effectiveDx) / Math.max(1, state.viewportWidth), effectiveDx);
    } else {
      var body = document.body;
      body.style.visibility = 'visible';
      body.style.transition = 'none';
      body.style.opacity = '1';
      body.style.transform = 'translate3d(' + (touchBaseX + effectiveDx) + 'px,0,0)';
    }
  }, { passive: false });

  document.addEventListener('touchend', function (event) {
    if (!event.touches.length) {
      ttsManualScrollDragging = false;
      scheduleTtsScrollSettled();
    }
    var completedImageLongPress = imageLongPressTriggered;
    cancelImageLongPress();
    imageLongPressTriggered = false;
    if (completedImageLongPress) {
      event.preventDefault();
      touchPaging = false;
      state.suppressClickUntil = Date.now() + 700;
      return;
    }
    if (footnoteTouch) {
      var note = footnoteTouch;
      if (!note.inside || note.axis) event.preventDefault();
      if (!event.touches.length) {
        footnoteTouch = null;
        if (!note.inside && note.popover.isConnected) closeFootnotePopover();
      }
      touchPaging = false;
      return;
    }
    if (document.getElementById('lumi-footnote-popover')) {
      event.preventDefault();
      touchPaging = false;
      return;
    }
    if (event.changedTouches.length !== 1) { touchPaging = false; return; }
    var touch = event.changedTouches[0];
    var dx = touch.clientX - touchStartX;
    var dy = touch.clientY - touchStartY;
    var elapsed = Math.max(1, Date.now() - touchStartTime);
    var selection = window.getSelection && window.getSelection();
    var hasSelection = !!(selection && !selection.isCollapsed && selection.rangeCount > 0);
    // WebView can select a word before our tap timeout. The release that
    // created the selection must reach WebView without dismissing its handles.
    if (hasSelection && !touchStartedWithSelection) {
      touchPaging = false;
      pageStageDurationOverride = 0;
      selectionTouchEndTime = Date.now();
      return;
    }
    var velocityX = Math.abs(touchVelocityX) > 0.01 ? touchVelocityX : dx / elapsed;
    var anchor = event.target && event.target.closest ? event.target.closest('a[href],area[href]') : null;
    var interactiveTarget = interactiveFromTarget(event.target);
    var tappedImage = imageFromTarget(event.target);
    var footnoteAnchor = anchor && isFootnoteReference(anchor);
    if (duokanImageNote(event.target) || weReadFootnote(event.target)) footnoteAnchor = true;

    if (state.flow === 'scrolled' && !state.fixed) {
      pageStageDurationOverride = 0;
      var scrolledTap = !scrollChapterDragDirection && !touchPaging && elapsed < 520 &&
        Math.abs(dx) < 12 && Math.abs(dy) < 12 && !hasSelection;
      if (scrolledTap && !footnoteAnchor) {
        var scrolledAnnotation = annotationAtPoint(touch.clientX, touch.clientY);
        if (scrolledAnnotation && postAnnotationSelection(scrolledAnnotation, touch.clientX, touch.clientY)) {
          event.preventDefault();
          state.suppressClickUntil = Date.now() + 450;
          return;
        }
      }
      if (scrollChapterDragDirection) {
        event.preventDefault();
        var chapterSwipe = Math.abs(scrollChapterDragOffset) >= 52 &&
          Math.abs(scrollChapterDragOffset) > Math.abs(dx) * 1.2;
        if (chapterSwipe) completeScrolledChapterTurn();
        else resetScrolledChapterDrag(true);
        state.suppressClickUntil = Date.now() + 450;
      }
      return;
    }
    if (state.flow === 'scrolled' && state.fixed && isMediaOnlyPage()) {
      var fixedVerticalTurn = touchPaging && Math.abs(dy) >= Math.min(72, state.viewportHeight * 0.12) &&
        Math.abs(dy) > Math.abs(dx) * 1.15;
      if (fixedVerticalTurn) {
        event.preventDefault();
        post('chapterTurn', { direction: dy < 0 ? 1 : -1, animated: true });
        state.suppressClickUntil = Date.now() + 450;
        touchPaging = false;
        return;
      }
      touchPaging = false;
    }

    var horizontal = state.flow === 'paginated' && (!state.fixed || isMediaOnlyPage()) &&
      Math.abs(dx) >= Math.abs(dy) * 1.15;
    var shouldTurn = !state.nativePaging && horizontal && (Math.abs(dx) >= Math.min(72, state.viewportWidth * 0.16) ||
      (Math.abs(dx) >= 18 && Math.abs(velocityX) >= 0.42));
    var imageTap = !footnoteAnchor && !touchPaging && !shouldTurn && !!tappedImage &&
      Math.abs(dx) < 12 && Math.abs(dy) < 12;
    var tapRatio = touch.clientX / viewportWidth();
    var centerImageTap = imageTap && tapRatio >= 0.3 && tapRatio <= 0.7;
    // Plain images share the reader tap zones. Publisher links keep short taps,
    // while the dedicated long-press path can preview linked images as well.
    var coverImageTap = imageTap && tappedImage.getAttribute('data-lumi-cover-media') === 'true';
    var isTap = !footnoteAnchor && !touchPaging && !shouldTurn && (!anchor || coverImageTap) &&
      (!interactiveTarget || coverImageTap) && elapsed < 520 &&
      Math.abs(dx) < 12 && Math.abs(dy) < 12;
    if (touchPaging || shouldTurn || imageTap || isTap) event.preventDefault();
    var wasPaging = touchPaging;
    touchPaging = false;
    if ((imageTap || isTap) && hasSelection) {
      pageStageDurationOverride = 0;
      clearDocumentSelection();
      post('selectionCleared', {});
      state.suppressClickUntil = Date.now() + 450;
      return;
    }
    if (shouldTurn) {
      post('manualScroll', {});
      var advances = state.reverseAxis ? dx > 0 : dx < 0;
      var target = state.page + (advances ? 1 : -1);
      if (target >= 0 && target < state.total) moveToPage(target, true);
      else {
        if (!state.fixed && wasPaging && state.transition !== 'fade' && state.transition !== 'none') snapBackPage();
        else pageStageDurationOverride = 0;
        post('chapterTurn', { direction: advances ? 1 : -1 });
      }
      state.suppressClickUntil = Date.now() + 450;
      return;
    }
    if (!state.fixed && wasPaging && state.transition !== 'fade' && state.transition !== 'none') snapBackPage();
    if (isTap && (!window.getSelection || window.getSelection().isCollapsed)) {
      var annotation = annotationAtPoint(touch.clientX, touch.clientY);
      if (annotation && postAnnotationSelection(annotation, touch.clientX, touch.clientY)) {
        pageStageDurationOverride = 0;
        state.suppressClickUntil = Date.now() + 450;
        return;
      }
    }
    if (isTap && (!window.getSelection || window.getSelection().isCollapsed)) {
      var ratio = tapRatio;
      state.suppressClickUntil = Date.now() + 450;
      if (state.customTapZones) {
        pageStageDurationOverride = 0;
        post('tap', { zone: 'custom', x: ratio, y: touch.clientY / viewportHeight() });
        return;
      }
      if (state.flow === 'scrolled' && (ratio < 0.3 || ratio > 0.7)) return;
      if (ratio < 0.3) {
        if (state.nativePaging) post('tap', { zone: 'left' });
        else turnByDirection(state.edgeTapLeft, true);
      }
      else if (ratio > 0.7) {
        if (state.nativePaging) post('tap', { zone: 'right' });
        else turnByDirection(state.edgeTapRight, true);
      }
      else {
        pageStageDurationOverride = 0;
        post('tap', { zone: 'center' });
      }
    }
    else pageStageDurationOverride = 0;
  }, { passive: false, capture: true });

  document.addEventListener('touchcancel', function (event) {
    if (footnoteTouch) {
      if (!event.touches.length) footnoteTouch = null;
      else footnoteTouch.axis = 'blocked';
      return;
    }
    ttsManualScrollDragging = false;
    scheduleTtsScrollSettled();
    cancelImageLongPress();
    imageLongPressTriggered = false;
    if (scrollChapterDragDirection) resetScrolledChapterDrag(true);
    else if (touchPaging && state.flow === 'paginated' && !state.fixed && state.transition !== 'fade' && state.transition !== 'none') snapBackPage();
    else pageStageDurationOverride = 0;
    touchPaging = false;
  }, { passive: true });

  document.addEventListener('submit', function (event) { event.preventDefault(); }, true);
  document.addEventListener('keydown', function (event) {
    var marker = weReadFootnote(event.target);
    if (!marker || (event.key !== 'Enter' && event.key !== ' ')) return;
    event.preventDefault();
    if (!event.repeat) marker.click();
  }, true);

  document.addEventListener('contextmenu', function (event) {
    if (duokanImageNote(event.target) || weReadFootnote(event.target)) { event.preventDefault(); return; }
    var image = previewImageAt(event.target, event.clientX, event.clientY);
    if (!image) return;
    event.preventDefault();
    event.stopPropagation();
    cancelImageLongPress();
    if (!imageLongPressTriggered && postImagePreview(image)) {
      imageLongPressTriggered = true;
      clearDocumentSelection();
      state.suppressClickUntil = Date.now() + 700;
    }
  }, true);

  document.addEventListener('click', function (event) {
    if (Date.now() < state.suppressClickUntil) { event.preventDefault(); return; }
    // Some WebViews expose the new range only after touchend, or cancel the
    // touch stream before delivering its compatibility click.
    var activeSelection = window.getSelection && window.getSelection();
    var fromTouch = event.sourceCapabilities ? event.sourceCapabilities.firesTouchEvents :
      selectionTouchEndTime > 0 && Date.now() - selectionTouchEndTime < 450;
    if (fromTouch && !touchStartedWithSelection && activeSelection && !activeSelection.isCollapsed) {
      event.preventDefault();
      event.stopPropagation();
      return;
    }
    var activePopover = document.getElementById('lumi-footnote-popover');
    var insidePopover = event.target && event.target.closest && event.target.closest('#lumi-footnote-popover');
    if (insidePopover) return;
    if (activePopover) {
      closeFootnotePopover();
      event.preventDefault();
      event.stopPropagation();
      return;
    }
    var anchor = event.target && event.target.closest ? event.target.closest('a[href],area[href]') : null;
    var tappedImage = imageFromTarget(event.target);
    var imageNote = duokanImageNote(event.target);
    if (imageNote) {
      event.preventDefault();
      event.stopPropagation();
      showPlainFootnote(imageNote, imageNote.getAttribute('alt'));
      return;
    }
    var weReadNote = weReadFootnote(event.target);
    if (weReadNote) {
      event.preventDefault();
      event.stopPropagation();
      showPlainFootnote(weReadNote, weReadNote.getAttribute('data-wr-footernote'));
      return;
    }
    if (anchor) {
      event.preventDefault();
      event.stopPropagation();
      if (isFootnoteReference(anchor)) {
        showFootnotePopover(anchor).then(function (shown) {
          if (!shown) post('link', { href: anchor.href });
        });
      } else {
        post('link', { href: anchor.href });
      }
      return;
    }
    if (interactiveFromTarget(event.target)) return;
    if (activeSelection && !activeSelection.isCollapsed) {
      clearDocumentSelection();
      post('selectionCleared', {});
      event.preventDefault();
      return;
    }
    var annotation = annotationAtPoint(event.clientX, event.clientY);
    if (annotation && postAnnotationSelection(annotation, event.clientX, event.clientY)) {
      event.preventDefault();
      event.stopPropagation();
      state.suppressClickUntil = Date.now() + 450;
      return;
    }
    var ratio = event.clientX / viewportWidth();
    if (state.customTapZones) {
      post('tap', { zone: 'custom', x: ratio, y: event.clientY / viewportHeight() });
      return;
    }
    if (state.flow === 'scrolled' && (ratio < 0.3 || ratio > 0.7)) return;
    if (ratio < 0.3) {
      if (state.nativePaging) post('tap', { zone: 'left' });
      else turnByDirection(state.edgeTapLeft, true);
    }
    else if (ratio > 0.7) {
      if (state.nativePaging) post('tap', { zone: 'right' });
      else turnByDirection(state.edgeTapRight, true);
    }
    else post('tap', { zone: 'center' });
  }, true);

  document.addEventListener('selectionchange', function () {
    var initialSelection = window.getSelection();
    if (!initialSelectionRangeApplied && touchStartTime && Date.now() - touchStartTime >= 300 &&
        Date.now() - touchStartTime < 1800 &&
        initialSelection && !initialSelection.isCollapsed && initialSelection.rangeCount && initialSelection.modify) {
      initialSelectionRangeApplied = true;
      var scope = state.longPressSelectionRange || 'word';
      if (scope !== 'word') {
        // DOM Selection changes dismiss Chromium's native touch handles. The
        // Android view draws and drags replacements using the DOM endpoints.
        readerOwnsSelectionHandles = true;
        var initialRange = initialSelection.getRangeAt(0).cloneRange();
        var caret = document.caretRangeFromPoint ? document.caretRangeFromPoint(touchStartX, touchStartY) : null;
        if (caret && document.body.contains(caret.startContainer)) {
          try {
            initialSelection.collapse(caret.startContainer, caret.startOffset);
            if (scope === 'character') {
              initialSelection.modify('extend', 'forward', 'character');
            } else {
              var boundary = scope + 'boundary';
              initialSelection.modify('move', 'backward', boundary);
              initialSelection.modify('extend', 'forward', boundary);
            }
            if (initialSelection.isCollapsed) {
              initialSelection.removeAllRanges(); initialSelection.addRange(initialRange);
            }
          } catch (error) {
            initialSelection.removeAllRanges(); initialSelection.addRange(initialRange);
          }
        }
      }
    }
    clearTimeout(selectionDispatchTimer);
    selectionDispatchTimer = setTimeout(function () {
      var selection = window.getSelection();
      if (!selection || selection.isCollapsed || selection.rangeCount === 0) {
        readerOwnsSelectionHandles = false;
        post('selectionCleared', {});
        return;
      }
      var range = selection.getRangeAt(0);
      var selectedText = selection.toString();
      var selectionIndex = textIndex();
      var selectionStart = textOffsetForBoundary(selectionIndex, range.startContainer, range.startOffset);
      var selectionEnd = textOffsetForBoundary(selectionIndex, range.endContainer, range.endOffset);
      var selectionQuote = {
        index: selectionIndex,
        quoteStart: selectionStart,
        quoteEnd: selectionEnd,
        exact: selectedText
      };
      var width = viewportWidth();
      var height = viewportHeight();
      var rects = Array.prototype.slice.call(range.getClientRects()).filter(function (item) {
        return item.width > 0 && item.height > 0 && item.right > 0 && item.left < width &&
          item.bottom > 0 && item.top < height;
      });
      var bounds = range.getBoundingClientRect();
      if (rects.length) {
        bounds = {
          left: Math.min.apply(null, rects.map(function (item) { return item.left; })),
          right: Math.max.apply(null, rects.map(function (item) { return item.right; })),
          top: Math.min.apply(null, rects.map(function (item) { return item.top; })),
          bottom: Math.max.apply(null, rects.map(function (item) { return item.bottom; }))
        };
      }
      var left = Math.max(0, Math.min(width, bounds.left));
      var right = Math.max(left, Math.min(width, bounds.right));
      var top = Math.max(0, Math.min(height, bounds.top));
      var bottom = Math.max(top, Math.min(height, bounds.bottom));
      post('selection', {
        text: selectedText,
        start: locator(range.startContainer, range.startOffset, Object.assign({}, selectionQuote, {
          textPosition: selectionStart
        })),
        end: locator(range.endContainer, range.endOffset, Object.assign({}, selectionQuote, {
          textPosition: selectionEnd
        })),
        x: (left + right) / 2,
        y: (top + bottom) / 2,
        left: left,
        right: right,
        top: top,
        bottom: bottom,
        handles: readerOwnsSelectionHandles ? selectionHandleAnchors(selectionIndex, selectionStart, selectionEnd) : null,
        pixelRatio: Math.max(1, window.devicePixelRatio || 1)
      });
    }, 160);
  });

  function selectionHandleAnchors(index, start, end) {
    function anchor(position, trailing) {
      var glyph = rangeAtOffsets(index, trailing ? Math.max(start, position - 1) : position,
        trailing ? position : Math.min(end, position + 1));
      if (!glyph) return null;
      var rects = glyph.getClientRects();
      var rect = rects[trailing ? rects.length - 1 : 0];
      if (!rect) return null;
      var node = trailing ? glyph.endContainer : glyph.startContainer;
      var element = node.nodeType === 1 ? node : node.parentElement;
      var rtl = element && window.getComputedStyle(element).direction === 'rtl';
      return { x: trailing !== !!rtl ? rect.right : rect.left, top: rect.top, bottom: rect.bottom };
    }
    return { start: anchor(start, false), end: anchor(end, true) };
  }

  function moveSelectionHandle(startHandle, x, y) {
    var selection = window.getSelection();
    if (!readerOwnsSelectionHandles || !selection || selection.isCollapsed || !selection.rangeCount) return false;
    var caret = document.caretRangeFromPoint && document.caretRangeFromPoint(x, y);
    if (!caret || !document.body.contains(caret.startContainer)) return false;
    var index = textIndex();
    var range = selection.getRangeAt(0);
    var start = textOffsetForBoundary(index, range.startContainer, range.startOffset);
    var end = textOffsetForBoundary(index, range.endContainer, range.endOffset);
    var position = textOffsetForBoundary(index, caret.startContainer, caret.startOffset);
    if (startHandle) start = Math.max(0, Math.min(end - 1, position));
    else end = Math.min(index.text.length, Math.max(start + 1, position));
    var updated = rangeAtOffsets(index, start, end);
    if (!updated) return false;
    selection.setBaseAndExtent(updated.startContainer, updated.startOffset, updated.endContainer, updated.endOffset);
    return true;
  }

  function scheduleRepagination() {
    if (!state.ready || state.paginating || pageStageActive || touchPaging) return;
    clearTimeout(resizeTimer);
    state.layoutRevision += 1;
    state.stableLayoutRevision = -1;
    loadTiming.repaginations += 1;
    var pending = currentPagePayload();
    // Callers name the trigger; the fonts 'loadingdone' listener passes its event object.
    pending.cause = typeof arguments[0] === 'string' ? arguments[0] : 'font';
    post('layoutPending', pending);
    resizeTimer = setTimeout(function () {
      if (!state.paginating) paginate(state.total > 1 ? state.page / (state.total - 1) : 0);
    }, 120);
  }

  window.addEventListener('resize', function () {
    // Android WebView's visualViewport can shrink for another window's IME even
    // when this View and its Activity retain their full physical dimensions.
    if (viewportFrozen) return;
    var width = viewportWidth();
    var height = viewportHeight();
    if (width === state.viewportWidth && height === state.viewportHeight) return;
    scheduleRepagination('resize');
  });

  function scrollPageIndex(metrics) {
    return Math.max(0, Math.min(state.total - 1,
      Math.floor((metrics.scrollY + metrics.clientHeight * 0.42) / metrics.clientHeight)));
  }

  var lastReportedScrollY = null;
  function flushScrollPosition() {
    clearTimeout(scrollNotifyTimer);
    scrollNotifyTimer = 0;
    if (state.flow !== 'scrolled' || state.fixed || !state.ready || state.paginating) return null;
    var metrics = scrollMetrics();
    applyScrollability(metrics);
    state.total = metrics.pageCount;
    var previousPage = state.page;
    state.page = scrollPageIndex(metrics);
    var payload = currentPagePayload();
    var numberingPage = payload.locator.numberingPageIndex;
    if (metrics.scrollY !== lastReportedScrollY ||
        state.page !== previousPage || numberingPage !== state.lastNumberingPage) {
      lastReportedScrollY = metrics.scrollY;
      state.lastNumberingPage = numberingPage;
      payload.pageSerial = ++pageNotifySerial;
      post('page', payload);
    }
    return payload;
  }

  window.addEventListener('scroll', function () {
    if (state.fixed || state.scrollGuard) return;
    if (state.flow === 'scrolled') {
      if (ttsManualScrollPending && state.ttsHighlight) {
        var spoken = state.ttsHighlight;
        var visible = isTtsRangeVisible(spoken.start, spoken.end);
        if (visible !== null) post('ttsVisibility', { start: spoken.start, end: spoken.end, visible: visible });
      }
      scheduleTtsScrollSettled();
      if (!state.autoScrollSpeed || autoReadingTouchDown || Date.now() < autoReadingResumeAfter) {
        clearTimeout(scrollNotifyTimer);
        scrollNotifyTimer = setTimeout(flushScrollPosition, 70);
      } else if (!scrollNotifyTimer) {
        scrollNotifyTimer = setTimeout(flushScrollPosition, 350);
      }
      return;
    }
    if (window.scrollX === 0 && window.scrollY === 0) return;
    state.scrollGuard = true;
    window.scrollTo(0, 0);
    requestAnimationFrame(function () { state.scrollGuard = false; });
  }, { passive: true });

  document.addEventListener('load', function (event) {
    var target = event.target;
    if (target && target.closest && target.closest('#lumi-page-stage')) return;
    // Late media paint does not resize a fixed publisher design box.
    if (target && /^(IMG|VIDEO|SVG)$/i.test(target.tagName || '') && !state.fixed) scheduleRepagination('media');
  }, true);

  document.addEventListener('visibilitychange', function () {
    if (!document.hidden || !pageStageActive) return;
    touchPaging = false;
    settlePageStage(state.page);
  });

  if (document.fonts && document.fonts.addEventListener) {
    document.fonts.addEventListener('loadingdone', scheduleRepagination);
  }

  window.LumiReader = {
    setViewportFrozen: function (frozen) {
      viewportFrozen = !!frozen;
      if (viewportFrozen) {
        clearTimeout(resizeTimer);
      } else if (viewportWidth() !== state.viewportWidth || viewportHeight() !== state.viewportHeight ||
                 state.stableLayoutRevision < 0) {
        scheduleRepagination('viewport-resume');
      }
    },
    moveSelectionHandle: moveSelectionHandle,
    dismissFootnote: function () { closeFootnotePopover(); },
    configure: configure,
    reportLayoutStatus: reportLayoutStatus,
    next: function () { turnByDirection(1); },
    previous: function () { turnByDirection(-1); },
    goToPage: function (page) { moveToPage(page, true); },
    goToProgression: goToProgression,
    currentPosition: function () { return currentPagePayload(); },
    paginationMeasurement: function (generation) {
      if (!state.ready || state.paginating || state.typographyPreview ||
          state.configurationGeneration !== generation ||
          state.stableLayoutRevision !== state.layoutRevision) return null;
      return state.flow === 'scrolled'
        ? (state.fixed || isMediaOnlyPage() ? 1 : (state.numberingStarts || []).length)
        : state.total;
    },
    setAutoScrollSpeed: setAutoScrollSpeed,
    stopAutoScroll: function () {
      return state.autoScrollSpeed ? setAutoScrollSpeed(0) : flushScrollPosition();
    },
    syncToPage: syncToPage,
    preparePage: preparePage,
    goToFragment: function (fragment) {
      var id = decodeURIComponent(String(fragment || '').replace(/^#/, ''));
      var target = document.getElementById(id);
      if (!target) return false;
      var range = document.createRange();
      range.selectNodeContents(target);
      // 不能 collapse：折叠后的空 range 没有 client rect，getBoundingClientRect()
      // 返回全零矩形，导致 pageForRange 算出的是当前页，跳转静默失效。
      moveToPage(Math.max(0, Math.min(state.total - 1, pageForRange(range))), true);
      return true;
    },
    restore: restore,
    currentLocator: currentLocator,
    setHighlights: setHighlights,
    setGlosses: setGlosses,
    setDictionarySelection: setDictionarySelection,
    setTtsHighlight: setTtsHighlight,
    isTtsRangeVisible: isTtsRangeVisible,
    setTtsFollowEnabled: function (enabled) { state.ttsFollowSuspended = !enabled; },
    findText: findText,
    clearSearchHighlight: clearSearchHighlight,
    cancelChapterTurn: function () { resetScrolledChapterDrag(true); },
    finishChapterTurn: function () { resetScrolledChapterDrag(false); },
    pageText: pageText,
    visibleText: function () { return document.body ? document.body.innerText : ''; },
    repaginate: function () {
      if (state.ready && !state.paginating && !pageStageActive) {
        paginate(state.total > 1 ? state.page / (state.total - 1) : 0);
      }
    },
    setTransition: function (transition) {
    state.transition = transition === 'curl' || transition === 'fade' || transition === 'none' || transition === 'wave' ? transition : 'slide';
      return state.transition;
    }
  };

})();
"""
}
