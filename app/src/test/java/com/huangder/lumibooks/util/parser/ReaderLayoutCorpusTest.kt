package com.huangder.lumibooks.util.parser

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.Spanned
import android.text.StaticLayout
import android.text.style.ImageSpan
import android.view.View
import com.huangder.lumibooks.ui.reader.engine.PageContentView
import com.huangder.lumibooks.ui.reader.engine.ReaderHighlightSpan
import com.huangder.lumibooks.ui.reader.engine.ReaderSelectionHighlightSpan
import com.huangder.lumibooks.ui.reader.engine.TtsSentenceHighlightSpan
import com.huangder.lumibooks.ui.reader.engine.applyReaderPunctuationCompression
import com.huangder.lumibooks.ui.reader.engine.floatBounds
import com.huangder.lumibooks.ui.reader.engine.illustratedText
import com.huangder.lumibooks.ui.reader.engine.readerImageTop
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.ui.reader.ContinuousLayoutKey
import com.huangder.lumibooks.ui.reader.applyReaderTextAlignment
import com.huangder.lumibooks.ui.reader.prepareContinuousIllustrations
import com.huangder.lumibooks.ui.reader.engine.PageLayoutEngine
import com.huangder.lumibooks.ui.reader.engine.ReaderFloat
import com.huangder.lumibooks.ui.reader.engine.ReaderKeepTogether
import com.huangder.lumibooks.ui.reader.wrapReaderImages
import com.huangder.lumibooks.ui.reader.engine.ReaderLineGeometry
import com.huangder.lumibooks.ui.reader.engine.ReaderTextPainter
import com.huangder.lumibooks.ui.reader.engine.ResolvedReaderTypeface
import com.huangder.lumibooks.ui.reader.engine.floatHit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Opt-in local sample. Neither the book nor its content goes into test output. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "zh-rCN-w360dp-h720dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReaderLayoutCorpusTest {
    private fun sample(): EpubParser {
        val path = System.getenv("LUMI_READER_LAYOUT_SAMPLE").orEmpty()
        assumeTrue("Set LUMI_READER_LAYOUT_SAMPLE for the local EPUB", path.isNotBlank())
        return EpubParser(org.robolectric.RuntimeEnvironment.getApplication()).apply {
            firstLineIndentChars = 2f
            paragraphSpacingDp = 2f
            parse(path)
        }
    }

    @Test fun measureReaderChapters() = runBlocking {
        val parser = sample()
        try {
            val engine = PageLayoutEngine().apply {
                configure(720, 1440, 32f, 5f, 1.5f, marginLeftPx = 76f, marginRightPx = 76f,
                    marginTopPx = 128f, marginBottomPx = 128f, chapterCount = parser.getChapterCount())
            }
            val times = List(3) { mutableListOf<Long>() }
            for (chapter in 36..101) {
                val start = System.nanoTime()
                val text = parser.getChapterContent(chapter, 568, 1184, 32f)
                val loaded = System.nanoTime()
                val layout = engine.layout(chapter, text)
                val paged = System.nanoTime()
                assertSame(text, parser.getChapterContent(chapter, 568, 1184, 32f))
                val end = System.nanoTime()
                assertTrue(layout.pages.isNotEmpty())
                if (chapter >= 46) {
                    times[0].add(loaded - start)
                    times[1].add(paged - loaded)
                    times[2].add(end - paged)
                }
            }
            for ((index, values) in times.withIndex()) {
                values.sort()
                println("ReaderCorpus phase=$index count=" + values.size + " medianUs=" +
                    values[values.size / 2] / 1000 + " p95Us=" + values[values.size * 95 / 100] / 1000)
            }
        } finally { parser.close() }
    }

    private inline fun <reified T> Spanned.spans() = getSpans(0, length, T::class.java)

    private fun engine(width: Int, height: Int, font: Float, count: Int, vertical: Boolean = false) =
        PageLayoutEngine().apply {
            configure(width, height, font, 5f, 1.5f, marginLeftPx = 0f, marginRightPx = 0f,
                marginTopPx = 0f, marginBottomPx = 0f, chapterCount = count,
                textAlignment = ReaderTextAlignment.JUSTIFY,
                writingMode = if (vertical) ReaderWritingMode.VERTICAL_RL else ReaderWritingMode.HORIZONTAL)
        }

    private fun capture(layout: Layout, name: String, height: Int, scroll: Boolean = false, start: Int = 0) {
        val dir = System.getenv("LUMI_READER_ARTIFACT_DIR")?.let { java.io.File(it) } ?: return
        val text = wrapReaderImages(layout.text) as Spanned
        val geometry = ReaderLineGeometry(layout, text, Layout.JUSTIFICATION_MODE_INTER_CHARACTER)
        val bitmap = Bitmap.createBitmap(layout.width + 48, height + 48, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xfffaf8f3.toInt())
        canvas.translate(24f, 24f - start)
        canvas.clipRect(0, start, layout.width, start + height)
        ReaderTextPainter().draw(canvas, layout, text, geometry, frameworkImagePlacement = scroll)
        dir.mkdirs()
        dir.resolve("$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test fun sampleGeometry() = runBlocking {
        val parser = sample()
        try {
            for ((w, h, font) in listOf(Triple(568, 1184, 32f), Triple(488, 1184, 32f),
                Triple(568, 1184, 48f), Triple(1200, 464, 32f), Triple(510, 920, 32f),
                Triple(954, 2220, 65f))) {
                val text = applyReaderTextAlignment(parser.getChapterContent(36, w, h, font),
                    ReaderTextAlignment.JUSTIFY) as Spanned
                val engine = engine(w, h, font, parser.getChapterCount())
                val chapter = engine.layout(36, text)
                val layout = chapter.staticLayout
                val body = layout.text as Spanned
                val images = body.spans<ImageSpan>()
                val floats = body.spans<ReaderFloat>()
                val heading = body.spans<ReaderBlock>().map { it.role }
                println("Sample w=$w h=$h size=$font blocks=$heading images=" +
                    images.map { it.drawable.bounds } + " floats=" + floats.size +
                    " cuts=" + chapter.pages.take(3).map { it.endCharOffset })
                val id = "sample-${w}-${h}-${font.toInt()}"
                capture(layout, id, minOf(h, layout.getLineTop(chapter.pages.first().endLine)))
                val key = ContinuousLayoutKey(0, w, w, false, font / 2, 400f, 1.5f, 0f, 2f, 2f,
                    ReaderTextAlignment.JUSTIFY, ResolvedReaderTypeface(Typeface.DEFAULT, false), "", false,
                    0f, 0f, 2f, 1f, h)
                val continuous = prepareContinuousIllustrations(
                    applyReaderTextAlignment(parser.getChapterContent(36, w, 0, font), ReaderTextAlignment.JUSTIFY),
                    key, 0f, 0f) as Spanned
                val scroll = StaticLayout.Builder.obtain(continuous, 0, continuous.length, layout.paint, w)
                    .setIncludePad(false).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build()
                capture(scroll, "$id-scroll", h, true)
                assertEquals(2, images.size)
                assertTrue(ReaderBlockRole.HEADING in heading)
                assertTrue(ReaderBlockRole.NUMBER in heading)
                assertTrue(body.spans<ReaderArt>().any { it.spec.banner })
                assertTrue(images.first().drawable.bounds.height() <= h * .38f + 1)
                if (w == 568 && font == 32f) assertEquals(w, images.first().drawable.bounds.width())
                assertEquals(text.toString(), body.toString())
                assertEquals(text.toString(), continuous.toString())
                val expected = if (w == 1200 || font == 48f) 0 else 1
                assertEquals(expected, floats.size)
                assertEquals(expected, continuous.spans<ReaderFloat>().size)
                if (expected == 1) {
                    val image = images.last()
                    val offset = body.getSpanStart(image)
                    val first = layout.getLineForOffset((offset + 1 until body.length).first { !body[it].isWhitespace() })
                    val top = layout.getLineTop(first)
                    val hit = body.floatHit(layout, w - 8f, top + 8f, 0f, 0f)
                    assertEquals(image.source, hit?.source)
                    assertTrue(chapter.pages.first().endCharOffset > offset + 5)
                    val geo = ReaderLineGeometry(layout, body, Layout.JUSTIFICATION_MODE_INTER_CHARACTER)
                    val rect = body.floatBounds(layout, floats.single())!!.second
                    val bottom = rect.bottom
                    if (w == 954) assertTrue(rect.width() < image.drawable.bounds.width())
                    assertEquals(w.toFloat(), rect.right, 0.1f)
                    for (line in first until layout.lineCount) {
                        if (layout.getLineTop(line) >= bottom) break
                        val a = layout.getLineStart(line)
                        val b = layout.getLineVisibleEnd(line)
                        if (b <= a || body[a].isWhitespace()) continue
                        val range = checkNotNull(geo.horizontalRange(line, a, b))
                        assertTrue("line=$line x=$range edge=${hit!!.leftPx}",
                            range.left >= -1f && range.right <= hit.leftPx + 1f)
                        assertEquals(a, geo.offsetForHorizontal(line, range.left))
                        if (layout.getLineEnd(line) == b && a > 0 && body[a - 1] != '\n') {
                            assertTrue("Unexpected indent left a gap at $line",
                                hit.leftPx - range.right <= font * .75f)
                        }
                    }
                }
                val counter = engine(w, h, font, parser.getChapterCount())
                counter.measurePageCount(36, text, counter.bookPages.value.generation)
                assertEquals(chapter.totalPages, counter.getChapterPageCount(36))
            }
            val vertical = engine(568, 1184, 32f, parser.getChapterCount(), vertical = true)
                .layout(36, parser.getChapterContent(36, 568, 1184, 32f))
            assertTrue((vertical.staticLayout.text as Spanned).spans<ReaderFloat>().isEmpty())
            assertTrue(vertical.pages.all { it.verticalGeometry != null })
        } finally { parser.close() }
    }

    /** Use the real page view, including the default punctuation and natural alignment path. */
    @Test fun samplePageHitsAndOverlays() = runBlocking {
        val parser = sample()
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        try {
            parser.openRenderSession().use { session ->
                var checked = 0
                var overlays = 0
                val originals = mutableSetOf<String>()
                for ((w, h, font) in listOf(Triple(568, 1184, 32f), Triple(488, 1184, 32f),
                    Triple(568, 1184, 48f), Triple(1200, 464, 32f), Triple(510, 920, 32f),
                    Triple(954, 2220, 65f))) {
                    val alignment = ReaderTextAlignment.NATURAL
                    val engine = PageLayoutEngine().apply {
                        configure(w, h, font, 5f, 1.5f, marginLeftPx = 0f, marginRightPx = 0f,
                            marginTopPx = 0f, marginBottomPx = 0f, chapterCount = parser.getChapterCount(),
                            textAlignment = alignment)
                    }
                    val view = PageContentView(context)
                    view.configure(font, android.graphics.Color.BLACK, 1.5f, 5f, marginLeftPx = 0f,
                        marginRightPx = 0f, marginTopPx = 0f, marginBottomPx = 0f, textAlignment = alignment)
                    val width = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
                    val height = View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                    for (index in listOf(0, 1, 4, 5, 7, 11, 15, 22, 35, 36, 37)) {
                        val raw = parser.getChapterContent(index, w, h, font)
                        val text = applyReaderPunctuationCompression(applyReaderTextAlignment(raw, alignment))
                        val layout = engine.layout(index, text)
                        val body = layout.illustratedText(text) as Spanned
                        val groups = body.spans<ImageSpan>().groupBy { image ->
                            layout.pages.single { body.getSpanStart(image) in it.startCharOffset until it.endCharOffset }
                        }
                        for ((page, images) in groups) {
                            val detail = "chapter=$index page=" + page.pageIndex + " w=$w h=$h font=$font"
                            val anchor = (page.startCharOffset until page.endCharOffset).firstOrNull { offset ->
                                body[offset].isLetter() && body.getSpans(offset, offset + 1, ReaderBlock::class.java).isEmpty()
                            }
                            val end = minOf((anchor ?: 0) + 4, page.endCharOffset)
                            val marks = if (anchor == null) emptyList() else listOf(Triple(anchor, end, 0x4055cc55))
                            view.setPageContent(body, page.startCharOffset, page.endCharOffset, marks)
                            view.measure(width, height)
                            view.layout(0, 0, w, h)
                            val local = view.textView.text as Spanned
                            val visible = view.textView.layout
                            val cover = body.spans<EpubParser.CoverPageSpan>().isNotEmpty()
                            if (!cover) assertEquals(detail, images.size, local.spans<ImageSpan>().size)
                            for (image in images) {
                                val source = requireNotNull(image.source)
                                val url = requireNotNull(session.imageUrl(index, source)) { detail }
                                if (originals.add(url)) assertTrue(detail, session.readImageUrl(url)!!.bytes.isNotEmpty())
                                val hit = if (cover) view.getImageAt(w / 2f, h / 2f) else {
                                    val start = body.getSpanStart(image) - view.chapterStartOffset
                                    val span = local.getSpans(start, start + 1, ImageSpan::class.java).single()
                                    val floating = local.getSpans(start, start + 1, ReaderFloat::class.java).firstOrNull()
                                    if (floating != null) {
                                        val rect = local.floatBounds(visible, floating)!!.second
                                        view.getImageAt(rect.centerX(), rect.centerY())
                                    } else {
                                        val line = visible.getLineForOffset(start)
                                        val top = readerImageTop(visible, line, span)
                                        view.getImageAt(visible.getPrimaryHorizontal(start) + span.drawable.bounds.width() / 2f,
                                            top + span.drawable.bounds.height() / 2f)
                                    }
                                }
                                assertNotNull(detail, hit)
                                assertEquals(detail, source, hit!!.source)
                                assertTrue("$detail hit=$hit", hit.leftPx >= -1 && hit.rightPx <= w + 1 &&
                                    hit.topPx >= -1 && hit.bottomPx <= h + 1)
                                checked++
                            }
                            if (anchor != null && !cover) {
                                view.updateReaderSelection(anchor, end, 0x00336699)
                                view.updateTtsHighlight(anchor, end)
                                val before = anchor - view.chapterStartOffset
                                val spans = listOf(local.spans<ReaderHighlightSpan>().single(),
                                    local.spans<ReaderSelectionHighlightSpan>().single(),
                                    local.spans<TtsSentenceHighlightSpan>().single())
                                for (mark in spans) {
                                    assertEquals(detail, before, local.getSpanStart(mark))
                                    assertEquals(detail, end - view.chapterStartOffset, local.getSpanEnd(mark))
                                }
                                assertSame(detail, visible, view.textView.layout)
                                val line = visible.getLineForOffset(before)
                                val geo = ReaderLineGeometry(visible, local, Layout.JUSTIFICATION_MODE_NONE)
                                val x = checkNotNull(geo.horizontalPosition(before)) + 1f
                                val y = visible.getLineTop(line) + 3f
                                assertEquals("$detail line=$line x=$x y=$y shift=" + geo.imageShift(line) +
                                    " raw=" + visible.getPrimaryHorizontal(before) + " height=" + visible.height +
                                    " start=" + view.chapterStartOffset + " local=" + before +
                                    " spans=" + local.getSpans(before, before + 1, Any::class.java)
                                        .map { it.javaClass.simpleName }, anchor, view.characterOffsetAt(x, y))
                                overlays++
                            }
                        }
                    }
                    view.clear()
                }
                println("Sample page hits=$checked distinctOriginals=" + originals.size + " overlays=$overlays")
                assertTrue(checked > 100 && overlays > 20)
            }
        } finally { parser.close() }
    }

    @Test fun sampleIllustrations() = runBlocking {
        val parser = sample()
        try {
            val engine = engine(568, 1184, 32f, parser.getChapterCount())
            for (index in listOf(0, 1, 2, 3, 4, 5, 6, 7, 9, 11, 13, 15, 22, 35, 36)) {
                val source = parser.getChapterContent(index, 568, 1184, 32f)
                val chapter = engine.layout(index, applyReaderTextAlignment(source, ReaderTextAlignment.JUSTIFY))
                val layout = chapter.staticLayout
                val body = layout.text as Spanned
                val art = body.spans<ReaderArt>()
                println("Index=$index chars=${body.length} pages=${chapter.totalPages} " +
                    "images=${art.size} captions=${art.count { it.spec.caption }} " +
                    "wrap=${body.spans<ReaderFloat>().size} candidates=${art.count { it.spec.side != null }} " +
                    "paper=${body.spans<ReaderPaper>().size} blocks=" +
                    body.spans<ReaderBlock>().groupingBy { it.role }.eachCount())
                for (page in chapter.pages.take(4)) {
                    val top = layout.getLineTop(page.startLine)
                    val height = layout.getLineTop(page.endLine) - top
                    capture(layout, "chapter-$index-${page.pageIndex}", minOf(1184, height), start = top)
                }
                assertTrue("Empty chapter $index", body.isNotBlank())
                assertTrue("Blank page $index", chapter.pages.all {
                    body.subSequence(it.startCharOffset, it.endCharOffset).isNotBlank()
                })
                if (index in listOf(0, 1, 2, 3, 22)) {
                    assertEquals(1, chapter.totalPages)
                    assertEquals(1, body.spans<ImageSpan>().size)
                }
            }
        } finally { parser.close() }
    }

    @Test fun scanSampleSpine() = runBlocking {
        val parser = sample()
        try {
            val count = parser.getChapterCount()
            assertEquals(1486, count)
            val engine = engine(568, 1184, 32f, count)
            val pure = setOf(1, 2, 3, 14, 1445, 1454) + (21..34)
            var banners = 0
            var right = 0
            var captions = 0
            var wraps = 0
            var chapterStarts = 0
            var images = 0
            var paper = 0
            var small = 0
            var pages = 0
            val noWrap = mutableListOf<Int>()
            val blanks = mutableListOf<Int>()
            val splits = mutableListOf<Int>()
            for (index in 0 until count) {
                val source = parser.getChapterContentForPagination(index, 568, 1184, 32f)
                val chapter = engine.layout(index, applyReaderTextAlignment(source, ReaderTextAlignment.JUSTIFY))
                val body = chapter.staticLayout.text as Spanned
                val art = body.spans<ReaderArt>()
                val blocks = body.spans<ReaderBlock>()
                val floats = body.spans<ReaderFloat>()
                paper += body.spans<ReaderPaper>().size
                banners += art.count { it.spec.banner }
                right += art.count { it.spec.side == "right" }
                captions += art.count { it.spec.caption }
                small += art.count { image -> image.spec.containers.any { it.width == "35%" } }
                images += art.size
                wraps += floats.size
                if (art.any { it.spec.side == "right" } && blocks.any { it.role == ReaderBlockRole.NUMBER }) {
                    chapterStarts++
                    if (floats.isEmpty()) noWrap.add(index)
                }
                pages += chapter.totalPages
                var offset = 0
                for (page in chapter.pages) {
                    assertEquals("Chapter $index continuity", offset, page.startCharOffset)
                    if ((offset until page.endCharOffset).none { !body[it].isWhitespace() }) blanks.add(index)
                    offset = page.endCharOffset
                }
                assertEquals(body.length, offset)
                for (group in body.spans<ReaderKeepTogether>()) {
                    if (chapter.pages.none { it.startCharOffset <= body.getSpanStart(group) &&
                            it.endCharOffset >= body.getSpanEnd(group) }) splits.add(index)
                }
                assertEquals("Chapter $index art", art.size, body.spans<ImageSpan>().size)
                for (image in body.spans<ImageSpan>()) {
                    assertTrue("Missing image in $index", image.drawable is ReaderImagePixelSource)
                    assertFalse(image.source.orEmpty().startsWith(READER_ART_PREFIX))
                    val bounds = image.drawable.bounds
                    assertTrue("Bounds in $index", bounds.width() in 1..568 && bounds.height() in 1..1184)
                }
                if (index in pure || index == 0) {
                    assertEquals("Single image chapter $index", 1, chapter.totalPages)
                    assertEquals(1, art.size)
                    assertFalse(art.single().spec.decoration)
                    assertEquals(1, body.length)
                }
            }
            println("Scan chapters=$count pages=$pages images=$images banners=$banners right=$right " +
                "captions=$captions small=$small paper=$paper chaptersWithNumbers=$chapterStarts " +
                "wraps=$wraps noWrap=${noWrap.take(10)} blanks=${blanks.take(10)} splits=${splits.take(10)}")
            assertTrue(blanks.isEmpty())
            assertTrue(splits.isEmpty())
            assertEquals(1455, right)
            assertEquals(1451, banners)
            assertEquals(1430, chapterStarts)
            assertEquals(42, captions)
            assertEquals(22, small)
            assertEquals(24, paper)
            assertTrue(noWrap.isEmpty())
            assertEquals(0, parser.decodedImageCacheSizeForTest())
            parser.preserveEpubBackground = false
            parser.clearHtmlCache()
            for (index in pure + listOf(0, 4, 5, 7, 11, 15, 35, 36)) {
                val body = parser.getChapterContent(index, 568, 1184, 32f) as Spanned
                assertTrue(body.spans<ReaderPaper>().isEmpty())
                if (index in pure || index == 0) {
                    assertEquals(1, body.spans<ImageSpan>().size)
                    assertEquals(1, body.length)
                } else if (index == 36) assertEquals(2, body.spans<ImageSpan>().size)
            }
        } finally { parser.close() }
    }
}
