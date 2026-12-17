package com.huangder.lumibooks.ui.reader.engine

import com.huangder.lumibooks.util.readerLetterSpacingEm
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import com.huangder.lumibooks.ui.reader.readerJustificationMode
import android.text.StaticLayout
import android.text.Spanned
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.ui.reader.readerBreakStrategyForText
import com.huangder.lumibooks.ui.reader.readerHyphenationFrequency
import com.huangder.lumibooks.ui.reader.usesReaderEnglishHyphenation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.huangder.lumibooks.util.performance.tracePerformance
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.huangder.lumibooks.ui.reader.ReaderBookPages
import kotlin.math.roundToInt

/**
 * StaticLayout 分页引擎。
 *
 * 职责：
 * - 用 StaticLayout 排版章节文本
 * - 按可视区域高度切分为 [PageLayout] 列表
 * - LRU 缓存最近使用的 8 章布局，独立保存全书页数和字符边界
 * - 全局页码 ↔ 局部页码转换
 */
class PageLayoutEngine {

    private val layoutDispatcher = Dispatchers.Default.limitedParallelism(2)

    private data class LayoutInput(
        val generation: Long,
        val visibleWidth: Int,
        val visibleHeight: Int,
        val textPaint: TextPaint,
        val textAlignment: ReaderTextAlignment,
        val writingMode: ReaderWritingMode,
        val lineSpacingExtra: Float,
        val lineSpacingMultiplier: Float,
        val letterSpacing: Float,
        /** Gloss band below each line; the last line on a page must fit its gloss too. */
        val glossBand: Float
    )

    // ── 排版参数 ──
    private var textWidth: Int = 1080
    private var textHeight: Int = 1920
    private var marginLeft: Float = 48f
    private var marginRight: Float = 48f
    private var marginTop: Float = 32f
    private var marginBottom: Float = 32f
    private var lineSpacingExtra: Float = 8f
    private var lineSpacingMultiplier: Float = 1.0f
    private var letterSpacing: Float = 0f
    private var glossBandPx: Float = 0f
    private var textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL
    private var writingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL

