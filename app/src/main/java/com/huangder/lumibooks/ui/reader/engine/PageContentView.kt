package com.huangder.lumibooks.ui.reader.engine
import com.huangder.lumibooks.util.readerLetterSpacingEm
import com.huangder.lumibooks.domain.model.ReaderImageAdjustments
import com.huangder.lumibooks.domain.model.LongPressSelectionRange
import com.huangder.lumibooks.domain.model.selectionRangeAt
import com.huangder.lumibooks.tts.TtsHighlightStyle
import com.huangder.lumibooks.ui.reader.adjustedReaderImages
import com.huangder.lumibooks.ui.reader.AdjustedReaderDrawable
import kotlinx.coroutines.*

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.Selection
import android.text.Spannable
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.text.style.ClickableSpan
import android.text.style.ImageSpan
import android.text.style.URLSpan
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import coil.load
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.ui.reader.readerCoverEdgeColor
import com.huangder.lumibooks.ui.reader.readerBreakStrategyForText
import com.huangder.lumibooks.ui.reader.readerJustificationForText
import com.huangder.lumibooks.ui.reader.readerHyphenationFrequency
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.util.ReaderBackgroundBlurTransformation
import com.huangder.lumibooks.util.parser.EpubParser
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun pageStartsMidParagraph(text: CharSequence, start: Int): Boolean {
    return start > 0 && start <= text.length && !isReaderParagraphBreakChar(text[start - 1])
}

private class PagedSelectableTextView(context: Context) : RoundedHighlightTextView(context) {
    // NOTE: justification must stay NONE (the default).
    // PageLayoutEngine paginates with a plain ALIGN_NORMAL StaticLayout. When
    // justification is enabled, Android's line breaker reserves extra trailing
    // space per line (≈ letterSpacing), so the visible page wraps one character
    // earlier than the pagination. The page-final line then contains the extra
    // character and pokes out past the right margin (and the right margin
    // renders far wider than the setting when letterSpacing > 0).

    override fun scrollTo(x: Int, y: Int) {
        // A page is a fixed viewport. TextView may otherwise scroll horizontally
        // to reveal its selection after slot rotation, clipping the page until the next tap.
        super.scrollTo(0, 0)
    }

    override fun canScrollHorizontally(direction: Int): Boolean = false

    override fun canScrollVertically(direction: Int): Boolean = false

}

/**
 * 单页内容 View，替代 PageSurfaceView（Bitmap 容器）。
 *
 * 双层架构：
 * - **JustifiedTextView**（可见）：按选择层的同一个 Layout 绘制文字和排版装饰
 * - **TextView**（选择层）：文字本身不绘制，只保留系统选择、复制、手柄和触摸流程
 *
 * 两层共享 Layout 行边界和 ReaderLineGeometry，避免厂商 Editor 的光标坐标与可见文字
 * 来自不同排版结果而产生累计偏移。
 */
class PageContentView(context: Context) : FrameLayout(context) {
    /** Record ink into the curl's own display list, without borrowing hidden child RenderNodes. */
    internal fun drawCurlFrame(canvas: android.graphics.Canvas) {
        background?.let {
            it.setBounds(0, 0, width, height)
            it.draw(canvas)
        }
        drawReaderCurlChildren(canvas, this)
    }

    internal var initialSelectionRangeProvider: ((Int, IntRange) -> IntRange?)? = null
    var longPressSelectionRange: LongPressSelectionRange = LongPressSelectionRange.DEFAULT
        set(value) {
            field = value
            (textView as? RoundedHighlightTextView)?.longPressSelectionRange = value
            verticalTextView.longPressSelectionRange = value
        }

    companion object {
        private const val TAG = "PageContentView"
        private const val SEARCH_HIGHLIGHT_RGB = 0x00FFE082
        internal const val TTS_HIGHLIGHT_RGB = 0x00FF9E80
        internal const val UNDERLINE_FLAG = 0xFE
        internal const val STRAIGHT_UNDERLINE_FLAG = 0xFD
        internal const val DOUBLE_UNDERLINE_FLAG = 0xFC
        internal const val FRAME_FLAG = 0xFA
        internal const val DASHED_UNDERLINE_FLAG = 0xFB
        /** buildHighlights 用 alpha 字节标记「ReadView 自持的瞬态选区」。 */
        internal const val READER_SELECTION_FLAG = 0xFD
        /** 瞬态选区固定使用的透明度（与系统选区 readerSelectionColor 一致）。 */
        private const val READER_SELECTION_ALPHA = 0x40
        /** 透明哨兵色：表示该三元组是笔记末尾的消息图标，而不是高亮。 */
        internal const val NOTE_MARKER_SENTINEL = 0x00C0FFEE
    }

