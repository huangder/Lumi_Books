package com.huangder.lumibooks.util.parser

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.ImageSpan
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import android.view.View
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.ui.reader.applyReaderTextAlignment
import com.huangder.lumibooks.ui.reader.engine.PageContentView
import com.huangder.lumibooks.ui.reader.engine.PageLayoutEngine
import com.huangder.lumibooks.ui.reader.engine.ReaderFloat
import com.huangder.lumibooks.ui.reader.engine.ReaderKeepTogether
import com.huangder.lumibooks.ui.reader.engine.ReaderLineGeometry
import com.huangder.lumibooks.ui.reader.engine.floatBounds
import com.huangder.lumibooks.ui.reader.engine.illustratedText
import com.huangder.lumibooks.ui.reader.wrapReaderImages
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Generated pages and pixels only. No external EPUB, network or fonts required. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 35], application = Application::class, qualifiers = "zh-rCN-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpubReaderIllustrationTest {
    @get:Rule val temporary = TemporaryFolder()
    private val context get() = RuntimeEnvironment.getApplication()
    private val prose = "清晨我沿着新修的小路向花园走去小松鼠正忙着采集松果".repeat(12)
    private val picture = """<img src="../art/pic.png"/>"""

    private fun book(html: String, css: String = "", body: String = "", keep: Boolean = true): EpubParser {
        val path = temporary.newFile("new.epub")
        val bitmap = Bitmap.createBitmap(640, 960, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        bitmap.recycle()
        ZipOutputStream(path.outputStream()).use { zip ->
            fun entry(name: String, data: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data.toByteArray())
                zip.closeEntry()
            }
            entry("META-INF/container.xml", """<container xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                <rootfiles><rootfile full-path="book.opf"/></rootfiles></container>""")
            entry("book.opf", """<package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>观察日记</dc:title></metadata>
                <manifest><item id="body" href="text/body.xhtml" media-type="application/xhtml+xml"/>
                <item id="css" href="style/paper.css" media-type="text/css"/>
                <item id="img" href="art/pic.png" media-type="image/png"/></manifest>
                <spine><itemref idref="body"/></spine></package>""")
            entry("style/paper.css", css)
            entry("text/body.xhtml", """<html xmlns="http://www.w3.org/1999/xhtml"><head>
                <link rel="stylesheet" href="../style/paper.css" /></head><body $body>$html</body></html>""")
            zip.putNextEntry(ZipEntry("art/pic.png"))
            zip.write(png)
            zip.closeEntry()
        }
        return EpubParser(context).apply {
            firstLineIndentChars = 2f
            paragraphSpacingDp = 2f
            preserveEpubBackground = keep
            parse(path.absolutePath)
        }
    }

    private inline fun <reified T> Spanned.spans() = getSpans(0, length, T::class.java)
    private fun engine(w: Int = 400, h: Int = 720, font: Float = 16f) = PageLayoutEngine().apply {
        configure(w, h, font, 2f, 1.45f, marginLeftPx = 0f, marginRightPx = 0f,
            marginTopPx = 0f, marginBottomPx = 0f, chapterCount = 1, textAlignment = ReaderTextAlignment.JUSTIFY)
    }

    @Test fun repeatedSourceKeepsOccurrenceWidthInlineBaselineCaptionAndLink() {
        val parser = book("""<p>标记<img src="../art/pic.png" style="width:1em"/>结束</p>
            <figure><a href="detail.xhtml">$picture</a><figcaption>图一</figcaption></figure>
            <div style="width:80%"><img src="../art/pic.png" width="50%"/></div>
            <p>收尾</p>""", "figure {width: 35%} figure > a img {width:100%}")
        try {
            val text = parser.getChapterContent(0, 400, 720, 16f) as Spanned
            val images = text.spans<ImageSpan>().sortedBy { text.getSpanStart(it) }
            assertEquals(3, images.size)
            assertTrue(text.contains("标记\uFFFC结束"))
            assertTrue(images.all { it.source == "../art/pic.png" })
            assertEquals(ImageSpan.ALIGN_BASELINE, images.first().verticalAlignment)
            assertTrue(images.first().drawable.bounds.height() in 1..20)
            assertEquals(140, images[1].drawable.bounds.width())
            assertEquals(160, images[2].drawable.bounds.width())
            val pos = text.getSpanStart(images[1])
            assertEquals("detail.xhtml", text.getSpans(pos, pos + 1, URLSpan::class.java).single().url)
            assertTrue(text.spans<ReaderArt>().any { it.spec.caption })
            val caption = text.indexOf("图一")
            assertTrue(text.getSpans(caption, caption + 1, LeadingMarginSpan::class.java).isEmpty())
            assertTrue(text.getSpans(caption, caption + 1, AlignmentSpan::class.java).any {
                it.alignment == Layout.Alignment.ALIGN_CENTER })
        } finally { parser.close() }
    }

    @Test fun embeddedRasterHasNoDecodedPixelsDuringPageCounting() {
        val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        bitmap.recycle()
        val data = android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP)
        val parser = book("""<p>样本</p><img src="data:image/png;base64,$data" width="25%"/>""")
        try {
            val text = parser.getChapterContentForPagination(0, 400, 720, 16f) as Spanned
            val image = text.spans<ImageSpan>().single().drawable
            assertEquals(100, image.bounds.width())
            assertEquals(50, image.bounds.height())
            val pixels = image as ReaderImagePixelSource
            assertNull(pixels.peekReaderBitmap())
            assertEquals(0, parser.decodedImageCacheSizeForTest())
            assertEquals(Color.RED, pixels.acquireReaderBitmap()!!.getPixel(5, 5))
            assertEquals(1, parser.decodedImageCacheSizeForTest())
        } finally { parser.close() }
    }

    @Test fun relativeCapsUseTheirParentAndInlineVectorsOpenAsOriginals() {
        val parser = book("""<div style="width:80%;max-width:60%"><img src="../art/pic.png"
            style="width:75%;max-width:50%"/></div><p>第二幅</p>
            <div><img src="../art/pic.png" height="6em"/></div>
            <p>标记<svg width="1em" height="1em" viewBox="0 0 24 24"
            xmlns="http://www.w3.org/2000/svg"><path d="M0 0h24v24H0z"/></svg>末尾</p>""")
        try {
            val text = parser.getChapterContent(0, 400, 720, 16f) as Spanned
            val items = text.spans<ImageSpan>().sortedBy { text.getSpanStart(it) }
            assertEquals(listOf(120, 64, 16), items.map { it.drawable.bounds.width() })
            val vector = requireNotNull(items.last().source)
            assertTrue(text.contains("标记\uFFFC末尾"))
            assertTrue(vector.startsWith("data:image/svg+xml;base64,"))
            val path = temporary.root.resolve("new.epub")
            com.huangder.lumibooks.util.epub.EpubRenderSession.open(path.absolutePath).use { session ->
                for (item in items) {
                    val url = requireNotNull(session.imageUrl(0, item.source!!))
                    val original = requireNotNull(session.readImageUrl(url))
                    if (item.source == vector) {
                        assertEquals("image/svg+xml", original.mediaType)
                        assertTrue(original.bytes.toString(Charsets.UTF_8).contains("<path"))
                    } else assertEquals("image/png", original.mediaType)
                }
            }
        } finally { parser.close() }
    }

    @Test fun tableColumnsListAndPositionedTextKeepReadingOrderAndEmphasis() {
        val parser = book("""<div style="column-count:2"><h2><span>第七日</span><br/>采集</h2>
            <h3>早上</h3><p>一段<strong>强调</strong><i>斜体</i><u>下划线</u></p>
            <table><tr><th>类别</th><td>松果</td><td>$picture</td></tr></table>
            <div style="position:absolute">观察</div><p class="end">署名</p></div>
            <ol start="3"><li>清点</li><li>整理</li></ol><hr/><blockquote>附记</blockquote>""",
            ".end {text-align:right;font-style:italic} h3 {color:#fff}")
        try {
            val text = applyReaderTextAlignment(parser.getChapterContent(0, 400, 720, 16f),
                ReaderTextAlignment.JUSTIFY) as Spanned
            val words = listOf("第七日", "采集", "早上", "强调", "斜体", "下划线", "类别", "松果",
                "\uFFFC", "观察", "署名", "3. 清点", "4. 整理", "───", "附记")
            var pos = -1
            for (word in words) {
                assertTrue("$word in $text", text.indexOf(word) > pos)
                pos = text.indexOf(word)
            }
            assertTrue(text.spans<ReaderBlock>().any { it.role == ReaderBlockRole.NUMBER })
            assertTrue(text.spans<ReaderBlock>().any { it.role == ReaderBlockRole.QUOTE })
            assertTrue(text.spans<StyleSpan>().any { it.style == Typeface.BOLD })
            assertTrue(text.spans<StyleSpan>().any { it.style == Typeface.ITALIC })
            assertTrue(text.spans<UnderlineSpan>().isNotEmpty())
            val end = text.indexOf("署名")
            assertTrue(text.getSpans(end, end + 1, AlignmentSpan::class.java).any {
                it.alignment == Layout.Alignment.ALIGN_OPPOSITE })
        } finally { parser.close() }
    }

    @Test fun imageOnlyBackgroundAlwaysFitsAndHasNoTrailingPage() = runBlocking {
        val parser = book("""<h1 hidden="hidden">目录</h1><p>&#160;</p>""",
            ".poster { background:url('../art/pic.png') no-repeat center }", "class='poster'", keep = false)
        try {
            for ((w, h) in listOf(400 to 720, 700 to 330)) {
                val text = parser.getChapterContent(0, w, h, 16f) as Spanned
                assertEquals("\uFFFC", text.toString())
                assertEquals(1, engine(w, h).layout(0, text).totalPages)
                val image = text.spans<ImageSpan>().single()
                assertEquals("../art/pic.png", image.source)
                assertTrue(image.drawable.bounds.height() <= h)
                assertTrue(image.drawable.bounds.width() <= w)
                assertEquals(2f / 3, image.drawable.bounds.width().toFloat() / image.drawable.bounds.height(), .005f)
            }
        } finally { parser.close() }
    }

    @Test fun paperObeysThemeAndDoesNotChangeOffsets() {
        val parser = book("<p>正文</p>$picture<p>继续</p>",
            "body {background-image:url(../art/pic.png)}")
        try {
            val source = parser.getChapterContent(0, 400, 720, 16f) as Spanned
            val page = wrapReaderImages(source) as Spanned
            val bitmap = Bitmap.createBitmap(400, 720, Bitmap.Config.ARGB_8888)
            for (paper in listOf(Color.WHITE, Color.BLACK)) {
                bitmap.eraseColor(paper)
                page.spans<ReaderPaper>().single().drawable.draw(Canvas(bitmap))
                val pixel = bitmap.getPixel(15, 15)
                if (paper == Color.WHITE) assertTrue(Color.green(pixel) >= 200)
                else assertTrue(Color.red(pixel) in 1..55)
            }
            bitmap.recycle()
            parser.preserveEpubBackground = false
            parser.clearHtmlCache()
            val plain = parser.getChapterContent(0, 400, 720, 16f) as Spanned
            assertEquals(page.toString(), plain.toString())
            assertTrue(plain.spans<ReaderPaper>().isEmpty())
            assertEquals(1, plain.spans<ReaderArt>().size)
        } finally { parser.close() }
    }

    @Test fun leftAndRightFloatShareBreaksWithSelectionAndPageView() = runBlocking {
        val parser = book("""<div class="left">$picture</div><p>$prose</p>
            <div class="right">$picture</div><p>$prose</p>""",
            ".left,.right {width:35%} .left {float:left} .right {float:right} div img {width:100%}")
        try {
            val source = applyReaderTextAlignment(parser.getChapterContent(0, 400, 720, 16f),
                ReaderTextAlignment.JUSTIFY)
            val engine = engine()
            val chapter = engine.layout(0, source)
            val body = chapter.illustratedText(source) as Spanned
            assertEquals(source.toString(), body.toString())
            assertEquals(2, body.spans<ReaderFloat>().size)
            assertTrue((source as Spanned).spans<ReaderFloat>().isEmpty())
            val geometry = ReaderLineGeometry(chapter.staticLayout, body, Layout.JUSTIFICATION_MODE_INTER_CHARACTER)
            for (floating in body.spans<ReaderFloat>()) {
                val offset = body.getSpanStart(floating)
                val page = chapter.pages.single { offset in it.startCharOffset until it.endCharOffset }
                assertTrue(body.getSpanEnd(floating) <= page.endCharOffset)
                val layout = chapter.staticLayout
                val rect = body.floatBounds(layout, floating)!!.second
                val line = layout.getLineForVertical(rect.top.toInt() + 2)
                val opening = layout.getLineStart(line)
                val first = checkNotNull(geometry.horizontalRange(line, opening, opening + 1))
                assertEquals(if (floating.right) 32f else rect.right + 8f + 32f, first.left, 1f)
                assertEquals(first.left, geometry.horizontalPosition(opening)!!, 1f)
                assertEquals(opening, geometry.offsetForHorizontal(line, first.left + 1f))
                assertEquals(opening + 1, geometry.offsetForHorizontal(line, first.right - 1f))
                val next = checkNotNull(geometry.lineRange(line + 1))
                if (floating.right) assertEquals(rect.left - 8f, next.right, 1f)
                else assertEquals(rect.right + 8f, next.left, 1f)
                assertEquals(layout.getLineStart(line + 1), geometry.offsetForHorizontal(line + 1, next.left))
                val full = geometry.lineRange(layout.getLineForVertical(rect.bottom.toInt()) + 1)!!
                assertEquals(400f, full.right, 1f)
                assertEquals(0f, full.left, 1f)
                val view = PageContentView(context)
                view.configure(16f, Color.BLACK, 1.45f, 2f, marginLeftPx = 0f, marginRightPx = 0f,
                    marginTopPx = 0f, marginBottomPx = 0f, textAlignment = ReaderTextAlignment.JUSTIFY)
                view.setPageContent(body, page.startCharOffset, page.endCharOffset)
                view.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, 400, 720)
                val actual = view.textView.text as Spanned
                val local = actual.spans<ReaderFloat>().first { it.right == floating.right }
                val box = actual.floatBounds(view.textView.layout, local)!!.second
                val hit = view.getImageAt(box.centerX(), box.centerY())
                assertEquals("../art/pic.png", hit?.source)
                assertNull(view.getImageAt(if (floating.right) 10f else 390f, box.centerY()))
                view.clear()
            }
            val last = body.spans<ReaderFloat>().maxOf { body.getSpanStart(it) }
            val window = engine.layoutWindow(0, source, last, source.length)
            val preview = window.illustratedText(source)
            val firstPage = window.pages.first()
            val slice = preview.subSequence(firstPage.startCharOffset, firstPage.endCharOffset) as Spanned
            assertEquals(1, slice.spans<ReaderFloat>().size)
            assertTrue(slice.spans<ReaderFloat>().single().right)
            assertEquals(source.toString(), preview.toString())
            assertEquals(last, firstPage.startCharOffset)
            for ((w, font) in listOf(220 to 16f, 400 to 32f)) {
                val narrow = parser.getChapterContent(0, w, 720, font)
                val layout = engine(w, 720, font).layout(0, narrow)
                assertTrue((layout.staticLayout.text as Spanned).spans<ReaderFloat>().isEmpty())
            }
        } finally { parser.close() }
    }

    @Test fun sideArtShrinksBeforeCenteringAndKeepsItsSourceDimensions() = runBlocking {
        val parser = book("""<h1>雨后</h1><div class="aside">$picture</div><p>$prose</p>""",
            ".aside {float:right;width:40%} .aside img {width:100%}")
        try {
            val source = parser.getChapterContent(0, 294, 660, 20f) as Spanned
            val original = source.spans<ImageSpan>().single().drawable
            val originalBounds = android.graphics.Rect(original.bounds)
            val chapter = engine(294, 660, 20f).layout(0, source)
            val body = chapter.illustratedText(source) as Spanned
            val float = body.spans<ReaderFloat>().single()
            val (_, rect) = body.floatBounds(chapter.staticLayout, float)!!
            assertTrue(float.right)
            assertEquals(294f, rect.right, .1f)
            assertTrue(rect.width() in 70f..84f)
            assertEquals(1.5f * rect.width(), rect.height(), 1f)
            assertTrue(rect.left - 10 - 40 >= 8 * 20)
            val page = chapter.pages.first()
            val view = PageContentView(context)
            view.configure(20f, Color.BLACK, 1.45f, 2f, marginLeftPx = 0f, marginRightPx = 0f,
                marginTopPx = 0f, marginBottomPx = 0f, textAlignment = ReaderTextAlignment.JUSTIFY)
            view.setPageContent(body, page.startCharOffset, page.endCharOffset)
            view.measure(View.MeasureSpec.makeMeasureSpec(294, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(660, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, 294, 660)
            val local = view.textView.text as Spanned
            val bounds = local.floatBounds(view.textView.layout, local.spans<ReaderFloat>().single())!!.second
            assertEquals("../art/pic.png", view.getImageAt(bounds.centerX(), bounds.centerY())?.source)
            assertNull(view.getImageAt(bounds.left - 4, bounds.centerY()))
            assertNull(view.getImageAt(bounds.centerX(), bounds.bottom + 2))
            assertEquals(originalBounds, original.bounds)
            assertEquals(source.toString(), body.toString())
            view.clear()
        } finally { parser.close() }
    }

    @Test fun captionMovesWithPictureAndPageCountingUsesTheSameBreaks() = runBlocking {
        val parser = book("""<p>${prose.take(200)}</p><figure>$picture<figcaption>插图说明</figcaption></figure>
            <figure>$picture<figcaption>另一幅图</figcaption></figure>""", "figure {width:40%}")
        try {
            val text = parser.getChapterContent(0, 400, 480, 16f)
            val chapter = engine(400, 480).layout(0, text)
            val body = chapter.staticLayout.text as Spanned
            assertEquals(2, body.spans<ReaderKeepTogether>().size)
            for (group in body.spans<ReaderKeepTogether>()) {
                assertTrue(chapter.pages.any { it.startCharOffset <= body.getSpanStart(group) &&
                    it.endCharOffset >= body.getSpanEnd(group) })
            }
            val background = engine(400, 480)
            background.measurePageCount(0, parser.getChapterContentForPagination(0, 400, 480, 16f),
                background.bookPages.value.generation)
            assertEquals(chapter.pages.map { it.startCharOffset }, background.bookPages.value.chapterStarts[0])
        } finally { parser.close() }
    }
}