    /**
     * 引擎自己的 TextPaint（当没有外部共用 Paint 时使用）。
     * 如果设置了 [sharedTextPaint]，则优先使用外部 Paint 以与 TextView 保持字体度量一致。
     */
    private val ownTextPaint: TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 56f
        color = 0xFF333333.toInt()
        linkColor = color
        isSubpixelText = true
    }

    /** 外部共用的 TextPaint（来自 TextView.getPaint()），消除两个引擎的字体度量差异 */
    var sharedTextPaint: TextPaint? = null

    /** 当前实际使用的 TextPaint */
    private val activeTextPaint: TextPaint get() = sharedTextPaint ?: ownTextPaint

    /** 可视区域宽度（减去边距），用 truncate 与 TextView padding 的 .toInt() 保持一致 */
    val visibleWidth: Int get() = (textWidth - marginLeft.toInt() - marginRight.toInt()).coerceAtLeast(1)

    /** 可视区域高度（减去边距），用 truncate 与 TextView padding 的 .toInt() 保持一致 */
    val visibleHeight: Int get() = (textHeight - marginTop.toInt() - marginBottom.toInt()).coerceAtLeast(1)

    // ── 缓存 ──
    private val layoutCache = object : LinkedHashMap<Int, ChapterLayout>(10, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ChapterLayout>?): Boolean {
            return size > 8  // 扩容：支持预加载 ch+1、ch+2 后仍保留前后滑动窗口
        }
    }
    private val cacheLock = Any()
    private data class Snapshot(val layouts: Map<Int, ChapterLayout>, val pages: ReaderBookPages)
    private var alternateKey: String? = null
    private var alternate: Snapshot? = null
    internal var layoutBuildCount: Int = 0
        private set

    private fun geometryKey(): String = listOf(paginationIdentity, paginationLayoutIdentity,
        textWidth, textHeight, marginLeft, marginRight, marginTop, marginBottom,
        ownTextPaint.textSize, configuredFontIdentity ?: ownTextPaint.typeface,
        lineSpacingExtra, lineSpacingMultiplier, letterSpacing, glossBandPx, textAlignment, writingMode,
        useDisplayDensityForSpans, chapterCount, activeTextPaint.textSize,
        activeTextPaint.textScaleX, activeTextPaint.textSkewX, activeTextPaint.isFakeBoldText,
        activeTextPaint.density, activeTextPaint.fontFeatureSettings, activeTextPaint.fontVariationSettings,
        activeTextPaint.textLocales).joinToString("|")

    private fun snapshot() = Snapshot(layoutCache.entries.toList().takeLast(3).associate { it.key to it.value }, _bookPages.value)

    private fun trimLayouts() {
        while (layoutCache.size + (alternate?.layouts?.size ?: 0) > 8 && (alternate?.layouts?.size ?: 0) > 1) {
            alternate = alternate?.let { saved -> saved.copy(layouts = saved.layouts.entries.drop(1).associate { it.key to it.value }) }
        }
        while (layoutCache.size + (alternate?.layouts?.size ?: 0) > 8) {
            layoutCache.remove(layoutCache.keys.first())
        }
    }

    /** Independent paint/configuration: speculative layout cannot change the active engine. */
    internal fun forViewport(width: Int, height: Int, right: Float, top: Float, bottom: Float): PageLayoutEngine = synchronized(cacheLock) {
        PageLayoutEngine().also { engine ->
            engine.paginationIdentity = paginationIdentity
            engine.paginationLayoutIdentity = paginationLayoutIdentity
            engine.configure(width, height, ownTextPaint.textSize, lineSpacingExtra, lineSpacingMultiplier,
                letterSpacing, typeface = ownTextPaint.typeface, marginLeftPx = marginLeft,
                marginRightPx = right, marginTopPx = top, marginBottomPx = bottom,
                chapterCount = chapterCount, useDisplayDensityForSpans = useDisplayDensityForSpans,
                textAlignment = textAlignment, writingMode = writingMode, fontIdentity = configuredFontIdentity,
                glossBandPx = glossBandPx)
            engine.sharedTextPaint = TextPaint().apply { set(activeTextPaint) }
            alternate?.takeIf { alternateKey == engine.geometryKey() }?.let { saved ->
                engine.layoutCache.putAll(saved.layouts)
                engine._bookPages.value = saved.pages.copy(generation = engine.layoutGeneration)
            }
        }
    }

    internal fun retainPrepared(engine: PageLayoutEngine, expectedGeneration: Long) = synchronized(cacheLock) {
        if (layoutGeneration != expectedGeneration) return@synchronized
        synchronized(engine.cacheLock) {
            alternateKey = engine.geometryKey()
            alternate = engine.snapshot()
        }
        trimLayouts()
    }

    internal fun trimAlternate() = synchronized(cacheLock) { alternate = null; alternateKey = null }
    private var layoutGeneration: Long = 0L
    private var paginationIdentity: String = ""
    private var paginationLayoutIdentity: String = ""
    private var configuredFontIdentity: String? = null

    /** Stable metric snapshot: neither paint color nor Typeface object identity belongs here. */
    internal fun paginationSignature(): String = synchronized(cacheLock) {
        val paint = activeTextPaint
        listOf(if (glossBandPx > 0f) "native-gloss-v4" else "native-v2", paginationIdentity, paginationLayoutIdentity, configuredFontIdentity, chapterCount, visibleWidth, visibleHeight,
            paint.textSize, paint.textScaleX, paint.textSkewX, paint.isFakeBoldText,
            paint.density, paint.fontFeatureSettings, paint.fontVariationSettings, paint.textLocales,
            lineSpacingExtra, lineSpacingMultiplier, letterSpacing, textAlignment, writingMode,
            useDisplayDensityForSpans, glossBandPx).joinToString("|")
    }

    internal fun setPaginationIdentity(identity: String) = synchronized(cacheLock) {
        if (paginationIdentity != identity) {
            paginationIdentity = identity
            invalidateAll()
        }
    }

    internal fun setPaginationLayoutIdentity(identity: String) = synchronized(cacheLock) {
        if (paginationLayoutIdentity != identity) {
            paginationLayoutIdentity = identity
            invalidateAll()
        }
    }

    internal fun restoreBookPages(pages: ReaderBookPages, expectedGeneration: Long): Boolean = synchronized(cacheLock) {
        if (layoutGeneration != expectedGeneration || pages.chapterCounts.size != chapterCount) return@synchronized false
        if (_bookPages.value.chapterCounts.indices.any { chapter ->
                val fresh = _bookPages.value.chapterCounts[chapter]
                val saved = pages.chapterCounts[chapter]
                fresh != null && saved != null && fresh != saved
            }) return@synchronized false
        _bookPages.value = com.huangder.lumibooks.ui.reader.mergeReaderBookPages(pages, _bookPages.value)
        true
    }

    /** Counts and boundaries survive eviction of the heavier chapter layouts. */
    private val _bookPages = MutableStateFlow(ReaderBookPages())
    internal val bookPages = _bookPages.asStateFlow()

    /** 总章数 */
    private var chapterCount: Int = 0

    /** TXT title spans use dp units, so copied paints must retain display density. */
    private var useDisplayDensityForSpans: Boolean = false

    // ── 配置 ──

    fun configure(
        width: Int,
        height: Int,
        fontSizePx: Float,
        lineSpacingPx: Float = 8f,
        lineSpacingMult: Float = 1.0f,
        letterSpacingPx: Float = 0f,
        fontType: String = "system",
        customTypeface: android.graphics.Typeface? = null,
        typeface: android.graphics.Typeface? = null,
        fontWeight: Float = 400f,
        marginLeftPx: Float = 48f,
        marginRightPx: Float = 48f,
        marginTopPx: Float = 32f,
        marginBottomPx: Float = 32f,
        textColor: Int = 0xFF333333.toInt(),
        chapterCount: Int = 0,
        useDisplayDensityForSpans: Boolean = false,
        textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
        writingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL,
        fontIdentity: String? = null,
        /** Foreign-language mode: height reserved under every line for glosses (already part of [lineSpacingPx]). */
        glossBandPx: Float = 0f
    ) {
        val baseTypeface = typeface ?: when {
            fontType == "serif" -> Typeface.SERIF
            fontType == "sans_serif" -> Typeface.SANS_SERIF
            fontType == "monospace" -> Typeface.MONOSPACE
            fontType == "fangsong" || fontType == "kaiti" || fontType.startsWith("custom") ->
                customTypeface ?: Typeface.DEFAULT
            else -> Typeface.DEFAULT
        }
        val tf = if (typeface != null) {
            typeface
        } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            Typeface.create(baseTypeface, fontWeight.roundToInt().coerceIn(100, 900), false)
        } else {
            Typeface.create(baseTypeface, if (fontWeight >= 600f) Typeface.BOLD else Typeface.NORMAL)
        }
        synchronized(cacheLock) {
        val previousKey = geometryKey()
        val previousSnapshot = snapshot()
        val changed = textWidth != width || textHeight != height ||
                ownTextPaint.textSize != fontSizePx || lineSpacingExtra != lineSpacingPx ||
                lineSpacingMultiplier != lineSpacingMult ||
                this.letterSpacing != letterSpacingPx ||
                marginLeft != marginLeftPx || marginRight != marginRightPx ||
                marginTop != marginTopPx || marginBottom != marginBottomPx ||
                this.useDisplayDensityForSpans != useDisplayDensityForSpans ||
                this.textAlignment != textAlignment ||
                this.writingMode != writingMode ||
                this.glossBandPx != glossBandPx ||
                (if (fontIdentity == null) ownTextPaint.typeface != tf else configuredFontIdentity != fontIdentity) ||
                this.chapterCount != chapterCount

        textWidth = width
        textHeight = height
        marginLeft = marginLeftPx
        marginRight = marginRightPx
        marginTop = marginTopPx
        marginBottom = marginBottomPx
        lineSpacingExtra = lineSpacingPx
        lineSpacingMultiplier = lineSpacingMult
        this.letterSpacing = letterSpacingPx
        ownTextPaint.textSize = fontSizePx
        ownTextPaint.letterSpacing = readerLetterSpacingEm(letterSpacingPx, fontSizePx)
        ownTextPaint.color = textColor
        ownTextPaint.linkColor = textColor   // 🔥 同步：避免主题切换后 URLSpan 颜色不同步

        ownTextPaint.typeface = tf
        configuredFontIdentity = fontIdentity
        this.chapterCount = chapterCount
        this.useDisplayDensityForSpans = useDisplayDensityForSpans
        this.textAlignment = textAlignment
        this.writingMode = writingMode
        this.glossBandPx = glossBandPx

        if (changed) {
            val nextKey = geometryKey()
            val saved = alternate.takeIf { alternateKey == nextKey }
            layoutGeneration++
            layoutCache.clear()
            if (saved != null) layoutCache.putAll(saved.layouts)
            _bookPages.value = saved?.pages?.copy(generation = layoutGeneration)
                ?: ReaderBookPages(layoutGeneration, List(chapterCount) { null })
            alternateKey = previousKey
            alternate = previousSnapshot.takeIf { it.pages.chapterCounts.size == chapterCount }
            trimLayouts()
        }
        }
    }

    // ── 分页 ──

    /**
     * 对一章文本进行排版和分页。
     * 在 IO 线程执行排版，返回 ChapterLayout。
     */
    suspend fun layout(
        chapterIndex: Int,
        text: CharSequence
    ): ChapterLayout = checkNotNull(paginate(chapterIndex, text, indexGeneration = null))

    internal suspend fun layoutWindow(
        chapterIndex: Int,
        text: CharSequence,
        start: Int,
        end: Int
    ): ChapterLayout {
        val window = text.subSequence(start, end)
        val layout = checkNotNull(paginate(chapterIndex, window, indexGeneration = null, preview = true))
        val pages = layout.pages.map { page ->
            page.copy(
                startCharOffset = page.startCharOffset + start,
                endCharOffset = page.endCharOffset + start,
                verticalGeometry = page.verticalGeometry?.copy(items = page.verticalGeometry.items.map { item ->
                    when (item) {
                        is VerticalGlyphLayout -> item.copy(startOffset = item.startOffset + start, endOffset = item.endOffset + start)
                        is VerticalImageLayout -> item.copy(startOffset = item.startOffset + start, endOffset = item.endOffset + start)
                    }
                })
            )
        }
        return layout.copy(pages = pages, windowStart = start)
    }

    private suspend fun paginate(
        chapterIndex: Int,
        source: CharSequence,
        indexGeneration: Long?,
        preview: Boolean = false
    ): ChapterLayout? = withContext(layoutDispatcher) {
        val buildRenderLayout = indexGeneration == null
        val input = synchronized(cacheLock) {
            if (indexGeneration != null && (indexGeneration != layoutGeneration ||
                    _bookPages.value.chapterCounts.getOrNull(chapterIndex) != null)) return@withContext null
            if (!preview) {
                layoutCache[chapterIndex]?.let { return@withContext it }
                layoutBuildCount++
            }
            LayoutInput(
                generation = layoutGeneration,
                visibleWidth = visibleWidth,
                visibleHeight = visibleHeight,
                // TextPaint(Paint) copies only Paint fields. TextPaint.set also
                // preserves density, which dp title spans need in every format.
                // Losing it makes pagination measure a smaller title than the
                // page TextView renders, pushing the body into the bottom margin.
                textPaint = TextPaint().apply { set(activeTextPaint) },
                textAlignment = textAlignment,
                writingMode = writingMode,
                lineSpacingExtra = lineSpacingExtra,
                lineSpacingMultiplier = lineSpacingMultiplier,
                letterSpacing = letterSpacing,
                glossBand = glossBandPx
            )
        }

        val text = if (input.writingMode.isVertical) source else layoutReaderIllustrations(
            source, input.visibleWidth, input.visibleHeight, input.textPaint,
            input.lineSpacingExtra, input.lineSpacingMultiplier
        )
        val verticalPages = if (input.writingMode.isVertical) {
            tracePerformance("Reader.pagination.vertical") {
                VerticalTextLayouter.layout(
                    text, input.textPaint, input.visibleWidth, input.visibleHeight,
                    input.lineSpacingExtra, input.lineSpacingMultiplier, input.letterSpacing
                )
            }
        } else null
        if (verticalPages != null && !buildRenderLayout) {
            publishPagination(chapterIndex, input.generation, verticalPages.map { it.startOffset })
            return@withContext null
        }

        val sl = tracePerformance("Reader.pagination.chapterLayout") {
            StaticLayout.Builder.obtain(text, 0, text.length, input.textPaint, input.visibleWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(input.lineSpacingExtra, input.lineSpacingMultiplier)
                .setIncludePad(false)
                .setBreakStrategy(input.textAlignment.readerBreakStrategyForText(text))
                .setHyphenationFrequency(readerHyphenationFrequency(text))
                .build()
        }

        if (verticalPages != null) {
            val pages = verticalPages.mapIndexed { pageIndex, page ->
                PageLayout(
                    chapterIndex = chapterIndex,
                    pageIndex = pageIndex,
                    startLine = 0,
                    endLine = 0,
                    startCharOffset = page.startOffset,
                    endCharOffset = page.endOffset,
                    verticalGeometry = page.geometry
                )
            }
            return@withContext if (preview) ChapterLayout(chapterIndex, pages, sl, pages.size)
                else publishRenderLayout(chapterIndex, input.generation, pages, sl)
        }

        // 仅保留极小的物理像素保护，避免浮点到像素栅格化时的边界误差。
        // 不能按主字体 descent 统一扣除整段高度，否则每页都会额外损失一部分正文空间。
        val pages = if (buildRenderLayout) mutableListOf<PageLayout>() else null
        val starts = if (buildRenderLayout) null else mutableListOf<Int>()
        val englishHyphenation = usesReaderEnglishHyphenation(text)
        val safetyPx = 2f
        val effectiveVh = (input.visibleHeight.toFloat() - safetyPx).coerceAtLeast(1f)
        // StaticLayout includes extra spacing (and thus the gloss band) in descent
        // except on its final line. Only the gloss itself is needed below page-end ink.
        fun StaticLayout.requiredBottom(line: Int): Float {
            val bottom = getLineBottom(line)
            if (input.glossBand <= 0f) return bottom.toFloat()
            val inkBottom = when {
                line == lineCount - 1 -> bottom
                android.os.Build.VERSION.SDK_INT >= 34 -> getLineBottom(line, false)
                else -> {
                    // Invert StaticLayout's rounded line height on older Android versions.
                    val top = getLineTop(line)
                    top + ((bottom - top - input.lineSpacingExtra) / input.lineSpacingMultiplier).roundToInt()
                }
            }
            return inkBottom + input.glossBand
        }

        var pageStartLine = 0
        var pageIdx = 0

        while (pageStartLine < sl.lineCount) {
            coroutineContext.ensureActive()
            // StaticLayout adds a terminal zero-width line for text ending in
            // a newline. It has no character range to render and must not
            // become a separate page: PageContentView treats start == end as
            // an empty slot, which otherwise appears as a blank page when the
            // conveyor rotates back to the chapter tail.
            if (sl.getLineStart(pageStartLine) >= text.length) break

            // 找到本页的最后一行
            var pageEndLine = pageStartLine
            val pageTop = sl.getLineTop(pageStartLine)
            while (pageEndLine < sl.lineCount) {
                if (pageEndLine > pageStartLine &&
                    sl.requiredBottom(pageEndLine) - pageTop > effectiveVh
                ) break
                pageEndLine++
            }

            // 🔥 收尾优化：将纯空白行（仅有 \n 的行）纳入当前页底部
            // 这些行在页底不可见，不会影响视觉效果，但避免了下一页顶部出现空白
            while (pageEndLine < sl.lineCount) {
                val lineStart = sl.getLineStart(pageEndLine)
                val lineEnd = sl.getLineEnd(pageEndLine)
                if (lineEnd - lineStart == 1 && text[lineStart] == '\n') {
                    pageEndLine++
                } else {
                    break
                }
            }

            // A page-local TextView lays out the slice again. Headings and font
            // spans can change its line metrics, just as English hyphenation can
            // change its breaks. Check the rendered slice before saving its range;
            // overflow must move to the next page rather than cover the footer.
            val candidateStart = sl.getLineStart(pageStartLine)
            val candidateEnd = if (pageEndLine < sl.lineCount) sl.getLineStart(pageEndLine) else text.length
            if (input.glossBand > 0f || englishHyphenation || text is Spanned &&
                text.getSpans(candidateStart, candidateEnd, MetricAffectingSpan::class.java)
                    .any { it !is ReaderPunctuationCompressionSpan }) {
                fun fits(endLine: Int): Boolean {
                    val end = sl.getLineStart(endLine)
                    val slice = text.subSequence(candidateStart, end)
                    // PageContentView drops the first-line indent on paragraph continuations.
                    if (input.glossBand > 0f && slice is android.text.Spannable &&
                        pageStartsMidParagraph(text, candidateStart)
                    ) {
                        slice.getSpans(0, 1, android.text.style.LeadingMarginSpan.Standard::class.java)
                            .filter { slice.getSpanStart(it) == 0 }
                            .forEach(slice::removeSpan)
                    }
                    val local = tracePerformance("Reader.pagination.pageValidation") {
                        StaticLayout.Builder.obtain(slice, 0, slice.length, input.textPaint, input.visibleWidth)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(input.lineSpacingExtra, input.lineSpacingMultiplier)
                            .setIncludePad(false)
                            .setBreakStrategy(input.textAlignment.readerBreakStrategyForText(slice))
                            .setHyphenationFrequency(readerHyphenationFrequency(slice))
                            .build()
                    }
                    var last = local.lineCount - 1
                    // Spacer rows are swallowed at the page boundary and have
                    // no ink. Judge the final visible line, including its descent.
                    while (last > 0 && slice.subSequence(local.getLineStart(last), local.getLineEnd(last)).isBlank()) last--
                    return local.requiredBottom(last) <= effectiveVh
                }
                // A high-quality line break can change when the paragraph is cut.
                // Probe whole chapter lines so the hyphen edit and source offsets stay paired.
                if (input.glossBand > 0f && fits(pageEndLine)) {
                    while (pageEndLine < sl.lineCount && sl.getLineStart(pageEndLine) < text.length) {
                        coroutineContext.ensureActive()
                        if (!fits(pageEndLine + 1)) break
                        pageEndLine++
                    }
                } else {
                    while (pageEndLine > pageStartLine + 1 && !fits(pageEndLine)) {
                        coroutineContext.ensureActive()
                        pageEndLine--
                    }
                }
            }

            if (text !== source && text is Spanned) {
                pageEndLine = keepReaderIllustrations(sl, text, pageStartLine, pageEndLine)
            }
            if (pages != null) {
                pages.add(
                    PageLayout(
                        chapterIndex = chapterIndex,
                        pageIndex = pageIdx,
                        startLine = pageStartLine,
                        endLine = pageEndLine,
                        startCharOffset = candidateStart,
                        endCharOffset = if (pageEndLine < sl.lineCount) sl.getLineStart(pageEndLine) else text.length,
                        endHyphenEdit = if (englishHyphenation)
                            ReaderNativeLine.measure(sl, pageEndLine - 1, Layout.JUSTIFICATION_MODE_NONE)?.endHyphenEdit ?: 0
                            else 0
                    )
                )
            } else {
                checkNotNull(starts).add(candidateStart)
            }
            pageStartLine = pageEndLine
            pageIdx++
        }

        if (pages != null) return@withContext if (preview) ChapterLayout(chapterIndex, pages, sl, pages.size)
            else publishRenderLayout(chapterIndex, input.generation, pages, sl)
        publishPagination(chapterIndex, input.generation, checkNotNull(starts))
        null
    }

    private suspend fun publishRenderLayout(
        chapterIndex: Int, generation: Long, pages: List<PageLayout>, layout: StaticLayout
    ): ChapterLayout {
        coroutineContext.ensureActive()
        return synchronized(cacheLock) {
            val cumulativeBefore = (0 until chapterIndex).sumOf { _bookPages.value.chapterCounts.getOrNull(it) ?: 0 }
            val result = ChapterLayout(chapterIndex, pages, layout, pages.size, cumulativeBefore)
            if (generation == layoutGeneration) {
                layoutCache[chapterIndex] = result
                trimLayouts()
                _bookPages.value = _bookPages.value.withChapter(chapterIndex, pages.size, pages.map { it.startCharOffset })
            }
            result
        }
    }

    private suspend fun publishPagination(chapterIndex: Int, generation: Long, starts: List<Int>) {
        coroutineContext.ensureActive()
        synchronized(cacheLock) {
            // Foreground may have finished the same chapter while the index was measuring it.
            if (generation == layoutGeneration && _bookPages.value.chapterCounts.getOrNull(chapterIndex) == null) {
                _bookPages.value = _bookPages.value.withChapter(chapterIndex, starts.size, starts)
            }
        }
    }

    // ── 全局页码转换 ──

    /** Measure the exact boundaries without creating a render layout or touching the reader's LRU. */
    internal suspend fun measurePageCount(chapterIndex: Int, text: CharSequence, generation: Long) {
        paginate(chapterIndex, text, indexGeneration = generation)
    }

    internal suspend fun indexMissingPages(generation: Long, content: suspend (Int) -> CharSequence?) {
        for (chapter in bookPages.value.chapterCounts.indices) {
            coroutineContext.ensureActive()
            if (bookPages.value.generation != generation) return
            if (bookPages.value.chapterCounts[chapter] != null) continue
            val text = content(chapter) ?: continue
            measurePageCount(chapter, text, generation)
            kotlinx.coroutines.yield()
        }
    }

    /**
     * 全局页码 → (章节索引, 章内页码)
     * 遍历缓存计算累计页数。时间复杂度 O(n)，n=章数，通常 < 2000。
     */
    fun globalToLocal(globalPageIndex: Int): Pair<Int, Int> {
        return synchronized(cacheLock) {
            var remaining = globalPageIndex
            for (ci in 0 until chapterCount) {
                val count = _bookPages.value.chapterCounts.getOrNull(ci)
                if (count != null) {
                    if (remaining < count) {
                        return@synchronized ci to remaining
                    }
                    remaining -= count
                }
            }
            (chapterCount - 1).coerceAtLeast(0) to 0
        }
    }

    /**
     * (章节索引, 章内页码) → 全局页码
     */
    fun localToGlobal(chapterIndex: Int, pageInChapter: Int): Int {
        return synchronized(cacheLock) {
            var global = 0
            for (ci in 0 until chapterIndex.coerceAtMost(chapterCount)) {
                global += _bookPages.value.chapterCounts.getOrNull(ci) ?: 0
            }
            global + pageInChapter
        }
    }

    /**
     * 获取章节数量
     */
    fun getChapterCount(): Int = chapterCount

    /**
     * 获取总页数（跨所有已布局章节）
     */
    fun getTotalPages(): Int {
        return synchronized(cacheLock) {
            var total = 0
            for (ci in 0 until chapterCount) {
                total += _bookPages.value.chapterCounts.getOrNull(ci) ?: 0
            }
            total
        }
    }

    /**
     * 获取指定章的页数
     */
    fun getChapterPageCount(chapterIndex: Int): Int {
        return synchronized(cacheLock) {
            _bookPages.value.chapterCounts.getOrNull(chapterIndex) ?: layoutCache[chapterIndex]?.totalPages ?: 0
        }
    }

    /**
     * 获取章节布局（从缓存）
     */
    fun getChapterLayout(chapterIndex: Int): ChapterLayout? {
        return synchronized(cacheLock) { layoutCache[chapterIndex] }
    }

    /**
     * 获取章内某页的布局信息
     */
    fun getPageLayout(chapterIndex: Int, pageInChapter: Int): PageLayout? {
        return synchronized(cacheLock) {
            layoutCache[chapterIndex]?.pages?.getOrNull(pageInChapter)
        }
    }

    /**
     * 将画布坐标 (x, y) 转换为章节内的字符偏移量。
     * @return 字符偏移量，如果坐标不在文本区域则返回 null
     */
    fun getCharOffsetAtPoint(chapterIndex: Int, pageInChapter: Int, x: Float, y: Float): Int? {
        val chapterLayout = synchronized(cacheLock) { layoutCache[chapterIndex] } ?: return null
        val pageLayout = chapterLayout.pages.getOrNull(pageInChapter) ?: return null
        val sl = chapterLayout.staticLayout

        // 转换坐标：Canvas绘制时translate了marginLeft/marginTop和页偏移
        val textX = x - marginLeft
        val textY = y - marginTop + sl.getLineTop(pageLayout.startLine)

        if (textX < 0 || textY < 0) return null

        val line = sl.getLineForVertical(textY.toInt())
        if (line < pageLayout.startLine || line >= pageLayout.endLine) return null

        val offset = ReaderLineGeometry(sl, sl.text, textAlignment.readerJustificationMode())
            .offsetForHorizontal(line, textX) ?: sl.getOffsetForHorizontal(line, textX)
        return offset.coerceIn(pageLayout.startCharOffset, pageLayout.endCharOffset - 1)
    }

    /**
     * 根据字符偏移量获取该字符所在行的视觉边界（用于高亮绘制）。
     * @return (left, top, right, bottom) 或 null
     */
    fun getCharBounds(chapterIndex: Int, charOffset: Int): android.graphics.Rect? {
        val chapterLayout = synchronized(cacheLock) { layoutCache[chapterIndex] } ?: return null
        val sl = chapterLayout.staticLayout
        if (charOffset < 0 || charOffset > sl.text.length) return null
        val line = sl.getLineForOffset(charOffset)
        val left = ReaderLineGeometry(sl, sl.text, textAlignment.readerJustificationMode())
            .horizontalPosition(charOffset) ?: sl.getPrimaryHorizontal(charOffset)
        val top = sl.getLineTop(line).toFloat()
        val bottom = sl.getLineBottom(line).toFloat()
        return android.graphics.Rect(left.toInt(), top.toInt(), (left + 1).toInt(), bottom.toInt())
    }

    // ── 缓存管理 ──

    fun invalidateChapter(chapterIndex: Int) {
        synchronized(cacheLock) {
            trimAlternate()
            layoutGeneration++
            layoutCache.remove(chapterIndex)
            _bookPages.value = _bookPages.value.copy(generation = layoutGeneration,
                chapterStarts = _bookPages.value.chapterStarts - chapterIndex,
                chapterCounts = _bookPages.value.chapterCounts.toMutableList().apply {
                    if (chapterIndex in indices) this[chapterIndex] = null
                })
        }
    }

    fun invalidateAll() {
        synchronized(cacheLock) {
            trimAlternate()
            layoutGeneration++
            layoutCache.clear()
            _bookPages.value = ReaderBookPages(layoutGeneration, List(chapterCount) { null })
        }
    }

    /** Refresh colors/annotations without throwing away confirmed page boundaries. */
    fun refreshLayouts() = synchronized(cacheLock) {
        trimAlternate()
        layoutGeneration++
        layoutCache.clear()
        _bookPages.value = _bookPages.value.copy(generation = layoutGeneration)
    }
}