    private val backgroundImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        isClickable = false
        isFocusable = false
        visibility = View.GONE
    }

    private val coverImageView = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_CENTER
        isClickable = false
        isFocusable = false
        visibility = View.GONE
    }

    /** Transparent selection/controller layer. Its Layout remains the canonical geometry source. */
    val textView: TextView = PagedSelectableTextView(context).apply {
        readerSelectionOnly = true
        setTextIsSelectable(true)
        gravity = Gravity.TOP
        includeFontPadding = false
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            // PageLayoutEngine's StaticLayout does not expand lines for fallback-font metrics.
            // Keep the visible page on the same line-height model so its last line fits.
            setFallbackLineSpacing(false)
        }
        breakStrategy = android.text.Layout.BREAK_STRATEGY_SIMPLE
        hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
        setTextColor(0xFF333333.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 56f)
    }

    /** 可见文字层；它 reuses textView's Layout so glyphs and selection share coordinates. */
    private val justifiedView = JustifiedTextView(context).apply {
        setDefaultTextColor(0xFF333333.toInt())
        setTextSize(56f)
        visibility = View.VISIBLE
    }

    private val verticalTextView = VerticalTextView(context).apply {
        visibility = View.GONE
    }

    init {
        (textView as? RoundedHighlightTextView)?.initialSelectionRangeProvider = { offset, line ->
            initialSelectionRangeProvider?.invoke(offset, line)
        }
        isClickable = false
        isFocusable = false
        isLongClickable = false
        addView(backgroundImageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(coverImageView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        // Visible text is drawn first; the transparent selection layer is kept
        // above it so its custom selection/handle overlay is visible and can
        // receive the touch stream.
        addView(justifiedView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(textView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(verticalTextView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        justifiedView.setSourceLayoutProvider { textView.layout }
        (textView as? RoundedHighlightTextView)?.onReaderTextReplaced = { sp ->
            onTextSet?.invoke(sp)
        }
    }

    private var readerBackgroundImagePath: String? = null
    private var readerBackgroundImageOpacity: Float = 1f
    private var readerBackgroundImageBlurDp: Float = 0f
    private var backgroundImageNeedsRetry = false
    private var backgroundImageRequestGeneration = 0L
    private var currentBgColor: Int = 0
    private var showingCoverPage = false
    private var coverImageSpan: ImageSpan? = null
    private var coverColorJob: Job? = null

    fun setReaderBackground(
        color: Int,
        imagePath: String?,
        imageOpacity: Float = 1f,
        imageBlurDp: Float = 0f
    ) {
        val changed = currentBgColor != color
        currentBgColor = color
        if (changed) coverImageSpan?.let(::updateCoverColor)
        setBackgroundColor(color)
        backgroundImageView.setBackgroundColor(color)
        val opacity = imageOpacity.coerceIn(0f, 1f)
        val blurDp = imageBlurDp.coerceIn(0f, 40f)
        val imageChanged = readerBackgroundImagePath != imagePath
        val blurChanged = readerBackgroundImageBlurDp != blurDp

        // Opacity belongs to the view, not the decoded image. Reloading on every
        // slider tick cancels the in-flight blur and clears the visible drawable.
        readerBackgroundImageOpacity = opacity
        backgroundImageView.alpha = opacity
        if (!imageChanged && !blurChanged && !backgroundImageNeedsRetry) return

        readerBackgroundImagePath = imagePath
        readerBackgroundImageBlurDp = blurDp
        backgroundImageNeedsRetry = false
        val requestGeneration = ++backgroundImageRequestGeneration
        if (imagePath == null) {
            backgroundImageView.load(null)
            backgroundImageView.visibility = View.GONE
        } else {
            val imageFile = File(imagePath)
            if (!imageFile.isFile) {
                // A temporarily unavailable file must not latch an empty image
                // as an already-applied background for the lifetime of the page.
                backgroundImageNeedsRetry = true
                return
            }
            val previousImage = backgroundImageView.drawable
            backgroundImageView.visibility = View.VISIBLE
            backgroundImageView.load(imageFile) {
                allowHardware(false)
                crossfade(false)
                placeholder(previousImage)
                error(previousImage)
                listener(
                    onError = { _, _ ->
                        if (requestGeneration == backgroundImageRequestGeneration) backgroundImageNeedsRetry = true
                    },
                    onSuccess = { _, _ ->
                        if (requestGeneration == backgroundImageRequestGeneration) backgroundImageNeedsRetry = false
                    }
                )
                val radiusPx = blurDp * resources.displayMetrics.density
                if (radiusPx >= 0.5f) {
                    transformations(ReaderBackgroundBlurTransformation(radiusPx.roundToInt()))
                }
            }
        }
    }

    internal fun retryReaderBackground() {
        if (backgroundImageNeedsRetry) {
            setReaderBackground(
                currentBgColor,
                readerBackgroundImagePath,
                readerBackgroundImageOpacity,
                readerBackgroundImageBlurDp
            )
        }
    }

    /**
     * 渐变动画用：把背景清为透明，让 ReadView 的实心背景充当"静止底层"。
     * 这样只有文字内容会随 alpha 淡入，背景不会动。
     * 动画结束后由 [restoreBackgroundForFade] 或下一次 [setReaderBackground] 恢复。
     */
    internal fun stripBackgroundForFade() {
        setBackgroundColor(android.graphics.Color.TRANSPARENT)
        // 图片背景保持可见：淡入淡出期间作为静止底层，避免露出 ReadView 的白色底色
        backgroundImageView.alpha = if (backgroundImageView.visibility == View.VISIBLE) {
            readerBackgroundImageOpacity
        } else {
            0f
        }
    }

    /**
     * 渐变动画用：设置本页的淡入淡出透明度。
     * - 纯色背景：整页透明（ReadView 实心底色充当静止底层）
     * - 图片背景：整页保持不透明，仅文字淡入淡出，图片背景全程静止
     */
    internal fun setFadeAlpha(alpha: Float) {
        if (backgroundImageView.visibility == View.VISIBLE) {
            textView.alpha = alpha
            justifiedView.alpha = alpha
            verticalTextView.alpha = alpha
        } else {
            textView.alpha = 1f
            justifiedView.alpha = 1f
            verticalTextView.alpha = 1f
            this.alpha = alpha.coerceIn(0f, 1f)
        }
    }

    /** 渐变动画结束 / abort 时恢复背景色；图片背景由下一次 setReaderBackground 完整恢复。 */
    internal fun restoreBackgroundForFade(@Suppress("UNUSED_PARAMETER") bgColor: Int) {
        setBackgroundColor(currentBgColor)
        backgroundImageView.alpha = readerBackgroundImageOpacity
        textView.alpha = 1f
        justifiedView.alpha = 1f
        verticalTextView.alpha = 1f
        this.alpha = 1f
    }

    /**
     * 压制系统浮动工具栏：选词时使用自定义菜单而非系统菜单。
     * 必须在 onSelectionAction 回调设置之后调用，
     * 否则自定义菜单也会被压制。
     */
    fun suppressSystemToolbar() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            textView.setTextClassifier(android.view.textclassifier.TextClassifier.NO_OP)
        }
        textView.customSelectionActionModeCallback = object : android.view.ActionMode.Callback {
            override fun onCreateActionMode(mode: android.view.ActionMode?, menu: android.view.Menu?): Boolean {
                menu?.clear()
                // Keep the native selection controller alive for its handles, but hide
                // the platform floating toolbar. Finishing/returning false here also
                // tears down the handles, while an empty menu still leaves a toolbar
                // container visible on several Android versions.
                hideSelectionToolbar(mode, menu)
                return true
            }
            override fun onPrepareActionMode(mode: android.view.ActionMode?, menu: android.view.Menu?): Boolean {
                menu?.clear()
                hideSelectionToolbar(mode, menu)
                return true
            }
            override fun onActionItemClicked(mode: android.view.ActionMode?, item: android.view.MenuItem?): Boolean = false
            override fun onDestroyActionMode(mode: android.view.ActionMode?) {}
        }
    }

    private fun hideSelectionToolbar(
        mode: android.view.ActionMode?,
        menu: android.view.Menu?
    ) {
        menu?.clear()
        mode?.hide(Long.MAX_VALUE)
        // FloatingToolbar can be re-prepared after the callback returns. Reapply
        // the hidden state on the next main-loop turn without ending selection.
        textView.post {
            menu?.clear()
            mode?.hide(Long.MAX_VALUE)
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false

    /** 文本设置完成后的回调（ReadView 用于注册 SpanWatcher） */
    var onTextSet: ((Spannable) -> Unit)? = null

    /** 简繁转换模式，默认 "original"（不转换） */
    var chineseMode: String = "original"

    /** 原始 spannable（含真实 BitmapDrawable ImageSpan），供 syncText/moveSlot 使用 */
    private var originalSpannable: Spannable? = null
    private var imageSettings = ReaderImageAdjustments()
    private var imageScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun setImageAdjustments(settings: ReaderImageAdjustments) {
        if (imageSettings == settings) return
        imageSettings = settings
        val current = originalSpannable ?: return
        val adjusted = adjustedReaderImages(current, settings, imageScope) { invalidateRenderers(); coverImageView.invalidate() }
        syncText(adjusted, adjusted as? Spannable, justifyLastLine, chapterStartOffset, verticalGeometry)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!imageScope.isActive) {
            imageScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            coverImageSpan?.let(::updateCoverColor)
            originalSpannable?.let {
                adjustedReaderImages(it, imageSettings, imageScope) { invalidateRenderers(); coverImageView.invalidate() }
            }
        }
    }

    override fun onDetachedFromWindow() {
        imageScope.cancel()
        super.onDetachedFromWindow()
    }
    /** 最近一次写入的瞬态跨页选区（章节级），避免拖拽时重复刷同一个范围。 */
    private var appliedReaderSelection: Pair<Int, Int>? = null
    private var appliedReaderSelectionColor: Int = 0
    private var justifyLastLine: Boolean = false
    private var writingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL
    private var configuredTextAlignment = ReaderTextAlignment.NATURAL

    private fun configureTextBreaking(text: CharSequence) {
        val strategy = configuredTextAlignment.readerBreakStrategyForText(text)
        val hyphenation = readerHyphenationFrequency(text)
        val justification = configuredTextAlignment.readerJustificationForText(text)
        if (textView.breakStrategy != strategy) textView.breakStrategy = strategy
        if (textView.hyphenationFrequency != hyphenation) textView.hyphenationFrequency = hyphenation
        if (textView.justificationMode != Layout.JUSTIFICATION_MODE_NONE) {
            textView.justificationMode = Layout.JUSTIFICATION_MODE_NONE
        }
        (textView as? RoundedHighlightTextView)?.readerJustificationMode = justification
        justifiedView.readerBreakStrategy = strategy
        justifiedView.readerJustificationMode = justification
    }
    private var verticalGeometry: VerticalPageGeometry? = null
    /** User switch: stretch full pages to the bottom margin. */
    private var bottomAligned = false
    private var glossBandPx = 0f
    // Vertical placement is defined solely by the configured padding. The page
    // itself may still move during a page-turn animation, but its text layers
    // must not receive a page-specific offset.
    private fun resetPageVerticalPosition() {
        textView.translationY = 0f
        justifiedView.translationY = 0f
        verticalTextView.translationY = 0f
    }

    fun setPageContent(
        fullText: CharSequence,
        startChar: Int,
        endChar: Int,
        highlights: List<Triple<Int, Int, Int>> = emptyList(),
        verticalGeometry: VerticalPageGeometry? = null,
        endHyphenEdit: Int = 0
    ) {
        // 文本被整体重建：瞬态选区缓存失效（新 spannable 由 highlights 重新带上）
        appliedReaderSelection = null
        this.verticalGeometry = verticalGeometry
        resetPageVerticalPosition()
        if (startChar < 0 || endChar > fullText.length || startChar >= endChar) {
            chapterStartOffset = startChar
            textView.text = ""
            justifyLastLine = false
            (textView as? RoundedHighlightTextView)?.readerForceLastLineJustification = false
            justifiedView.justifyLastLine = false
            justifiedView.text = null
            verticalTextView.clearPage()
            clearCoverPage()
            return
        }

        // 🔥 跳过页面开头的空行（段间距的空白行落在页面顶部时不需要显示）
        var actualStart = startChar
        while (actualStart < endChar && fullText[actualStart] == '\n') {
            actualStart++
        }
        chapterStartOffset = actualStart

        if (actualStart >= endChar) {
            textView.text = ""
            justifyLastLine = false
            (textView as? RoundedHighlightTextView)?.readerForceLastLineJustification = false
            justifiedView.justifyLastLine = false
            justifiedView.text = null
            verticalTextView.clearPage()
            clearCoverPage()
            return
        }

        justifyLastLine = endChar < fullText.length &&
            !readerLineEndsParagraph(fullText, actualStart, endChar)
        (textView as? RoundedHighlightTextView)?.readerForceLastLineJustification = justifyLastLine
        justifiedView.justifyLastLine = justifyLastLine

        val subText = fullText.subSequence(actualStart, endChar)

        // 简繁转换（在切片后、应用高亮前）
        // 🔥 使用 convertPreservingSpans 保留所有 span（ImageSpan/LeadingMarginSpan 等）
        val pageText = if (chineseMode != "original") {
            com.huangder.lumibooks.util.ChineseConverter.convertPreservingSpans(subText, chineseMode)
        } else {
            subText
        }

        // 🔥 保留 span：直接用 SpannableStringBuilder(Spanned) 保留所有 span（含 ImageSpan）
        // toString() 会把 ImageSpan 变成 U+FFFC "obj" 字符，图片丢失
        val spannable = if (pageText is android.text.Spanned) {
            SpannableStringBuilder(pageText)
        } else {
            SpannableStringBuilder(pageText)
        }
        if (subText is android.text.Spanned) {
            // SpannableStringBuilder(pageText) 已复制原段落的 LeadingMarginSpan。
            // 必须先移除，再按页面是否从段落中间开始重新挂载。
            spannable.getSpans(0, spannable.length, android.text.style.LeadingMarginSpan::class.java)
                .forEach(spannable::removeSpan)
            spannable.getSpans(
                0,
                spannable.length,
                com.huangder.lumibooks.util.parser.EpubParser.ParagraphLineHeightSpan::class.java
            ).forEach(spannable::removeSpan)

            // 恢复 LeadingMarginSpan（首行缩进）
            // 如果页面从段落中间开始（前一个字符不是 \n），跳过开头到第一个 \n 的缩进
            val startsMidParagraph = pageStartsMidParagraph(fullText, actualStart)
            val lms = subText.getSpans(0, subText.length, android.text.style.LeadingMarginSpan::class.java)
            for (lm in lms) {
                val start = subText.getSpanStart(lm).coerceIn(0, spannable.length)
                val end = subText.getSpanEnd(lm).coerceIn(0, spannable.length)
                if (start < end) {
                    if (startsMidParagraph && start == 0) {
                        // 段落跨页续行：去掉开头到第一个 \n 的缩进
                        val firstNl = spannable.indexOf('\n')
                        if (firstNl >= 0 && firstNl < end) {
                            spannable.setSpan(lm, firstNl + 1, end, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
                        }
                        // 如果没有 \n 说明整个页面都是一个段落的续行，不添加缩进
                    } else {
                        spannable.setSpan(lm, start, end, Spannable.SPAN_INCLUSIVE_INCLUSIVE)
                    }
                }
            }
            // 恢复 ParagraphLineHeightSpan（段间距）
            val lhs = subText.getSpans(0, subText.length, com.huangder.lumibooks.util.parser.EpubParser.ParagraphLineHeightSpan::class.java)
            for (lh in lhs) {
                val start = subText.getSpanStart(lh).coerceIn(0, spannable.length)
                val end = subText.getSpanEnd(lh).coerceIn(0, spannable.length)
                val coversOnlySpacerLine = start < end &&
                    (start until end).all { index ->
                        spannable[index] == '\n' || spannable[index] == '\r'
                    }
                if (coversOnlySpacerLine) {
                    spannable.setSpan(lh, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
        }

        // 应用高亮（将全局偏移转换为页内偏移，基于 actualStart 而非 startChar）
        for ((hStart, hEnd, hColor) in highlights) {
            if (hColor == NOTE_MARKER_SENTINEL) {
                // 图标挂在笔记最后一个可见字上，且只在该字所在的页显示；
                // 结尾的换行/空格可能被分页裁掉，不能作为锚点。
                val visibleEnd = readerNoteMarkerEnd(fullText, hStart, hEnd)
                val local = visibleEnd - actualStart
                if (visibleEnd > hStart && local in 1..spannable.length) {
                    spannable.setSpan(
                        ReaderNoteMarkerSpan(chapterEnd = hEnd),
                        local - 1, local,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                continue
            }
            val localStart = (hStart - actualStart).coerceIn(0, spannable.length)
            val localEnd = (hEnd - actualStart).coerceIn(0, spannable.length)
            if (localStart < localEnd) {
                if ((hColor and 0x00FFFFFF) == SEARCH_HIGHLIGHT_RGB) {
                    spannable.setSpan(
                        ReaderSearchHighlightSpan(hColor ushr 24),
                        localStart, localEnd,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                } else if ((hColor and 0x00FFFFFF) == TTS_HIGHLIGHT_RGB) {
                    spannable.setSpan(
                        TtsSentenceHighlightSpan(TtsHighlightAppearance.onPaper(currentBgColor, ttsHighlightStyle)),
                        localStart, localEnd,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                } else if (hColor ushr 24 in DASHED_UNDERLINE_FLAG..UNDERLINE_FLAG) {
                    // 涓嬪垝绾匡細浣跨敤鏂囧瓧棰滆壊 + 涓嬪垝绾匡紝涓嶇敾鑳屾櫙
                    val underlineColor = 0xFF000000.toInt() or (hColor and 0x00FFFFFF)
                    val mode = when (hColor ushr 24) {
                        STRAIGHT_UNDERLINE_FLAG -> 1
                        DOUBLE_UNDERLINE_FLAG -> 2
                        DASHED_UNDERLINE_FLAG -> 4
                        else -> 3
                    }
                    spannable.setSpan(WaveUnderlineSpan(underlineColor, mode), localStart, localEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (hColor ushr 24 == READER_SELECTION_FLAG) {
                    // 跨页选择：ReadView 自持的瞬态选区（不落库）
                    spannable.setSpan(
                        ReaderSelectionHighlightSpan(
                            (READER_SELECTION_ALPHA shl 24) or (hColor and 0x00FFFFFF)
                        ),
                        localStart, localEnd,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                } else {
                    spannable.setSpan(
                        ReaderHighlightSpan(hColor, frame = hColor ushr 24 == FRAME_FLAG),
                        localStart, localEnd,
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            }
        }

        // 🔥 诊断：检测 U+FFFC 但没有 ImageSpan 的字符位置（图片加载失败）
        var orphanFFFC = 0
        for (i in 0 until spannable.length) {
            if (spannable[i] == '￼' && spannable.getSpans(i, i + 1, android.text.style.ImageSpan::class.java).isEmpty()) {
                orphanFFFC++
            }
        }
        if (orphanFFFC > 0) {
            Log.w(TAG, "setPageContent: $orphanFFFC U+FFFC without ImageSpan — images failed to load at page offset")
        }

        // One layout now owns visible glyphs, images, highlights, and selection geometry.
        val adjusted = adjustedReaderImages(spannable, imageSettings, imageScope) { invalidateRenderers(); coverImageView.invalidate() } as Spannable
        if (justifyLastLine && configuredTextAlignment == ReaderTextAlignment.NATURAL && !writingMode.isVertical) {
            val following = fullText.subSequence(endChar, minOf(endChar + 32, fullText.length))
            adjusted.setReaderLineContinuation(if (chineseMode == "original") following else
                com.huangder.lumibooks.util.ChineseConverter.convertPreservingSpans(following, chineseMode))
        }
        if (endHyphenEdit != 0 && adjusted.isNotEmpty()) {
            adjusted.setSpan(ReaderPageEndHyphenSpan(endHyphenEdit), adjusted.length - 1, adjusted.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        configureTextBreaking(adjusted)
        // Full pages end on the same bottom edge; the chapter's last page keeps
        // its natural length.
        if ((bottomAligned || glossBandPx > 0f) && !writingMode.isVertical &&
            verticalGeometry == null && endChar < fullText.length
        ) {
            applyReaderPageBottomAlignment(adjusted, ReaderPageTextMetrics(
                paint = textView.paint,
                width = textView.width - textView.paddingLeft - textView.paddingRight,
                height = textView.height - textView.paddingTop - textView.paddingBottom - kotlin.math.ceil(glossBandPx).toInt(),
                lineSpacingExtra = textView.lineSpacingExtra,
                lineSpacingMultiplier = textView.lineSpacingMultiplier,
                breakStrategy = textView.breakStrategy,
                hyphenationFrequency = textView.hyphenationFrequency,
                justificationMode = textView.justificationMode
            ), onlyExcessGap = !bottomAligned)
        }
        textView.text = adjusted
        textView.scrollTo(0, 0)
        justifiedView.text = adjusted
        // 保存原始 spannable（含真实 BitmapDrawable ImageSpan），供 moveSlot/syncText 使用
        this.originalSpannable = adjusted
        updateCoverPage(adjusted)

        // setTextIsSelectable(true) 时 Android 内部通过 Editable.Factory.newEditable() 创建副本
        // 必须从 textView.text 取实际存储的 Spannable，否则 SpanWatcher 注册在死对象上
        val actualSpannable = textView.text as? Spannable ?: spannable
        // The selectable layer used to paint highlights itself and needed a software layer for
        // them. It is selection-only now (readerSelectionOnly): highlights, TTS and underlines are
        // drawn by the visible renderers, and the selection uses the same hardware-safe painter.
        // A software layer only cost a full-page CPU bitmap per slot and a re-upload per change.
        ensureHardwareSelectionLayer()
        verticalTextView.setPage(actualSpannable, verticalGeometry, actualStart)
        onTextSet?.invoke(actualSpannable)
        invalidateRenderers()
    }

    internal var ttsHighlightStyle = TtsHighlightStyle.TEXT

    /** Update the sentence overlay without rebuilding text, images, or pagination. */
    /** Foreign-language glosses: redraw only, the page text and layout are untouched. */
    fun setGloss(style: ReaderGlossStyle, index: com.huangder.lumibooks.vocabulary.GlossIndex) {
        justifiedView.setGloss(style, index)
    }

    fun updateTtsHighlight(chapterStart: Int?, chapterEnd: Int?) {
        val actualSpannable = textView.text as? Spannable
        val sourceSpannable = originalSpannable
        val targets = buildList {
            actualSpannable?.let(::add)
            val visible = justifiedView.text as? Spannable
            if (visible != null && visible !== actualSpannable && visible !== sourceSpannable) add(visible)
            if (sourceSpannable != null && sourceSpannable !== actualSpannable) add(sourceSpannable)
        }
        targets.forEach { text ->
            text.getSpans(0, text.length, TtsSentenceHighlightSpan::class.java)
                .forEach(text::removeSpan)
        }

        val localStart = chapterStart?.minus(chapterStartOffset)?.coerceIn(0, actualSpannable?.length ?: 0)
        val localEnd = chapterEnd?.minus(chapterStartOffset)?.coerceIn(0, actualSpannable?.length ?: 0)
        if (localStart != null && localEnd != null && localStart < localEnd) {
            val appearance = TtsHighlightAppearance.onPaper(currentBgColor, ttsHighlightStyle)
            targets.forEach { text ->
                text.setSpan(
                    TtsSentenceHighlightSpan(appearance),
                    localStart.coerceAtMost(text.length),
                    localEnd.coerceAtMost(text.length),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        textView.invalidate()
        justifiedView.invalidate()
        verticalTextView.invalidate()
        invalidate()
    }

    /**
     * 原位更新「跨页选择」的瞬态选区高亮。
     *
     * 只为拖拽期间服务：不改文本、不重排版、不触发父布局，因此拖动过程中
     * 每帧调用也不会掉帧。偏移是**章节级**半开区间，页内会自动求交。
     */
    fun updateReaderSelection(chapterStart: Int?, chapterEnd: Int?, color: Int) {
        val requested = if (chapterStart != null && chapterEnd != null && chapterEnd > chapterStart) {
            chapterStart to chapterEnd
        } else {
            null
        }
        if (requested == appliedReaderSelection && color == appliedReaderSelectionColor) return
        appliedReaderSelection = requested
        appliedReaderSelectionColor = color
        val actualSpannable = textView.text as? Spannable
        val sourceSpannable = originalSpannable
        val targets = buildList {
            actualSpannable?.let(::add)
            val visible = justifiedView.text as? Spannable
            if (visible != null && visible !== actualSpannable && visible !== sourceSpannable) add(visible)
            if (sourceSpannable != null && sourceSpannable !== actualSpannable) add(sourceSpannable)
        }
        targets.forEach { text ->
            text.getSpans(0, text.length, ReaderSelectionHighlightSpan::class.java)
                .forEach(text::removeSpan)
        }

        val length = actualSpannable?.length ?: 0
        val localStart = chapterStart?.minus(chapterStartOffset)?.coerceIn(0, length)
        val localEnd = chapterEnd?.minus(chapterStartOffset)?.coerceIn(0, length)
        if (localStart != null && localEnd != null && localStart < localEnd) {
            targets.forEach { text ->
                text.setSpan(
                    ReaderSelectionHighlightSpan(color),
                    localStart.coerceAtMost(text.length),
                    localEnd.coerceAtMost(text.length),
                    Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        textView.invalidate()
        justifiedView.invalidate()
        invalidate()
    }

    /**
     * 结束本页的系统选区会话：清掉 Selection span、收起手柄与放大镜。
     *
     * 必须在页面文本被替换（翻页槽位轮转）之前调用：否则系统手柄会用失效的
     * Layout 计算偏移，写出越界选区并崩溃。
     */
    fun endNativeSelection() {
        val spannable = textView.text as? Spannable
        if (spannable != null) {
            if (android.text.Selection.getSelectionStart(spannable) >= 0 ||
                android.text.Selection.getSelectionEnd(spannable) >= 0
            ) {
                android.text.Selection.removeSelection(spannable)
            }
        }
        // 派发 CANCEL 终止手柄事件流，Editor 收到后收起选择手柄。
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        cancel.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        try {
            textView.dispatchTouchEvent(cancel)
        } finally {
            cancel.recycle()
        }
        (textView as? RoundedHighlightTextView)?.endReaderSelectionSession()
        justifiedView.invalidate()
        invalidate()
    }

    /**
     * 章节级字符偏移处的手柄圆点位置（本 PageContentView 坐标系）。
     * 偏移不在本页时返回 null。
     */
    fun readerSelectionHandlePosition(chapterOffset: Int, trailing: Boolean): android.graphics.PointF? {
        val length = textView.text?.length ?: 0
        val local = chapterOffset - chapterStartOffset
        if (length <= 0 || local < 0 || local > length) return null
        val point = (textView as? RoundedHighlightTextView)
            ?.readerHandleCirclePosition(local, trailing) ?: return null
        return android.graphics.PointF(
            point.x + textView.left,
            point.y + textView.top
        )
    }

    /** 选区手柄被拖出页面内容区时转交给 ReadView（跨页选择）。 */
    var onReaderHandleDragBeyondEdge: ((direction: Int, draggingStartHandle: Boolean) -> Unit)?
        get() = (textView as? RoundedHighlightTextView)?.onReaderHandleDragBeyondEdge
        set(value) {
            (textView as? RoundedHighlightTextView)?.onReaderHandleDragBeyondEdge = value
        }

    private fun updateCoverPage(spannable: Spannable) {
        val isMarkedCover = spannable.getSpans(
            0,
            spannable.length,
            EpubParser.CoverPageSpan::class.java
        ).isNotEmpty()
        val image = spannable.getSpans(0, spannable.length, ImageSpan::class.java).singleOrNull()
        if (!isMarkedCover || image == null) {
            clearCoverPage()
            return
        }

        showingCoverPage = true
        coverImageSpan = image
        updateCoverColor(image)
        // ImageView sizes its drawable to intrinsic dimensions. Keep those
        // display bounds separate from the ImageSpan's fixed layout bounds.
        coverImageView.setImageDrawable(AdjustedReaderDrawable(image.drawable))
        coverImageView.visibility = View.VISIBLE
        updateContentRendererVisibility()
    }

    private fun updateCoverColor(image: ImageSpan) {
        coverColorJob?.cancel()
        val fallback = currentBgColor
        val drawable = image.drawable
        val original = (drawable as? AdjustedReaderDrawable)?.source ?: drawable
        if (original !is com.huangder.lumibooks.util.parser.ReaderImagePixelSource) {
            coverImageView.setBackgroundColor(readerCoverEdgeColor(drawable, fallback))
            return
        }
        // An image-only page can be a high-resolution poster. Never block a slot
        // rotation on its ZIP stream or apply a stale result to a recycled view.
        coverImageView.setBackgroundColor(fallback)
        coverColorJob = imageScope.launch {
            val color = withContext(Dispatchers.IO) { readerCoverEdgeColor(drawable, fallback) }
            if (coverImageSpan === image && currentBgColor == fallback) coverImageView.setBackgroundColor(color)
        }
    }

    private fun clearCoverPage() {
        coverColorJob?.cancel()
        coverColorJob = null
        showingCoverPage = false
        coverImageSpan = null
        coverImageView.setBackgroundColor(Color.TRANSPARENT)
        coverImageView.setImageDrawable(null)
        coverImageView.visibility = View.GONE
        updateContentRendererVisibility()
    }

    private fun ensureHardwareSelectionLayer() {
        if (textView.layerType == View.LAYER_TYPE_SOFTWARE) textView.setLayerType(View.LAYER_TYPE_NONE, null)
    }

    private fun updateContentRendererVisibility() {
        val vertical = writingMode.isVertical
        textView.visibility = if (showingCoverPage || vertical) View.INVISIBLE else View.VISIBLE
        justifiedView.visibility = if (!showingCoverPage && !vertical) View.VISIBLE else View.GONE
        verticalTextView.visibility = if (!showingCoverPage && vertical) View.VISIBLE else View.GONE
    }

    fun setSearchHighlightAlpha(alpha: Int) {
        originalSpannable
            ?.getSpans(0, originalSpannable?.length ?: 0, ReaderSearchHighlightSpan::class.java)
            ?.forEach { it.alpha = alpha.coerceIn(0, 255) }
        textView.invalidate()
        justifiedView.invalidate()
        verticalTextView.invalidate()
    }

    /** 笔记高亮/划线的用户几何参数：只重绘，不重排。 */
    fun setAnnotationStyle(style: ReaderAnnotationStyle) {
        justifiedView.annotationStyle = style
        verticalTextView.annotationStyle = style
        (textView as? RoundedHighlightTextView)?.annotationStyle = style
    }

    /**
     * 配置 TextView 样式。
     * 同时配置隐藏的 TextView（用于 layout 计算）和可见的 JustifiedTextView（用于渲染）。
     */
    fun configure(
        fontSizePx: Float,
        textColor: Int,
        lineHeightMult: Float = 1.5f,
        lineSpacingExtraPx: Float = 0f,
        letterSpacingPx: Float = 0f,
        typeface: Typeface = Typeface.DEFAULT,
        marginLeftPx: Float = 48f,
        marginTopPx: Float = 32f,
        marginRightPx: Float = 48f,
        marginBottomPx: Float = 32f,
        highlightColor: Int = 0x40007AFF.toInt(),
        accentColor: Int = 0xFF007AFF.toInt(),
        textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
        writingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL,
        boldText: Boolean = false,
        bottomAligned: Boolean = false,
        glossBandPx: Float = 0f
    ) {
        this.writingMode = writingMode
        this.bottomAligned = bottomAligned
        this.glossBandPx = glossBandPx
        configuredTextAlignment = textAlignment
        val spacingRatio = readerLetterSpacingEm(letterSpacingPx, fontSizePx)

        // Native TextView is the visible renderer as well as the selection owner.
        if (textView.paint.textSize != fontSizePx) {
            textView.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSizePx)
        }
        textView.setTextColor(textColor)
        if (textView.typeface !== typeface) {
            textView.typeface = typeface
        }
        // 正文字重（PR #19 #24）：选择层 paint 即分页引擎 sharedTextPaint 的来源，
        // 在此设置后 StaticLayout 行宽与渲染保持一致
        if (textView.paint.isFakeBoldText != boldText) {
            textView.paint.isFakeBoldText = boldText
            textView.invalidate()
        }
        justifiedView.setFakeBold(boldText)
        // TextView.setLineSpacing() always discards its internal Layout, even when
        // both values are unchanged. Page-turn completion configures every slot;
        // avoid clearing the freshly built destination layout immediately before
        // RoundedHighlightTextView draws its saved highlight background.
        if (textView.lineSpacingExtra != lineSpacingExtraPx ||
            textView.lineSpacingMultiplier != lineHeightMult
        ) {
            textView.setLineSpacing(lineSpacingExtraPx, lineHeightMult)
        }
        if (textView.letterSpacing != spacingRatio) {
            textView.letterSpacing = spacingRatio
        }
        // 🔥 守卫：仅在值变更时才设置，避免无条件触发 nullLayouts() + requestLayout()
        // Android 的 setBreakStrategy/setHyphenationFrequency 不检查相等性，即使值相同
        // 也会无效化已存在的 Layout，导致多余的 layout pass → 内容位移
        configureTextBreaking(textView.text ?: "")
        // 🔥 守卫：仅在 padding 实际变更时调用 setPadding，避免无谓的 requestLayout()
        val ml = marginLeftPx.toInt()
        val mt = marginTopPx.toInt()
        val mr = marginRightPx.toInt()
        val mb = marginBottomPx.toInt()
        if (textView.paddingLeft != ml || textView.paddingTop != mt ||
            textView.paddingRight != mr || textView.paddingBottom != mb) {
            textView.setPadding(ml, mt, mr, mb)
        }
        // Native selection geometry does not include TextLine's justification spacing.
        // Keep its handles/action mode, but draw the selection background ourselves.
        (textView as? RoundedHighlightTextView)?.readerSelectionColor = highlightColor
        textView.highlightColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            (textView as? RoundedHighlightTextView)?.configureReaderSelectionHandles(accentColor)
        }

        // 配置可见的 JustifiedTextView（两端对齐渲染）
        justifiedView.setTextSize(fontSizePx)
        justifiedView.setDefaultTextColor(textColor)
        justifiedView.setTypeface(typeface)
        justifiedView.setLineSpacing(lineSpacingExtraPx, lineHeightMult)
        justifiedView.setLetterSpacing(spacingRatio)
        if (justifiedView.paddingLeft != ml || justifiedView.paddingTop != mt ||
            justifiedView.paddingRight != mr || justifiedView.paddingBottom != mb) {
            justifiedView.setPadding(ml, mt, mr, mb)
        }
        verticalTextView.configure(fontSizePx, textColor, typeface, accentColor)
        if (verticalTextView.paddingLeft != ml || verticalTextView.paddingTop != mt ||
            verticalTextView.paddingRight != mr || verticalTextView.paddingBottom != mb) {
            verticalTextView.setPadding(ml, mt, mr, mb)
        }
        updateContentRendererVisibility()
        resetPageVerticalPosition()
    }

    /** Kept for coordinate callers; page content no longer has a page-specific offset. */
    fun getPageVerticalOffset(): Float = 0f

    /** 获取当前 TextView 的 Spannable（用于读取选区等） */
    fun getTextSpannable(): Spannable? = textView.text as? Spannable

    fun getVisualLineInfo(offset: Int): Pair<Int, Int>? = justifiedView.getLineInfoForOffset(offset)

    fun guideLines(): List<ReaderGuideLine> {
        if (showingCoverPage || writingMode.isVertical) return emptyList()
        val text = textView.text ?: return emptyList()
        val layout = textView.layout ?: return emptyList()
        val sideInset = 8f * resources.displayMetrics.density
        return readableGuideLines(
            text, layout,
            sideInset,
            (width - sideInset).coerceAtLeast(sideInset),
            (textView.top + textView.totalPaddingTop).toFloat(),
            density = resources.displayMetrics.density
        ).map { it.copy(startOffset = it.startOffset + chapterStartOffset) }
    }

    /** 返回页面坐标处的笔记消息图标（横排/竖排均支持）。 */
    internal fun noteMarkerAt(x: Float, y: Float): ReaderNoteMarker? {
        if (showingCoverPage) return null
        val minTouch = 32f * resources.displayMetrics.density
        return if (writingMode.isVertical) {
            verticalTextView.noteMarkerAt(x - verticalTextView.left, y - verticalTextView.top, minTouch)
        } else {
            justifiedView.noteMarkerAt(x - justifiedView.left, y - justifiedView.top, minTouch)
        }
    }

    /** 返回指定页面坐标处的 EPUB 链接；未命中链接时返回 null。 */
    fun getLinkAt(x: Float, y: Float): String? = if (writingMode.isVertical) {
        verticalTextView.getLinkAt(x, y)
    } else {
        justifiedView.getLinkAtPosition(x, y)
    }

    /**
     * 返回页面坐标处对应的**章节级**字符偏移；坐标不在正文上时返回 null。
     * 竖排使用字形命中，横排复用选区层（与选词、TTS 淡高亮同一套坐标）。
     */
    fun characterOffsetAt(x: Float, y: Float): Int? {
        if (showingCoverPage) return null
        if (writingMode.isVertical) return verticalTextView.characterOffsetAt(x, y)
        val spannable = textView.text ?: return null
        if (spannable.isEmpty()) return null
        val layout = textView.layout ?: return null
        val tx = x - textView.left - textView.paddingLeft
        val ty = y - textView.top - textView.paddingTop
        if (tx < 0f || ty < 0f || ty >= layout.height) return null
        val line = layout.getLineForVertical(ty.toInt())
        val pageOffset = (textView as? RoundedHighlightTextView)
            ?.readerOffsetForHorizontal(line, tx)
            ?: layout.getOffsetForHorizontal(line, tx)
        return chapterStartOffset + pageOffset.coerceIn(0, spannable.length - 1)
    }

    /**
     * 同 [characterOffsetAt]，但坐标越出正文时不返回 null，而是钳制到页首/页尾的字符。
     *
     * 跨页选择需要它：手指拖出页面内容区时，选区应该延伸到该页的首/末字符，
     * 而不是停在原地（否则拖动与选区对不上）。
     */
    fun clampedCharacterOffsetAt(x: Float, y: Float): Int? {
        if (showingCoverPage) return null
        val spannable = textView.text ?: return null
        if (spannable.isEmpty()) return null
        val layout = textView.layout ?: return null
        if (layout.lineCount <= 0) return null
        val tx = (x - textView.left - textView.paddingLeft).coerceIn(0f, layout.width.toFloat())
        val ty = (y - textView.top - textView.paddingTop)
            .coerceIn(0f, (layout.height - 1).coerceAtLeast(0).toFloat())
        val line = layout.getLineForVertical(ty.toInt())
        val pageOffset = (textView as? RoundedHighlightTextView)
            ?.readerOffsetForHorizontal(line, tx)
            ?: layout.getOffsetForHorizontal(line, tx)
        return chapterStartOffset + pageOffset.coerceIn(0, spannable.length - 1)
    }

    /**
     * Returns the EPUB image at the supplied page coordinate.
     *
     * The native [textView] is the actual visible renderer. Using its [Layout] keeps
     * hit testing aligned with Android's ImageSpan placement instead of the legacy
     * invisible justified renderer, whose line metrics can differ for large images.
     */
    fun getImageAt(x: Float, y: Float): ReaderImageHit? {
        coverImageHit(x, y)?.let { return it }
        if (writingMode.isVertical) return verticalTextView.getImageAt(x, y)
        val spannable = textView.text as? Spannable ?: return null
        val textLayout = textView.layout ?: return null
        val localX = x - textView.totalPaddingLeft + textView.scrollX
        val localY = y - textView.totalPaddingTop + textView.scrollY
        if (localX < 0f || localY < 0f || localY >= textLayout.height) return null
        spannable.floatHit(textLayout, localX, localY,
            (textView.totalPaddingLeft - textView.scrollX).toFloat(),
            (textView.totalPaddingTop - textView.scrollY).toFloat())?.let { return it }

        val line = textLayout.getLineForVertical(localY.toInt())
        val lineStart = textLayout.getLineStart(line)
        val lineEnd = textLayout.getLineEnd(line)
        val images = spannable.getSpans(lineStart, lineEnd, ImageSpan::class.java)
        if (images.isEmpty()) return null
        val geometry = (textView as? RoundedHighlightTextView)?.let {
            ReaderLineGeometry(textLayout, spannable, it.readerJustificationMode, justifyLastLine)
        }

        for (image in images) {
            if (spannable.isFloatingAnchor(image)) continue
            val spanStart = spannable.getSpanStart(image).coerceAtLeast(0)
            val spanEnd = spannable.getSpanEnd(image).coerceAtLeast(spanStart + 1)
            val drawable = image.drawable
            val imageWidth = drawable.bounds.width().toFloat().coerceAtLeast(1f)
            val imageHeight = drawable.bounds.height().toFloat().coerceAtLeast(1f)
            val imageLeft = textView.totalPaddingLeft +
                (geometry?.horizontalPosition(spanStart)
                    ?: textLayout.getPrimaryHorizontal(spanStart)) - textView.scrollX
            val imageTopInLayout = readerImageTop(textLayout, line, image)
            val imageTop = textView.totalPaddingTop + imageTopInLayout - textView.scrollY
            val imageRight = imageLeft + imageWidth
            val imageBottom = imageTop + imageHeight
            if (x !in imageLeft..imageRight || y !in imageTop..imageBottom) continue

            val url = spannable.getSpans(spanStart, spanEnd, URLSpan::class.java)
                .firstOrNull()?.url
            val hasAction = spannable.getSpans(spanStart, spanEnd, ClickableSpan::class.java)
                .isNotEmpty()
            return ReaderImageHit(
                source = image.source.orEmpty(),
                leftPx = imageLeft,
                topPx = imageTop,
                rightPx = imageRight,
                bottomPx = imageBottom,
                naturalWidth = drawable.intrinsicWidth.coerceAtLeast(drawable.bounds.width()),
                naturalHeight = drawable.intrinsicHeight.coerceAtLeast(drawable.bounds.height()),
                link = url,
                hasAction = hasAction
            )
        }
        return null
    }

    private fun coverImageHit(x: Float, y: Float): ReaderImageHit? {
        if (!showingCoverPage || x !in 0f..width.toFloat() || y !in 0f..height.toFloat()) return null
        val image = coverImageSpan ?: return null
        val drawable = image.drawable
        val naturalWidth = drawable.intrinsicWidth.coerceAtLeast(drawable.bounds.width()).coerceAtLeast(1)
        val naturalHeight = drawable.intrinsicHeight.coerceAtLeast(drawable.bounds.height()).coerceAtLeast(1)
        val scale = minOf(width.toFloat() / naturalWidth, height.toFloat() / naturalHeight)
        val displayedWidth = naturalWidth * scale
        val displayedHeight = naturalHeight * scale
        val left = (width - displayedWidth) / 2f
        val top = (height - displayedHeight) / 2f
        val right = left + displayedWidth
        val bottom = top + displayedHeight
        if (x !in left..right || y !in top..bottom) return null

        val spannable = originalSpannable ?: (textView.text as? Spannable)
        val spanStart = spannable?.getSpanStart(image)?.coerceAtLeast(0) ?: 0
        val spanEnd = spannable?.getSpanEnd(image)?.coerceAtLeast(spanStart + 1) ?: 1
        val link = spannable?.getSpans(spanStart, spanEnd, URLSpan::class.java)?.firstOrNull()?.url
        val hasAction = spannable?.getSpans(spanStart, spanEnd, ClickableSpan::class.java)?.isNotEmpty() == true
        return ReaderImageHit(
            source = image.source.orEmpty(),
            leftPx = left,
            topPx = top,
            rightPx = right,
            bottomPx = bottom,
            naturalWidth = naturalWidth,
            naturalHeight = naturalHeight,
            link = link,
            hasAction = hasAction
        )
    }

    /** 缓存当前页在章节中的起始字符偏移（用于选区偏移转换） */
    var chapterStartOffset: Int = 0
        private set

    fun firstVisibleCharacterOffset(): Int? {
        val pageText = textView.text ?: return null
        if (pageText.isEmpty()) return null
        if (writingMode.isVertical) {
            val firstGlyph = verticalGeometry?.glyphs?.firstOrNull { glyph ->
                val localOffset = glyph.startOffset - chapterStartOffset
                localOffset in pageText.indices && !pageText[localOffset].isWhitespace()
            }
            if (firstGlyph != null) return firstGlyph.startOffset
        }
        val localOffset = pageText.indexOfFirst { !it.isWhitespace() }
        return if (localOffset >= 0) chapterStartOffset + localOffset else null
    }

    /**
     * 在指定屏幕坐标处选词并高亮。
     * @return Triple(start, end, selectedText) 或 null
     *   start/end 是**页面内偏移量**，需加 chapterStartOffset 转换为章节偏移量
     */
    fun selectWordAt(x: Float, y: Float): Triple<Int, Int, String>? {
        val spannable = textView.text as? Spannable
        if (spannable == null) {
            Log.w(TAG, "selectWordAt: textView.text is not Spannable, type=${textView.text?.javaClass?.simpleName}")
            return null
        }
        if (spannable.isEmpty()) {
            Log.w(TAG, "selectWordAt: spannable is empty")
            return null
        }

        val layout = textView.layout
        if (layout == null) {
            Log.w(TAG, "selectWordAt: textView.layout is null (view not laid out?)")
            return null
        }

        // 屏幕坐标（ReadView 坐标系）→ TextView 内坐标
        val tx = x - textView.left - textView.paddingLeft
        val ty = y - textView.top - textView.paddingTop

        if (tx < 0 || ty < 0) {
            Log.d(TAG, "selectWordAt: touch outside text area tx=$tx ty=$ty paddingLeft=${textView.paddingLeft} paddingTop=${textView.paddingTop}")
            return null
        }

        val line = layout.getLineForVertical(ty.toInt())
        val offset = (textView as? RoundedHighlightTextView)
            ?.readerOffsetForHorizontal(line, tx)
            ?: layout.getOffsetForHorizontal(line, tx)
        val safeOffset = offset.coerceIn(0, spannable.length - 1)

        val text = spannable.toString()
        val visualLine = layout.getLineStart(line) until layout.getLineEnd(line)
        val range = initialSelectionRangeProvider?.invoke(safeOffset, visualLine)
            ?: text.selectionRangeAt(safeOffset, longPressSelectionRange, visualLine) ?: return null
        val start = range.first
        val end = range.last + 1

        if (end <= start) {
            Log.d(TAG, "selectWordAt: word range invalid start=$start end=$end")
            return null
        }

        // 设置选区高亮
        Selection.setSelection(spannable, start, end)
        val selected = text.substring(start, end)
        Log.d(TAG, "selectWordAt: success! text=\"$selected\" offset=$offset line=$line x=$tx y=$ty")
        return Triple(start, end, selected)
    }

    /** 清除选区 */
    fun clearSelection() {
        val spannable = textView.text as? Spannable
        if (spannable != null && Selection.getSelectionEnd(spannable) > Selection.getSelectionStart(spannable)) {
            Selection.removeSelection(spannable)
            verticalTextView.invalidate()
        }
        // 清掉选区后必须结束放大镜会话并刷新可见文字层，否则放大镜会留在屏幕上
        // （长按高亮改色、删除高亮、菜单取消都会走到这里）。
        (textView as? RoundedHighlightTextView)?.endReaderSelectionSession()
        justifiedView.invalidate()
    }

    /** 选区菜单出现时主动收起放大镜：长按选中后系统不一定会把 ACTION_UP 送到这里。 */
    fun endSelectionMagnifier() {
        (textView as? RoundedHighlightTextView)?.endReaderSelectionSession()
    }

    /** 获取选区范围，无选区返回 null */
    fun getSelectionRange(): Pair<Int, Int>? {
        val spannable = textView.text as? Spannable ?: return null
        val start = Selection.getSelectionStart(spannable)
        val end = Selection.getSelectionEnd(spannable)
        if (start < 0 || end < 0 || end <= start) return null
        return start to end
    }

    /** 清除内容 */
    fun clear() {
        appliedReaderSelection = null
        textView.text = ""
        justifyLastLine = false
        (textView as? RoundedHighlightTextView)?.readerForceLastLineJustification = false
        justifiedView.justifyLastLine = false
        justifiedView.text = null
        verticalTextView.clearPage()
        originalSpannable = null
        verticalGeometry = null
        resetPageVerticalPosition()
        clearCoverPage()
    }

    /** 获取原始 spannable（含真实 ImageSpan），供 moveSlot 使用 */
    fun getJustifiedText(): Spannable? = originalSpannable

    fun getVerticalGeometry(): VerticalPageGeometry? = verticalGeometry

    fun shouldJustifyLastLine(): Boolean = justifyLastLine

    /**
     * 同步设置文本到 textView 和 justifiedView。
     * 用于外部直接设置 textView.text 的场景（如 PageSlotManager.moveSlot）。
     *
     * @param textViewText 设置给隐藏 textView 的文本（可含透明 ImageSpan）
     * @param justifiedText 设置给可见 justifiedView 的文本（应含真实 ImageSpan），null 时回退到 textViewText
     */
    fun syncText(
        textViewText: CharSequence?,
        justifiedText: Spannable? = null,
        justifyLastLine: Boolean = false,
        chapterStartOffset: Int = 0,
        verticalGeometry: VerticalPageGeometry? = null
    ) {
        appliedReaderSelection = null
        this.chapterStartOffset = chapterStartOffset
        this.justifyLastLine = justifyLastLine
        this.verticalGeometry = verticalGeometry
        (textView as? RoundedHighlightTextView)?.readerForceLastLineJustification = justifyLastLine
        resetPageVerticalPosition()
        justifiedView.justifyLastLine = justifyLastLine
        // 🔥 先设置 justifiedView（只 invalidate，不触发父布局），再设置 textView（可能触发父布局）
        // 确保 textView 触发的 layout pass 中，justifiedView 已有正确内容供 onSizeChanged → rebuildLayout 使用
        justifiedView.text = justifiedText
            ?: (textViewText as? Spannable ?: textViewText?.let { SpannableStringBuilder(it) })
        configureTextBreaking(textViewText ?: "")
        textView.text = textViewText
        textView.scrollTo(0, 0)
        // 如果传入了 justifiedText，同步更新 originalSpannable
        if (justifiedText != null) {
            this.originalSpannable = justifiedText
        }
        val syncedSpannable = justifiedText ?: (textView.text as? Spannable)
        if (syncedSpannable != null) {
            updateCoverPage(syncedSpannable)
        } else {
            clearCoverPage()
        }
        // Slot rotation replaces TextView's internal Editable. Re-register the selection
        // watcher on that new instance or selections stop producing menus after a page turn.
        (textView.text as? Spannable)?.let {
            verticalTextView.setPage(it, verticalGeometry, chapterStartOffset)
            onTextSet?.invoke(it)
        }
        invalidateRenderers()
    }

    /**
     * Saved highlights are drawn by the child renderers, not by this container.
     * Slot rotation can otherwise leave a child's hardware display list stale
     * until the next touch event invalidates it.
     */
    private fun invalidateRenderers() {
        // Slot rotation happens at the terminal animation frame. Rebuild the
        // fixed-size child layouts synchronously so that the first idle frame
        // already contains the new highlight spans instead of an old display list.
        if (width > 0 && height > 0) {
            val widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
            val heightSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            // The cover starts GONE while the opening chapter loads, so it
            // may never have been measured by the empty page's layout pass.
            // Size it now as well, before drawing the first loaded frame.
            listOf(coverImageView, textView, justifiedView, verticalTextView).forEach { child ->
                child.forceLayout()
                child.measure(widthSpec, heightSpec)
                child.layout(0, 0, width, height)
            }
        } else {
            coverImageView.requestLayout()
            textView.requestLayout()
            justifiedView.requestLayout()
            verticalTextView.requestLayout()
            requestLayout()
        }
        coverImageView.invalidate()
        textView.invalidate()
        justifiedView.invalidate()
        verticalTextView.invalidate()
        invalidate()
        postInvalidateOnAnimation()
    }

    fun getVerticalSelectionBounds(): Pair<VerticalRect, VerticalRect>? =
        verticalTextView.selectionScreenBounds()

    fun isVerticalSelectionHandleDragActive(): Boolean =
        writingMode.isVertical && verticalTextView.isSelectionHandleDragActive()

    /** Whether the horizontal TextView owns an in-progress custom handle drag. */
    fun isReaderSelectionHandleDragActive(): Boolean =
        !writingMode.isVertical &&
            (textView as? RoundedHighlightTextView)?.isReaderSelectionHandleDragActive() == true
}
