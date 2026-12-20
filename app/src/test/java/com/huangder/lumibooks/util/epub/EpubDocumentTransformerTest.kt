package com.huangder.lumibooks.util.epub

import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubDocumentTransformerTest {
    @Test fun legacyDomOffsetCountsSourceWhitespaceAndSurrogatePairs() {
        val source = EpubResource("chap.xhtml", "application/xhtml+xml",
            "<html><head/><body><p>章 🌱 </p><p><b>第二段</b></p></body></html>".toByteArray())
        val path = listOf(1, 1, 0, 0)
        assertEquals("章 🌱 第".length, EpubDocumentTransformer.domTextPosition(source, path, 1))
        assertEquals("章 🌱 第二段".length, EpubDocumentTransformer.domTextPosition(source, path, 99))
        assertNull(EpubDocumentTransformer.domTextPosition(source, listOf(1, 22), 1))
    }

    @Test fun unclassedDuokanAnswerImagesKeepTheirAuthoredWidth() {
        val source = """<html><body><p>Text</p>
            <a class="duokan-footnote" epub:type="noteref" href="#footnote_1">
            <img id="puzzle" src="006.png" width="100%"/></a>
            <a class="duokan-footnote" epub:type="noteref" href="#footnote_2">
            <img id="photo" src="016.png" width="100%" style="duokan-bleed:leftright;"/></a>
            <p>Text<a class="duokan-footnote" epub:type="noteref" href="#footnote_3">
            <img id="icon" src="icon.png" style="width:1em"/></a></p></body></html>"""
        val document = Jsoup.parse(EpubDocumentTransformer.transform(
            EpubResource("OPS/ch.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE).toString(Charsets.UTF_8), "", Parser.xmlParser())
        for (id in listOf("puzzle", "photo")) {
            val image = document.getElementById(id)!!
            assertEquals("true", image.attr("data-lumi-footnote-illustration"))
            assertEquals("true", image.parent()!!.attr("data-lumi-footnote-illustration-ref"))
            assertFalse(image.hasAttr("data-lumi-inline-media"))
        }
        assertFalse(document.getElementById("icon")!!.hasAttr("data-lumi-footnote-illustration"))
    }

    @Test fun publisherNoteArtworkKeepsBlockLayoutWhileSmallFootnoteIconsStayInline() {
        val source = """<html><body><p>Text<a epub:type="noteref" href="#fn1">
            <img id="icon" src="icon.png" width="100%"/></a></p>
            <a class="duokan-footnote" epub:type="noteref" href="#footnote_1">
            <img id="puzzle" src="puzzle.png" width="100%" class="duokan-image-static"/></a>
            <aside id="footnote_1" epub:type="footnote">Answer</aside></body></html>"""
        val document = Jsoup.parse(EpubDocumentTransformer.transform(
            EpubResource("OPS/ch.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE).toString(Charsets.UTF_8), "", Parser.xmlParser())
        val puzzle = document.getElementById("puzzle")!!
        assertEquals("true", puzzle.attr("data-lumi-footnote-illustration"))
        assertEquals("true", puzzle.parent()!!.attr("data-lumi-footnote-illustration-ref"))
        assertEquals("true", puzzle.parent()!!.attr("data-lumi-media-wrapper"))
        assertFalse(puzzle.hasAttr("data-lumi-inline-media"))
        assertFalse(document.getElementById("icon")!!.hasAttr("data-lumi-footnote-illustration"))
    }

    @Test fun inlineAvatarsKeepPublisherSizeAndFloatsDoNotBecomeFullBleed() {
        val source = """<html><head><style>.photo{height:3.5em;vertical-align:middle}
            .DKimg-right{float:right;width:40%}</style></head><body>
            <p><img id="avatar" class="photo" src="avatar.png"/>角色名</p>
            <p>公式<img id="formula" style="display:inline;height:1em" src="formula.png"/></p>
            <div class="DKimg-right"><img id="art" src="art.png" width="100%"/></div>
            <p>正文<img id="note" class="duokan-footnote" alt="注释" src="note.png"/></p>
            </body></html>"""
        val resource = EpubResource("OPS/ch.xhtml", "application/xhtml+xml", source.toByteArray())
        val output = EpubDocumentTransformer.transform(resource, EpubRenditionLayout.REFLOWABLE)
        val document = Jsoup.parse(output.toString(Charsets.UTF_8), "", Parser.xmlParser())
        assertEquals("true", document.getElementById("avatar")!!.attr("data-lumi-inline-media"))
        assertEquals("true", document.getElementById("formula")!!.attr("data-lumi-inline-media"))
        assertFalse(document.getElementById("note")!!.hasAttr("data-lumi-inline-media"))
        assertFalse(document.getElementById("art")!!.hasAttr("data-lumi-inline-media"))
        assertFalse(document.getElementById("art")!!.hasAttr("data-lumi-bleed"))
        assertEquals("true", document.selectFirst(".DKimg-right")!!.attr("data-lumi-floated-media"))
        assertEquals(EpubDocumentTransformer.extractSearchText(resource),
            EpubDocumentTransformer.extractSearchText(resource.copy(bytes = output)))
        assertEquals(EpubDocumentTransformer.imageTextOffsets(resource),
            EpubDocumentTransformer.imageTextOffsets(resource.copy(bytes = output)))
    }

    @Test fun duokanFullWindowHintIsChapterScopedAndDoesNotOverrideFixedLayout() {
        val resource = EpubResource("OPS/ch.xhtml", "application/xhtml+xml",
            "<html><body><p>Flowing text</p></body></html>".toByteArray())
        fun transform(layout: EpubRenditionLayout, hint: EpubDuokanPage?) = Jsoup.parse(
            EpubDocumentTransformer.transform(resource, layout, false, EpubCssIndex.EMPTY, hint)
                .toString(Charsets.UTF_8), "", Parser.xmlParser())
        val special = transform(EpubRenditionLayout.REFLOWABLE, EpubDuokanPage.SPREAD_LEFT)
        assertEquals("reflowable", special.body().attr("data-lumi-layout"))
        assertEquals("duokan-page-fullscreen-spread-left", special.body().attr("data-lumi-duokan-page"))
        assertEquals("true", special.body().attr("data-lumi-full-window"))
        assertFalse(transform(EpubRenditionLayout.REFLOWABLE, null).body().hasAttr("data-lumi-full-window"))
        assertFalse(transform(EpubRenditionLayout.PRE_PAGINATED, EpubDuokanPage.FULLSCREEN)
            .body().hasAttr("data-lumi-full-window"))
    }

    @Test fun imageOffsetsMatchSearchTextWithoutCountingScriptsOrImageAltText() {
        val resource = EpubResource("OPS/chapter.xhtml", "application/xhtml+xml",
            ("<html><body><img src='cover.png'/>前🌅<img src='inline.png' alt='not text'/>" +
                "<style>ignored</style><script>ignored</script><noscript>ignored<img src='hidden.png'/></noscript>" +
                "后<img src='missing.png'/></body></html>").toByteArray())
        assertEquals("前🌅后", EpubDocumentTransformer.extractSearchText(resource))
        assertEquals(listOf(0, 3, 4), EpubDocumentTransformer.imageTextOffsets(resource))
    }

    @Test
    fun injectedScriptAndStylesRemainValidInBothXhtmlAndHtml() {
        val source = """<html xmlns="http://www.w3.org/1999/xhtml"><head/><body><p>A &amp; B</p></body></html>"""
        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        )
        // A tolerant Jsoup round trip misses the fatal XML errors seen by WebView.
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val xml = factory.newDocumentBuilder().parse(output.inputStream())
        val xmlScript = xml.getElementsByTagName("script").item(0).textContent
        val html = Jsoup.parse(output.toString(Charsets.UTF_8), "", Parser.htmlParser())
        val htmlScript = html.selectFirst("#lumi-reader-script")!!.data()
        assertTrue(xmlScript.contains("window.LumiReader"))
        assertEquals(
            xmlScript.trim().removePrefix("//").removeSuffix("//").trim(),
            htmlScript.removePrefix("//<![CDATA[").trim().removeSuffix("//]]>").trim()
        )
        assertFalse(xmlScript.contains("&lt;"))
        assertFalse(xmlScript.contains("&amp;"))
        val xmlStyle = xml.getElementsByTagName("style").item(0).textContent
        val htmlStyle = html.selectFirst("#lumi-reader-style")!!.data()
        assertEquals(
            xmlStyle.trim().removePrefix("/**/").removeSuffix("/**/").trim(),
            htmlStyle.removePrefix("/*<![CDATA[*/").trim().removeSuffix("/*]]>*/").trim()
        )
    }

    @Test
    fun svgTextPageIsNotTreatedAsSingleImage() {
        val resource = EpubResource("OPS/page.xhtml", "application/xhtml+xml",
            "<html><body><svg viewBox='0 0 100 100'><image href='cover.jpg'/><text>Title</text></svg></body></html>".toByteArray())
        assertFalse(EpubDocumentTransformer.isMediaOnlyPage(resource))
    }

    @Test
    fun svgLetteringWithoutImageRemainsCoverArtwork() {
        val resource = EpubResource("OPS/cover.xhtml", "application/xhtml+xml",
            "<html><body><svg viewBox='0 0 100 100'><text>Title</text></svg></body></html>".toByteArray())
        assertTrue(EpubDocumentTransformer.isMediaOnlyPage(resource))
    }

    @Test
    fun paginatedReaderMarksFloatedIllustrationsForBlockLayout() {
        val source = """
            <html><body>
              <div class="DKimg-right"><img src="art.jpg" width="100%"/></div>
              <p>Following paragraph</p>
            </body></html>
        """.trimIndent()
        val css = EpubCssIndex.parse(listOf("OPS/Styles/book.css" to ".DKimg-right { float: right; width: 40%; }"))
        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = false,
            cssIndex = css
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("true", document.selectFirst(".DKimg-right")!!.attr("data-lumi-floated-media"))
        assertTrue(output.contains("float: none !important"))
        assertTrue(output.contains("width: 100% !important"))
    }

    @Test
    fun injectsIndependentLumiRuleStylingAndFallbackCleanup() {
        val output = EpubDocumentTransformer.transform(
            EpubResource(
                "OPS/Text/chapter.xhtml",
                "application/xhtml+xml",
                "<html><body><p>Text</p></body></html>".toByteArray()
            ),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        assertTrue(output.contains("lumi-rule-highlight-styles"))
        assertTrue(output.contains("data-lumi-rule-style"))
        assertTrue(output.contains("clearRuleInlineStyles"))
        assertTrue(output.contains("CSS.highlights.set"))
        // Underline/mark colors are independent from the rule text color.
        assertTrue(output.contains("var ruleColor = hasRuleColor ? style.textColor : null"))
        assertTrue(output.contains("var markColor = hasMarkColor ? style.highlightColor : color"))
        // Both CSS Highlight support and the fallback must draw marks with markColor.
        assertEquals(2, Regex(Regex.escape(
            "appendUnderlineRange(underlineLayer, range, markColor, style.underlineMode, state.annotationGeometry)"
        )).findAll(output).count())
        assertTrue(output.contains("stroke-dasharray"))
    }

    @Test
    fun expandsFirstImageOnlyDocumentAsCover() {
        val source = """
            <html><body><div class="cover"><img src="../Images/cover.jpg" alt="Cover"/></div></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/cover.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = true
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("true", document.body().attr("data-lumi-cover"))
        assertEquals("true", document.body().attr("data-lumi-cover-candidate"))
        assertEquals("true", document.selectFirst("img")!!.attr("data-lumi-cover-media"))
        assertEquals("true", document.selectFirst("div")!!.attr("data-lumi-cover-container"))
        assertTrue(output.contains("object-fit: contain !important"))
        assertTrue(output.contains("return { top: 0, right: 0, bottom: 0, left: 0 }"))
    }

    @Test
    fun scrollingRemovesCoverColorWithoutChangingPaginatedCoverBehavior() {
        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/cover.xhtml", "application/xhtml+xml",
                "<html><body><img src='cover.png'/></body></html>".toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = true
        ).toString(Charsets.UTF_8)
        val applyCover = output.substringAfter("function applyCoverBackgroundColor()")
            .substringBefore("function configure(config)")
        assertTrue(applyCover.contains("isCover && state.flow !== 'scrolled' && state.coverBackgroundColor"))
        assertTrue(applyCover.contains("if (existing) existing.remove()"))
        assertTrue(applyCover.contains("background-color:' + color"))
        val configure = output.substringAfter("function configure(config)")
        assertTrue(configure.indexOf("state.flow =") < configure.indexOf("applyCoverBackgroundColor();"))
    }

    @Test
    fun doesNotTreatIllustratedTextAsCover() {
        val source = """
            <html><body><img src="../Images/frontispiece.jpg"/><p>Preface</p></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = true
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertFalse(document.body().hasAttr("data-lumi-cover"))
        assertFalse(document.body().hasAttr("data-lumi-cover-candidate"))
        assertFalse(document.selectFirst("img")!!.hasAttr("data-lumi-cover-media"))
        assertFalse(document.body().hasAttr("data-lumi-media-only"))
    }

    @Test
    fun expandsIllustrationPageInsideTheBookAsFullScreen() {
        val source = """
            <html><body><div class="pic"><img src="../Images/plate.jpg" alt=""/></div></body></html>
        """.trimIndent()

        // 第 500 章里的整页插图以前被页边距缩进去一圈，现在按整页图处理。
        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/plate.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("true", document.body().attr("data-lumi-media-only"))
        assertEquals("true", document.body().attr("data-lumi-cover"))
        assertFalse(document.body().hasAttr("data-lumi-cover-candidate"))
        assertEquals("true", document.selectFirst("img")!!.attr("data-lumi-cover-media"))
        assertTrue(document.body().attr("data-lumi-layout") == "reflowable")
    }

    @Test
    fun invisiblePublisherSpacersDoNotPreventFullPageImageLayout() {
        val source = """
            <html><body><span hidden="hidden">screen reader label</span><span style="display: none">hidden label</span>
              <div class="plate">&nbsp;&#x200B;&#xFEFF;<img src="../Images/plate.jpg"/>&#x00AD;</div>
            </body></html>
        """.trimIndent()
        val resource = EpubResource("OPS/Text/plate.xhtml", "application/xhtml+xml", source.toByteArray())

        val output = EpubDocumentTransformer.transform(
            resource,
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())
        val fixedDocument = Jsoup.parse(
            EpubDocumentTransformer.transform(resource, EpubRenditionLayout.PRE_PAGINATED)
                .toString(Charsets.UTF_8),
            "",
            Parser.xmlParser()
        )

        assertTrue(EpubDocumentTransformer.isMediaOnlyPage(resource))
        assertEquals("true", document.body().attr("data-lumi-media-only"))
        assertEquals("true", document.selectFirst("img")!!.attr("data-lumi-cover-media"))
        assertEquals("true", fixedDocument.body().attr("data-lumi-media-only"))
    }

    @Test
    fun fixedLayoutImagePageIgnoresMarginsWithoutCoverStyling() {
        val source = """
            <html><head><meta name="viewport" content="width=1200,height=1600"/></head>
            <body><img src="../Images/plate.jpg" style="width:1200px;height:1600px"/></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/page.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.PRE_PAGINATED
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("true", document.body().attr("data-lumi-media-only"))
        assertFalse(document.body().hasAttr("data-lumi-cover"))
        assertFalse(document.selectFirst("img")!!.hasAttr("data-lumi-cover-media"))
    }

    @Test
    fun marksPublisherFullWidthMediaAsBleeding() {
        val source = """
            <html><body>
              <img class="wide" src="../Images/banner.jpg"/>
              <p>正文</p>
              <img class="wide" src="../Images/second.jpg"/>
            </body></html>
        """.trimIndent()
        val cssIndex = EpubCssIndex.parse(listOf("OPS/Styles/main.css" to "img.wide { width: 100%; }"))

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = false,
            cssIndex = cssIndex
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())
        val images = document.select("img")

        // 章首那张连顶部页边距一起取消，后面那张只取消左右。
        assertEquals("horizontal-top", images[0].attr("data-lumi-bleed"))
        assertEquals("horizontal", images[1].attr("data-lumi-bleed"))
        assertTrue(output.contains("--lumi-inset-left"))
        assertTrue(output.contains("width: calc(100% + var(--lumi-inset-left, 0px) + var(--lumi-inset-right, 0px)) !important"))
    }

    @Test
    fun marksFullWidthImageWrapperAsBleedingAndKeepsPaginatedMediaWhole() {
        val source = """
            <html><body>
              <div class="hero"><img src="../Images/banner.jpg"/></div>
              <p>正文</p>
              <p class="inline"><img src="../Images/inline.jpg"/></p>
            </body></html>
        """.trimIndent()
        val cssIndex = EpubCssIndex.parse(listOf("OPS/Styles/main.css" to ".hero { width: 100%; overflow: hidden; }"))

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = false,
            cssIndex = cssIndex
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())
        val images = document.select("img")

        assertEquals("horizontal-top", images[0].attr("data-lumi-bleed"))
        assertFalse(images[1].hasAttr("data-lumi-bleed"))
        assertEquals("true", document.selectFirst(".hero")!!.attr("data-lumi-media-wrapper"))
        assertEquals("true", document.selectFirst(".inline")!!.attr("data-lumi-media-wrapper"))
        assertTrue(output.contains("break-inside: avoid-column !important"))
        assertTrue(output.contains("height: auto !important"))
        assertTrue(output.contains("max-height: var(--lumi-content-height, 100vh) !important"))
    }

    @Test
    fun considersChapterInlineStylesWhenMarkingFullWidthMedia() {
        val source = """
            <html><head><style>.chapter-art img { width: 100vw; }</style></head><body>
              <p>&nbsp;&#x200B;</p><div class="chapter-art"><img src="../Images/banner.jpg"/></div><p>正文</p>
            </body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("horizontal-top", document.selectFirst("img")!!.attr("data-lumi-bleed"))
    }

    @Test
    fun keepsHalfWidthMediaInsideTheMargins() {
        val source = """
            <html><body><p>正文</p><div><img src="../Images/gm.png" width="12%"/></div></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertFalse(document.selectFirst("img")!!.hasAttr("data-lumi-bleed"))
    }

    @Test
    fun doesNotBleedFixedLayoutMedia() {
        val source = """
            <html><head><meta name="viewport" content="width=1200,height=1600"/></head>
            <body><img class="wide" src="../Images/banner.jpg"/><p>正文</p></body></html>
        """.trimIndent()
        val cssIndex = EpubCssIndex.parse(listOf("main.css" to "img.wide { width: 100%; }"))

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/page.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.PRE_PAGINATED,
            isCoverCandidate = false,
            cssIndex = cssIndex
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertFalse(document.selectFirst("img")!!.hasAttr("data-lumi-bleed"))
    }

    @Test
    fun scrolledFlowKeepsFullPageImagesAtNaturalHeight() {
        val source = """
            <html><body><img src="../Images/plate.jpg"/></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/plate.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        // 分页时整页图占满一屏，滚动阅读时按满宽 + 自然高度，避免中间大片空白。
        assertTrue(output.contains("html.lumi-scrolled body[data-lumi-media-only=\"true\"]"))
        assertTrue(output.contains("html.lumi-paginated.lumi-crop-page-image body[data-lumi-media-only=\"true\"]"))
        assertTrue(output.contains("html.lumi-scrolled.lumi-crop-page-image body[data-lumi-media-only=\"true\"]"))
        assertTrue(output.contains("state.imagePageCrop = config.imagePageCrop === true"))
    }

    @Test
    fun restoresLocatorAfterPaginationAndInvertsInclusiveProgression() {
        val source = """
            <html><body><p>Chapter</p></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        // 未分页时先把锚点排队，等 paginate() 算完页数再应用（否则会被夹到第 0 页丢掉）。
        assertTrue(output.contains("if (!state.ready) {"))
        assertTrue(output.contains("state.pendingLocator = target;"))
        assertTrue(output.contains("applyPendingLocator();"))
        // 书籍原排版的进度分数是"页尾"语义，必须按 ceil(f * N - ε) - 1 反解。
        assertTrue(output.contains("function pageFromProgression(fraction, total, inclusive)"))
        assertTrue(output.contains("Math.ceil(scaled - 0.000001) - 1"))
        assertTrue(output.contains("pageFromProgression(restoreProgression, state.total, state.restoreProgressionInclusive)"))
        assertTrue(output.contains("state.restoreProgressionInclusive = config.restoreProgressionInclusive === true"))
    }

    @Test
    fun scrolledFlowAlsoMovesBookBackgroundIntoViewportLayer() {
        val source = """
            <html><body class="zhizuobA1"><p>Chapter</p></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        // 上下滚动时底图不能铺在整篇文档上（cover 会被放大到整本书高度、滚动错位），
        // 必须在分页、滚动和只改色时同步随视口大小的固定层。
        assertTrue(output.contains("function applyPublisherBackgroundLayer()"))
        assertEquals(
            4,
            Regex("applyPublisherBackgroundLayer\\(\\);").findAll(output).count()
        )
        // 分页完成后同步一次阅读器自己的背景层，保证滚动模式下几何与视口一致。
        assertTrue(output.contains("applyReaderPageBackgroundLayer(state.readerBackgroundActive);"))
    }

    @Test
    fun scrolledFlowUsesOneTolerantViewportMetricForPagingAndChapterEdges() {
        val output = EpubDocumentTransformer.transform(
            EpubResource(
                "chapter.xhtml",
                "application/xhtml+xml",
                "<html><body><p>Short chapter</p></body></html>".toByteArray()
            ),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        assertEquals(1, Regex("function scrollMetrics\\(\\)").findAll(output).count())
        assertTrue(output.contains("var nonScrollable = maxScrollY <= tolerance"))
        assertTrue(output.contains("var layoutHeight = Math.max(fullClientHeight, window.innerHeight || 0)"))
        assertTrue(output.contains("var maxScrollY = Math.max(0, scrollHeight - layoutHeight)"))
        assertTrue(output.contains("function applyScrollability(metrics)"))
        assertTrue(output.contains("html.lumi-scrolled {\n  height: auto !important;\n  min-height: 0 !important;"))
        assertTrue(output.contains("body.style.minHeight = '0px'"))
        assertTrue(output.contains("var backgroundHeight = !state.fixed && state.flow === 'scrolled'"))
        assertTrue(output.contains("atTop: metrics.nonScrollable || metrics.scrollY <= metrics.tolerance"))
        assertTrue(output.contains("atBottom: metrics.nonScrollable ||"))
        assertTrue(output.contains("state.total = metrics.pageCount"))
        assertTrue(output.contains("metrics.scrollY + metrics.clientHeight * 0.42"))
        assertFalse(output.contains("window.scrollY + state.viewportHeight >= extent - 2"))
        assertFalse(output.contains("Math.ceil(scrollExtent / state.viewportHeight)"))
    }

    @Test
    fun reflowableOverflowFitPreservesPublisherContainerAndSkipsFullBleedContent() {
        val source = """
            <html><body>
              <div id="intro" style="width:300px;margin:1em auto;border:60px solid transparent;border-image:url('../Images/frame.png') 225 225 stretch">
                <img src="../Images/intro.jpg"/><p>Introduction</p>
              </div>
              <div data-lumi-bleed="horizontal"><div id="bleed-child">Banner</div></div>
              <div id="fixed" style="position:absolute;width:500px">Overlay</div>
            </body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertNotNull(document.selectFirst("#intro"))
        assertTrue(document.selectFirst("#intro")!!.attr("style").contains("border-image"))
        assertNotNull(document.selectFirst("#intro img"))
        assertTrue(output.contains("data-lumi-overflow-fit"))
        assertTrue(output.contains("function clearOverflowFits()"))
        assertTrue(output.contains("fitReflowableHorizontalOverflow();"))
        assertTrue(output.contains("element.style.setProperty('box-sizing', 'border-box', 'important')"))
        assertTrue(output.contains("element.style.setProperty('max-width', '100%', 'important')"))
        assertTrue(output.contains("element.style.setProperty('min-width', '0px', 'important')"))
        assertTrue(output.contains("element.closest('[data-lumi-bleed]')"))
        assertTrue(output.contains("style.position === 'absolute' || style.position === 'fixed'"))
        assertTrue(output.contains("restoreInlineProperty(element.style, name, original.value, original.priority)"))
    }

    @Test
    fun reflowableLayoutUsesThemeHorizontalInsetsAndWrapsOnlyOverflowingText() {
        val source = """
            <html style="margin:0 31px;padding:0 17px"><body style="margin:0 29px;padding:12px 23px">
              <blockquote style="margin-left:2em"><p id="separator">${"*".repeat(120)}</p></blockquote>
              <pre id="code">${".".repeat(120)}</pre>
              <table id="table"><tr><td>${".".repeat(120)}</td></tr></table>
              <div data-lumi-bleed="horizontal"><p>${"*".repeat(120)}</p></div>
              <p style="position:absolute">${"*".repeat(120)}</p>
            </body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertTrue(document.selectFirst("blockquote")!!.attr("style").contains("margin-left:2em"))
        assertTrue(output.contains("var publisherHorizontalInset = state.fixed ? Math.max(0,"))
        assertEquals(2, Regex("clearPublisherRootHorizontalInset\\(\\);").findAll(output).count())
        assertTrue(output.contains("function fitReflowableTextOverflow(inset, availableWidth, tolerance)"))
        assertTrue(output.contains("textNodeOverflowsReaderBox(node, inset, availableWidth, tolerance, range)"))
        assertTrue(output.contains("target.style.setProperty('overflow-wrap', 'anywhere', 'important')"))
        assertTrue(output.contains("target.style.setProperty('white-space', 'normal', 'important')"))
        assertTrue(output.contains("current.hasAttribute('data-lumi-bleed')"))
        assertTrue(output.contains("style.position === 'absolute' || style.position === 'fixed'"))
        assertTrue(output.contains("PRE|CODE|KBD|SAMP|TABLE"))
        assertTrue(output.contains("'overflow-wrap', 'white-space'"))
    }

    @Test
    fun fixedLayoutKeepsPublisherDesignBox() {
        val source = """
            <html><head><meta name="viewport" content="width=860,height=1146"/></head>
            <body><img src="../Images/page.jpg"/></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("page.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.PRE_PAGINATED
        ).toString(Charsets.UTF_8)

        // 固定版式的设计盒由脚本按出版方 viewport 设置，不能被样式表里的 100% 覆盖，
        // 否则整页会被再缩放一次，图片被裁、页面偏移。
        // 保留 flow，供后续根据页面实际结构选择手势。
        assertFalse(output.contains("if (state.fixed) state.flow = 'paginated';"))
        val bodyRule = Regex(
            """(?m)^body\[data-lumi-layout="pre_paginated"\] \{([^}]*)\}"""
        ).find(output)
        assertNotNull(bodyRule)
        val declarations = bodyRule!!.groupValues[1]
        // 注意别被 max-width 误伤：这里只禁止整页设计盒被 width/height: 100% 覆盖。
        assertFalse(Regex("(?m)^\\s*width:\\s*100%").containsMatchIn(declarations))
        assertFalse(Regex("(?m)^\\s*height:\\s*100%").containsMatchIn(declarations))
        assertTrue(declarations.contains("max-width: none !important"))
        assertTrue(declarations.contains("max-height: none !important"))
        assertTrue(declarations.contains("overflow: hidden !important"))
        assertTrue(output.contains("classList.toggle('lumi-fixed-layout', state.fixed)"))
        assertTrue(output.contains("body.style.setProperty('position', 'fixed', 'important')"))
        assertTrue(output.contains("body.style.setProperty('left', fixedLeft + 'px', 'important')"))
        assertTrue(output.contains("body.style.setProperty('top', fixedTop + 'px', 'important')"))
        assertTrue(output.contains("document.documentElement.style.setProperty('overflow', 'hidden', 'important')"))
    }

    @Test
    fun expandsVectorOnlyFirstDocumentAsCover() {
        val source = """
            <html><body><svg viewBox="0 0 1200 1800"><text x="100" y="200">Book title</text></svg></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/cover.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE,
            isCoverCandidate = true
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("true", document.body().attr("data-lumi-cover"))
        assertEquals("true", document.selectFirst("svg")!!.attr("data-lumi-cover-media"))
    }

    @Test
    fun removesActiveContentButPreservesPublisherLayout() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml">
              <head>
                <meta http-equiv="refresh" content="0;url=https://example.com"/>
                <meta http-equiv="Content-Security-Policy" content="script-src 'none'"/>
                <link rel="stylesheet" href="../Styles/book.css"/>
                <style>.hero { display:grid; --accent:red; }</style>
                <script src="publisher.js">alert('x')</script>
              </head>
              <body onload="steal()">
                <p id="target" class="hero" style="float:left" onclick="steal()">Publisher text</p>
                <svg viewBox="0 0 100 100"><text>SVG text</text></svg>
                <iframe src="https://example.com"></iframe>
                <object data="payload.bin"></object>
                <form action="https://example.com" method="post"><button formaction="https://example.com">Send</button></form>
              </body>
            </html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals(0, document.select("script[src], iframe, object, embed, meta[http-equiv=refresh], meta[http-equiv=Content-Security-Policy]").size)
        assertFalse(document.selectFirst("body")!!.hasAttr("onload"))
        assertFalse(document.selectFirst("p")!!.hasAttr("onclick"))
        assertFalse(document.selectFirst("form")!!.hasAttr("action"))
        assertFalse(document.selectFirst("button")!!.hasAttr("formaction"))
        assertEquals("../Styles/book.css", document.selectFirst("link[rel=stylesheet]")!!.attr("href"))
        assertEquals("float:left", document.selectFirst("p")!!.attr("style"))
        assertNotNull(document.selectFirst("svg[viewBox]"))
        assertTrue(output.contains("window.LumiReader"))
        assertTrue(output.contains("syncToPage: syncToPage"))
        assertTrue(output.contains("goToProgression: goToProgression"))
        assertTrue(output.contains("currentPosition: function () { return currentPagePayload(); }"))
        assertTrue(output.contains("documentHref: window.location.href"))
        assertTrue(output.contains("Math.floor(normalized * state.total)"))
        assertTrue(output.contains("notificationSerial !== pageNotifySerial"))
        assertFalse(output.contains("ResizeObserver(document.body"))
        assertFalse(output.contains("MutationObserver(document.body"))
        assertFalse(output.contains("window.scrollX / window.innerWidth"))
        assertTrue(output.contains("translate3d("))
        assertTrue(output.contains("pageOffsets"))
        assertTrue(output.contains("event.preventDefault()"))
        assertTrue(output.contains("{ passive: false }"))
        assertTrue(output.contains("applyReaderOverrides"))
        assertTrue(output.contains("lumi-reader-overrides"))
        assertTrue(output.contains("new Intl.Segmenter"))
        assertTrue(output.contains("appendBionicCjkRun"))
        assertTrue(output.contains("targetLength = fixation ? 2 : 3"))
        assertFalse(output.contains("cjkIndex += 2"))
        assertTrue(output.contains("@font-face"))
        assertTrue(output.contains("config.fontUrl ? String(config.fontUrl) : ''"))
        assertTrue(output.contains("Lumi Reader Override"))
        assertTrue(output.contains("config.textColor"))
        assertTrue(output.contains("config.textAlignment"))
        assertTrue(output.contains("config.letterSpacingDp"))
        assertTrue(output.contains("config.fontWeightDescriptor"))
        assertTrue(output.contains("setReaderAlignment(legacyAlignment ? '' : textAlignment)"))
        assertTrue(output.contains("override('text-align-last', mode === 'justify' ? 'start' : 'auto')"))
        assertTrue(output.contains("adjustReaderPunctuationLines();"))
        assertTrue(output.contains("findText"))
        assertTrue(output.contains("version: 2"))
        assertTrue(output.contains("lumi-highlight-layer"))
        assertTrue(output.contains("rebuildHighlightLayer"))
        assertTrue(output.contains("range.getClientRects()"))
        assertTrue(output.contains("block.style.borderRadius"))
        assertTrue(output.contains("lumi-search-highlight-block"))
        assertTrue(output.contains("@keyframes lumi-search-highlight-pulse"))
        assertTrue(output.contains("searchHighlightTimer = setTimeout"))
        assertTrue(output.contains("clearTimeout(searchHighlightTimer)"))
        assertTrue(output.contains("CSS.highlights"))
        assertTrue(output.contains("::highlight("))
        assertTrue(output.contains("data-lumi-rule-style"))
        assertTrue(output.contains("applyReaderTextConversion(config)"))
        assertTrue(output.contains("config.chineseSource"))
        assertTrue(output.contains("config.punctuationWidth"))
        assertTrue(output.contains("convertChineseText(String(value || ''), state.chineseMap)"))
        assertTrue(output.contains("quoteRange(target)"))
        assertTrue(output.contains("post('searchResult'"))
        assertTrue(output.contains("clearSearchHighlight"))
        assertTrue(output.contains("textNode.__lumiOriginalText"))
        assertTrue(output.contains("writingMode"))
        assertTrue(output.contains("reverseAxis: state.reverseAxis"))
        assertTrue(output.contains("pageSerial: pageNotifySerial"))
        assertTrue(output.contains("function currentPagePayload()"))
        assertTrue(output.contains("edgeTapLeft: -1, edgeTapRight: 1"))
        assertTrue(output.contains("turnByDirection(state.edgeTapLeft, true)"))
        assertTrue(output.contains("turnByDirection(state.edgeTapRight, true)"))
        assertTrue("Manual page turns stop auto-scroll before notifying the bridge", Regex(
            """function turnByDirection\(direction, manual\)\s*\{\s*if \(manual\)\s*\{\s*setAutoScrollSpeed\(0\);\s*post\('manualScroll', \{\}\);\s*\}"""
        ).containsMatchIn(output))
        assertTrue(output.contains("if (state.nativePaging) post('tap', { zone: 'left' })"))
        assertTrue(output.contains("if (state.nativePaging) post('tap', { zone: 'right' })"))
        assertTrue(output.contains("if (state.nativePaging || state.flow !== 'paginated'"))
        assertTrue(output.contains("else post('tap', { zone: 'center' })"))
        assertTrue(output.contains("post('image', {"))
        assertTrue(output.contains("imageLongPressTimer"))
        assertTrue(output.contains("var initialAnchor = event.target && event.target.closest ?"))
        assertTrue(output.contains("initialAnchor && isFootnoteReference(initialAnchor) ? null"))
        assertTrue(output.contains("document.addEventListener('contextmenu'"))
        assertFalse(output.contains("if (imageTap && !centerImageTap) {"))
        assertTrue(output.contains("var centerImageTap = imageTap"))
        assertTrue(output.contains("var footnoteAnchor = anchor && isFootnoteReference(anchor)"))
        assertTrue(output.contains("var imageTap = !footnoteAnchor && !touchPaging"))
        assertTrue(output.contains("var isTap = !footnoteAnchor && !touchPaging"))
        assertTrue(output.contains("var isCoverMedia = image.getAttribute('data-lumi-cover-media') === 'true'"))
        assertTrue(output.contains("(!anchor || coverImageTap)"))
        assertTrue(output.contains("previewImageAt(event.target, touch.clientX, touch.clientY)"))
        assertFalse(output.contains("postImagePreview(tappedImage)"))
        assertTrue(output.contains("interactiveFromTarget(image)"))
        assertTrue(output.contains("area[href]"))
        assertTrue(output.contains("img[usemap]"))
        assertTrue(output.contains("img[ismap]"))
        assertTrue(output.contains("image.hasAttribute('usemap')"))
        assertTrue(output.contains("!interactiveTarget"))
        assertTrue(output.contains("--lumi-column-gap"))
        assertTrue(output.contains("var publisherHorizontalInset = state.fixed ? Math.max(0,"))
        assertTrue(output.contains("right: publisherHorizontalInset + state.insets.right"))
        assertTrue(output.contains("left: publisherHorizontalInset + state.insets.left"))
        // 固定排版书籍同样遵守页边距：先按“视口减去 insets”缩放，再按 insets 偏移。
        assertTrue(output.contains("var fixedInset = readerBox()"))
        assertTrue(output.contains("state.viewportWidth - fixedInset.left - fixedInset.right"))
        assertTrue(output.contains("state.viewportHeight - fixedInset.top - fixedInset.bottom"))
        // 裁切填满时居中偏移为负，必须原样保留；不裁切时才把负偏移钳成 0。
        assertTrue(output.contains("var cropping = state.imagePageCrop && isMediaOnlyPage()"))
        assertTrue(output.contains("var fixedLeft = Math.round(fixedInset.left + (cropping ? offsetX : Math.max(0, offsetX)))"))
        assertFalse(output.contains("Math.max(0, (state.viewportWidth - designWidth * scale) / 2)"))
        assertTrue(output.contains("html.lumi-scrolled"))
        assertTrue(output.contains("overflow-y: auto !important"))
        assertTrue(output.contains("config.transition === 'curl'"))
        assertTrue(output.contains("nativePaging: false"))
        assertTrue(output.contains("state.nativePaging = config.nativePaging === true"))
        assertTrue(output.contains("var shouldTurn = !state.nativePaging"))
        assertTrue(output.contains("preservePublisherBackground"))
        assertTrue(output.contains("lumi-ignore-publisher-background"))
        assertTrue(output.contains("replace(/\\s+/g, '')"))
        assertTrue(output.contains("root.style.setProperty('background-image', 'none', 'important')"))
        assertTrue(output.contains("root.style.setProperty('background-color', 'transparent', 'important')"))
        assertTrue(output.contains("var bodyStyle = window.getComputedStyle(document.body)"))
        assertTrue(output.contains("function publisherBackgroundSource(rootStyle, bodyStyle)"))
        assertTrue(output.contains("if (hasPublisherBackgroundImage(bodyStyle)) return bodyStyle;"))
        assertTrue(output.contains("if (hasPublisherBackgroundImage(rootStyle)) return rootStyle;"))
        assertTrue(output.contains("var computed = publisherBackgroundComputed(rootStyle, bodyStyle)"))
        assertFalse(output.contains("var computed = bodyHasPaint ?"))
        assertFalse(output.contains("var source = hasPaint(rootStyle) ? rootStyle"))
        assertTrue(output.contains("lumi-publisher-background"))
        assertTrue(output.contains("width: state.viewportWidth + 'px'"))
        assertTrue(output.contains("height: backgroundHeight + 'px'"))
        assertTrue(output.contains("layer.style.setProperty('background-size', computed.size, 'important')"))
        assertTrue(output.contains("document.documentElement.insertBefore(layer, document.body)"))
        assertTrue(output.contains("document.body.style.setProperty('background-image', 'none', 'important')"))
        assertTrue(output.contains("if (!source) return"))
        assertTrue(output.contains("var liveLocator = state.ready && geometryChanged ? currentLocator() : null"))
        assertTrue(output.contains("if (liveLocator) state.pendingLocator = liveLocator"))
        assertFalse(output.contains("caretRangeFromPoint(2, 2)"))
        assertTrue(output.contains("logicalPage !== state.page"))
        assertTrue(output.contains("Math.floor(restoreProgression * state.total + 0.000001)"))
        assertTrue(output.contains("body.style.transform = 'translate3d('"))
        assertTrue(output.contains("contain: strict"))
        assertTrue(output.contains("upper.style.clipPath = clip"))
        assertTrue(output.contains("var forward = pageStageTo > pageStageFrom"))
        assertTrue(output.contains("pageStageTarget.style.clipPath = 'inset(0)'"))
        assertTrue(output.contains("if (pageStageActive) {"))
        assertTrue(output.contains("settleActivePageStageForInput(true);"))
        assertTrue(output.contains("{ passive: true, capture: true }"))
        assertTrue(output.contains("animationGeneration !== pageStageGeneration"))
        assertTrue(output.contains("pageStageDurationOverride"))
        assertTrue(output.contains("next: function () { turnByDirection(1); }"))
        assertTrue(output.contains("previous: function () { turnByDirection(-1); }"))
        assertTrue(output.contains("state.page = targetPage;"))
        assertFalse(output.contains("rotateY("))
        assertTrue(output.contains("source.offsetHeight + 'px'"))
        assertTrue(output.contains("pageStageActive || touchPaging"))
        assertTrue(output.contains("target.closest('#lumi-page-stage')"))
        assertTrue(output.contains("post('selectionCleared', {})"))
        assertTrue(output.contains("var hasSelection ="))
        assertTrue(output.contains("clearDocumentSelection()"))
        assertTrue(output.contains("removeAllRanges()"))
        assertTrue(output.contains("window.devicePixelRatio"))
        assertTrue(output.contains("range.getClientRects()"))
        assertTrue(output.contains("selectionDispatchTimer"))
        assertTrue(output.contains("left: left"))
        assertTrue(output.contains("bottom: bottom"))
        assertFalse(output.contains("background: transparent !important"))
        assertFalse(Regex("""html\s*,\s*body\s*\{[^}]*box-sizing\s*:\s*border-box""").containsMatchIn(output))
    }

    @Test
    fun preservesFootnoteSemanticsAndInjectsPopoverSupport() {
        val source = """
            <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
              <body>
                <p>Text<a id="ref-1" epub:type="noteref" role="doc-noteref" href="notes.xhtml#note-1">1</a></p>
                <aside id="local-note" epub:type="footnote" role="doc-footnote"><p>Local note</p></aside>
              </body>
            </html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("OPS/Text/chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("noteref", document.selectFirst("#ref-1")!!.attr("epub:type"))
        assertEquals("doc-noteref", document.selectFirst("#ref-1")!!.attr("role"))
        assertEquals("footnote", document.selectFirst("#local-note")!!.attr("epub:type"))
        assertTrue(output.contains("#lumi-footnote-popover"))
        assertTrue(output.contains("a[id*=\"footnotebookmark_start_\"]"))
        assertTrue(output.contains("min-width: 28px"))
        assertTrue(output.contains("width: 20px !important"))
        assertTrue(output.contains("background: #fff"))
        assertTrue(output.contains("box-shadow: 0 24px 72px"))
        assertTrue(output.contains("@keyframes lumi-footnote-enter"))
        assertTrue(output.contains("@keyframes lumi-footnote-exit"))
        assertTrue(output.contains("data-state=\"closing\""))
        assertTrue(output.contains("isFootnoteReference"))
        assertTrue(output.contains("hasFootnoteMarkerLabel"))
        assertTrue(output.contains("footnotebookmark"))
        assertTrue(output.contains("isFootnoteBacklinkHint"))
        assertTrue(output.contains("showFootnotePopover"))
        assertTrue(output.contains("fetch(resourceUrl"))
        assertTrue(output.contains("post('link', { href: anchor.href })"))
        // 逻辑章节会通过 <base> 解析图片/CSS；原始 `href="#note"` 仍须视为当前 DOM，
        // 否则绝对 URL 会落到物理章节，被误判成跨文档链接，注释正文就留在正文流里。
        assertTrue(output.contains("rawHref.charAt(0) === '#'"))
        assertTrue(output.contains("var sameDocument = isSameDocumentLink(anchor, url)"))
        assertTrue(output.contains("loadFootnoteTarget(url, fragment, !!sameDocumentUrl)"))
        // 原排版：注释正文由气泡呈现，正文流里不再重复显示；标记不画下划线。
        assertTrue(output.contains("resolveFootnoteBodies()"))
        assertTrue(output.contains("pairSameDocumentFootnoteBodies"))
        assertTrue(output.contains("lumi-footnote-auto-"))
        assertTrue(output.contains("""[data-lumi-footnote-body="true"]"""))
        assertTrue(output.contains("""display: none !important"""))
        assertTrue(output.contains("""a[data-lumi-footnote-ref="true"]"""))
        assertTrue(output.contains("""text-decoration: none !important"""))
        assertTrue(output.contains("""node.removeAttribute('data-lumi-footnote-body')"""))
    }

    @Test
    fun marksFixedLayoutWithoutReplacingItsViewport() {
        val source = """
            <html><head><meta name="viewport" content="width=1200,height=1600"/></head>
            <body><svg viewBox="0 0 1200 1600"/></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("page.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.PRE_PAGINATED
        ).toString(Charsets.UTF_8)
        val document = Jsoup.parse(output, "", Parser.xmlParser())

        assertEquals("pre_paginated", document.body().attr("data-lumi-layout"))
        assertEquals(1, document.select("meta[name=viewport]").size)
        assertEquals("width=1200,height=1600", document.selectFirst("meta[name=viewport]")!!.attr("content"))
        assertFalse(output.contains("img, svg, video, canvas"))
        // 设计画布必须保留 1200x1600，再由脚本等比缩放；先 max-width:100% 会二次缩小。
        assertTrue(output.contains("max-width: none !important"))
        assertFalse(output.contains("body[data-lumi-layout=\"pre_paginated\"] {\n  width: 100%"))
        // 只有实际识别为单媒体页的固定版式章节才跨 spine 翻页；不能把所有固定版式书
        // 都假定为“一章一页”。
        assertTrue(output.contains("if (state.fixed && isMediaOnlyPage()) return;"))
        assertTrue(output.contains("state.flow === 'scrolled' && state.fixed && isMediaOnlyPage()"))
        assertTrue(output.contains("state.fixed && !isMediaOnlyPage()"))
        assertTrue(output.contains("direction: dy < 0 ? 1 : -1, animated: true"))
        // 媒体解码异常不能让 body 永远保持 visibility:hidden。
        assertTrue(output.contains("Promise.race([settled, timeout])"))
    }

    @Test
    fun readerBackgroundOnlyYieldsToBookImageBackgrounds() {
        val source = """
            <html><body><p>Chapter</p></body></html>
        """.trimIndent()

        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        // Reader background drives the page paper fallback and auto text color.
        assertTrue(output.contains("state.readerBackgroundColor = config.backgroundColor"))
        assertTrue(output.contains("state.autoTextColor = config.autoTextColor"))
        assertTrue(output.contains("if (state.readerBackgroundColor) color = state.readerBackgroundColor;"))
        assertTrue(output.contains("applyReaderAutoTextColor(config, readerBackgroundActive)"))
        assertTrue(output.contains("lumi-reader-auto-text"))
        // Only image/gradient book backgrounds keep the book paper; plain colors lose.
        assertTrue(output.contains("function hasPublisherBackgroundImage(style)"))
        assertTrue(output.contains("function publisherBackgroundSource(rootStyle, bodyStyle)"))
        assertTrue(output.contains("if (hasPublisherBackgroundImage(bodyStyle)) return bodyStyle;"))
        assertTrue(output.contains("if (hasPublisherBackgroundImage(rootStyle)) return rootStyle;"))
        assertTrue(output.contains("function publisherBackgroundComputed(rootStyle, bodyStyle)"))
        assertTrue(output.contains("var source = publisherBackgroundSource(rootStyle, bodyStyle);"))
        assertTrue(output.contains("state.publisherHasImageBackground = hasPublisherBackgroundImage(source)"))
        assertTrue(output.contains("if (!state.publisherHasImageBackground || !computed) return;"))
        assertTrue(
            output.contains(
                "var readerBackgroundActive = !state.publisherPaintOnly &&"
            )
        )
        // 「原排版」套装下阅读器完全不参与配色。
        assertTrue(output.contains("state.publisherPaintOnly = config.publisherPaintOnly === true"))
        assertTrue(output.contains("publisherNightShade\n        ? Object.assign({}, config, { textColor: '#e8e8ea' })"))
    }

    @Test
    fun clearingDocumentSelectionPreservesTheScrolledReadingPosition() {
        val source = "<html><body><p>Chapter text</p></body></html>"
        val output = EpubDocumentTransformer.transform(
            EpubResource("chapter.xhtml", "application/xhtml+xml", source.toByteArray()),
            EpubRenditionLayout.REFLOWABLE
        ).toString(Charsets.UTF_8)

        assertTrue(output.contains("if (!hadSelection) return false"))
        assertTrue(output.contains("document.scrollingElement || document.documentElement || document.body"))
        assertTrue(output.contains("restoreSelectionScroll()"))
        assertTrue(output.contains("window.requestAnimationFrame(restoreSelectionScroll)"))
        assertFalse(output.contains("selection.collapse(document.body || document.documentElement, 0)"))
    }
}
