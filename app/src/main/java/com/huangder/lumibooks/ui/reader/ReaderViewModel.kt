package com.huangder.lumibooks.ui.reader

import com.huangder.lumibooks.replacement.BookReplacementRules
import com.huangder.lumibooks.replacement.ReplacementPreview
import com.huangder.lumibooks.replacement.ReplacementProgram
import com.huangder.lumibooks.replacement.ReplacementResult
import com.huangder.lumibooks.replacement.ReplacementRule
import com.huangder.lumibooks.util.epub.BookTextSearch
import com.huangder.lumibooks.util.epub.EpubRenderSession
import com.huangder.lumibooks.util.epub.MobiRenderSession
import com.huangder.lumibooks.util.parser.EpubParser
import com.huangder.lumibooks.util.parser.KindleParser

import com.huangder.lumibooks.reading.ReadingActivityTracker
import com.huangder.lumibooks.util.parser.MarkdownParser

import com.huangder.lumibooks.domain.model.LongPressSelectionRange
import com.huangder.lumibooks.domain.model.SelectionMenuSettings
import com.huangder.lumibooks.util.epub.EpubComicIndex
import com.huangder.lumibooks.util.epub.EpubComicPosition
import com.huangder.lumibooks.util.epub.EpubComicArchive
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.graphics.Typeface
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.palette.graphics.Palette
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.ReaderFirstOpenHintPolicy
import com.huangder.lumibooks.data.local.ReaderPreferencesSnapshot
import com.huangder.lumibooks.domain.model.AnnotationEditPlan
import com.huangder.lumibooks.domain.model.AnnotationNoteEditPlanner
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.Bookmark
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.domain.model.HighlightRule
import com.huangder.lumibooks.domain.model.RuleStyle
import com.huangder.lumibooks.domain.model.ReaderBackgroundPreset
import com.huangder.lumibooks.domain.model.ReaderBackgroundType
import com.huangder.lumibooks.domain.model.ReaderCornerContent
import com.huangder.lumibooks.domain.model.ReaderCornerMargins
import com.huangder.lumibooks.domain.model.ReaderEdgeTapMode
import com.huangder.lumibooks.domain.model.ReaderLayoutTarget
import com.huangder.lumibooks.domain.model.ReaderPageCorner
import com.huangder.lumibooks.domain.model.ReaderPageAnimationSettings
import com.huangder.lumibooks.domain.model.ReaderPageTransition
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.ReaderVolumeKeyAction
import com.huangder.lumibooks.domain.model.CatalogProgressScope
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.domain.model.ReaderThemeSettings
import com.huangder.lumibooks.domain.model.ReaderThemeSuite
import com.huangder.lumibooks.domain.model.ReaderThemeSuites
import com.huangder.lumibooks.domain.model.withoutReaderBackground
import com.huangder.lumibooks.domain.model.PdfPageMode
import com.huangder.lumibooks.domain.model.normalizeReaderThemeSuiteName
import com.huangder.lumibooks.domain.model.readerThemeSuiteNameCodePointCount
import com.huangder.lumibooks.domain.model.defaultReaderCornerContent
import com.huangder.lumibooks.util.diagnostics.DiagnosticLevel
import com.huangder.lumibooks.util.diagnostics.DiagnosticLoggerRegistry
import com.huangder.lumibooks.domain.repository.BookRepository
import com.huangder.lumibooks.domain.repository.ReadingRepository
import com.huangder.lumibooks.domain.repository.HighlightRuleRepository
import com.huangder.lumibooks.highlight.HighlightRuleCodec
import com.huangder.lumibooks.highlight.HighlightRuleMatcher
import com.huangder.lumibooks.highlight.HighlightRuleImportPlanner
import com.huangder.lumibooks.highlight.HighlightRuleMaterializer
import com.huangder.lumibooks.highlight.HighlightRuleScanManager
import com.huangder.lumibooks.highlight.HighlightRuleScanState
import com.huangder.lumibooks.highlight.RuleStyleJson
import com.huangder.lumibooks.pdfconversion.PdfConversionManager
import com.huangder.lumibooks.pdfconversion.PdfConversionContract
import com.huangder.lumibooks.pdfconversion.PdfConversionEngine
import com.huangder.lumibooks.mineru.MineruApiException
import com.huangder.lumibooks.mineru.MineruConfig
import com.huangder.lumibooks.pdfconversion.PdfTextExtractor
import com.huangder.lumibooks.mineru.MineruManualImportManager
import com.huangder.lumibooks.mineru.MineruMode
import com.huangder.lumibooks.mineru.MineruTokenStore
import com.huangder.lumibooks.pdfconversion.PdfConversionState
import com.huangder.lumibooks.util.DownloadedFonts
import com.huangder.lumibooks.util.BookFileAccess
import com.huangder.lumibooks.util.FileUtils
import com.huangder.lumibooks.util.ReaderBackgroundImageProcessor
import com.huangder.lumibooks.util.ReaderFontFileFormat
import com.huangder.lumibooks.util.TimeUtils
import com.huangder.lumibooks.util.cache.ReaderCacheStore
import com.huangder.lumibooks.util.performance.ReaderOpenPerformance
import com.huangder.lumibooks.util.performance.ReaderOpenStage
import com.huangder.lumibooks.util.parser.BookParser
import com.huangder.lumibooks.util.parser.epubParserOrNull
import com.huangder.lumibooks.util.parser.BookParserFactory
import com.huangder.lumibooks.util.parser.BookLinkTarget
import com.huangder.lumibooks.util.parser.CbzParser
import com.huangder.lumibooks.util.parser.PdfParser
import com.huangder.lumibooks.util.parser.TxtEncoding
import com.huangder.lumibooks.util.parser.TxtIndexCoordinator
import com.huangder.lumibooks.util.parser.TxtParser
import com.huangder.lumibooks.util.parser.normalizeTxtHeadingLine
import com.huangder.lumibooks.util.parser.TxtIndexState
import com.huangder.lumibooks.util.parser.TxtOpenResult
import com.huangder.lumibooks.util.parser.TxtTocRule
import com.huangder.lumibooks.util.parser.TxtTocRuleDiagnostics
import com.huangder.lumibooks.util.parser.TxtReplaceText
import com.huangder.lumibooks.util.parser.TxtReplaceRange
import com.huangder.lumibooks.util.parser.usableBookAuthor
import com.huangder.lumibooks.util.epub.EpubRenderMode
import com.huangder.lumibooks.util.epub.BookRenderSession
import com.huangder.lumibooks.util.epub.BookRenderSource
import com.huangder.lumibooks.util.epub.EpubLocator
import com.huangder.lumibooks.util.epub.BookSearchSource
import com.huangder.lumibooks.ui.reader.engine.ReaderParagraphFormatter
import com.huangder.lumibooks.ui.reader.engine.toAnnotationStyle
import com.huangder.lumibooks.ui.reader.engine.ReaderRuleTypefaceSpan
import com.huangder.lumibooks.ui.reader.engine.ResolvedReaderTypeface
import com.huangder.lumibooks.ui.reader.engine.applyReaderPunctuationCompression
import com.huangder.lumibooks.ui.reader.engine.formatReaderPunctuation
import com.huangder.lumibooks.domain.model.ReaderPunctuationWidth
import com.huangder.lumibooks.ui.reader.engine.readerFileFont
import com.huangder.lumibooks.ui.reader.engine.readerSerifTypeface
import com.huangder.lumibooks.ui.reader.engine.WaveUnderlineSpan
import com.huangder.lumibooks.R
import com.huangder.lumibooks.service.TtsForegroundService
import com.huangder.lumibooks.tts.TtsController
import com.huangder.lumibooks.tts.TtsListeningPosition
import com.huangder.lumibooks.tts.TtsStartChoice
import com.huangder.lumibooks.tts.TtsReaderResumeChoice
import com.huangder.lumibooks.domain.model.BookPositionSource
import com.huangder.lumibooks.domain.model.BookPositionUse
import com.huangder.lumibooks.tts.TtsStartRequest
import com.huangder.lumibooks.tts.TtsPageSource
import com.huangder.lumibooks.tts.TtsPageContent
import com.huangder.lumibooks.tts.TtsPageTurnRequest
import com.huangder.lumibooks.tts.TtsPageLocation
import com.huangder.lumibooks.tts.TtsPlaybackState
import com.huangder.lumibooks.tts.TtsPauseDuration
import com.huangder.lumibooks.tts.TtsHighlightStyle
import com.huangder.lumibooks.tts.TtsProsodyMode
import com.huangder.lumibooks.tts.ExternalTtsException
import com.huangder.lumibooks.tts.SystemTtsException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import java.util.UUID
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.concurrent.atomic.AtomicBoolean
import org.json.JSONObject
import com.huangder.lumibooks.domain.model.bookmarkPositionForCharacterOffset
import kotlin.math.roundToInt

internal fun shouldStyleTxtChapterTitle(firstLine: String, chapterTitle: String): Boolean {
    val normalizedFirstLine = normalizeTxtHeadingLine(firstLine)
    val normalizedChapterTitle = normalizeTxtHeadingLine(chapterTitle)
    return normalizedFirstLine.isNotEmpty() &&
        normalizedFirstLine.length <= 80 &&
        normalizedFirstLine == normalizedChapterTitle
}

internal fun annotationSnapshotStyleForRendering(note: Note, style: RuleStyle): RuleStyle =
    if (note.type == "underline" && !note.isGeneratedByHighlightRule) {
        // Manual underline snapshots also predate an explicit highlight mode.
        // Their default filled mode must not turn a line-style edit into a highlight.
        style.copy(textColor = null, highlightMode = HighlightRule.HIGHLIGHT_NONE)
    } else {
        style
    }

/** Keeps TXT chapter headings a few steps above the configured body size. */
internal fun txtChapterTitleFontSize(bodyFontSize: Float): Int {
    val normalizedBodyFontSize = bodyFontSize.takeIf(Float::isFinite)?.coerceAtLeast(1f) ?: 1f
    return (normalizedBodyFontSize + 6f).roundToInt().coerceAtLeast(1)
}

internal fun mapReaderTxtOffsetToSource(
    sourceText: CharSequence,
    readerText: CharSequence,
    readerOffset: Int
): Int {
    if (sourceText.isEmpty() || readerText.isEmpty()) return 0
    var target = readerOffset.coerceIn(0, readerText.length)
    while (target < readerText.length && readerText[target].isWhitespace()) target++
    if (target >= readerText.length) return sourceText.length

    var targetNonWhitespaceOrdinal = 0
    for (index in 0 until target) {
        if (!readerText[index].isWhitespace()) targetNonWhitespaceOrdinal++
    }

    var sourceNonWhitespaceOrdinal = 0
    var lastContentOffset = 0
    sourceText.forEachIndexed { index, character ->
        if (!character.isWhitespace()) {
            lastContentOffset = index
            if (sourceNonWhitespaceOrdinal == targetNonWhitespaceOrdinal) return index
            sourceNonWhitespaceOrdinal++
        }
    }
    return lastContentOffset.coerceIn(0, sourceText.length)
}

internal data class TxtSourceRange(
    val start: Int,
    val endExclusive: Int
)

/**
 * Maps a non-empty reader selection back to its range in the original TXT chapter.
 *
 * Reader paragraph formatting can remove leading indentation and insert visual blank
 * lines. Mapping both bounds with [mapReaderTxtOffsetToSource] would make an end bound
 * at a visual newline consume the next paragraph, so the end is based on the final
 * selected non-whitespace character instead.
 */
internal fun mapReaderTxtRangeToSource(
    sourceText: CharSequence,
    readerText: CharSequence,
    readerStart: Int,
    readerEndExclusive: Int
): TxtSourceRange? {
    if (sourceText.isEmpty() || readerText.isEmpty()) return null
    val start = readerStart.coerceIn(0, readerText.length)
    val endExclusive = readerEndExclusive.coerceIn(start, readerText.length)
    if (start >= endExclusive) return null

    val firstContent = (start until endExclusive).firstOrNull { !readerText[it].isWhitespace() }
        ?: return null
    val lastContent = (endExclusive - 1 downTo start)
        .firstOrNull { !readerText[it].isWhitespace() }
        ?: return null

    fun sourceOffsetForContentOrdinal(contentOrdinal: Int): Int? {
        var ordinal = 0
        sourceText.forEachIndexed { index, character ->
            if (!character.isWhitespace()) {
                if (ordinal == contentOrdinal) return index
                ordinal++
            }
        }
        return null
    }

    fun contentOrdinalAt(readerIndex: Int): Int {
        var ordinal = 0
        for (index in 0 until readerIndex) {
            if (!readerText[index].isWhitespace()) ordinal++
        }
        return ordinal
    }

    val sourceStart = sourceOffsetForContentOrdinal(contentOrdinalAt(firstContent)) ?: return null
    val sourceLast = sourceOffsetForContentOrdinal(contentOrdinalAt(lastContent)) ?: return null
    return TxtSourceRange(sourceStart, sourceLast + 1)
}

data class ReaderUiState(
    val book: Book? = null,
    val markdownSourceUpdated: Boolean = false,
    val markdownSourceMessage: String? = null,
    val currentTocAnchor: String? = null,
    val chapterCount: Int = 0,
    val excludeLeadingCoverFromProgress: Boolean = false,
    val chapterTitles: List<String> = emptyList(),
    val tocEntries: List<com.huangder.lumibooks.util.parser.TocEntry> = emptyList(),
    /** CBZ 漫画的"话"分组（按子目录划分）；其他格式为空。 */
    val comicChapterEntries: List<com.huangder.lumibooks.util.parser.TocEntry> = emptyList(),
    val currentChapterIndex: Int = 0,
    val currentPageIndex: Int = 0,
    val totalPages: Int = 0,
    val chapterHtml: String = "",
    val isMenuVisible: Boolean = false,
    val isLoading: Boolean = true,
    val pageReady: Boolean = false,
    val isEpubChapterHandoffInProgress: Boolean = false,
    val pendingPageFraction: Float = 0f,
    val pendingPageFractionSemantics: ReaderPageFractionSemantics = ReaderPageFractionSemantics.START,
    val pendingReaderPosition: ReaderPositionLocator? = null,
    val preparingSavedReaderPosition: Boolean = false,
    val fontSize: Float = 16f,
    val lineHeight: Float = 1.5f,
    val letterSpacing: Float = 0f,
    val textAlignment: ReaderTextAlignment = ReaderTextAlignment.NATURAL,
    val fontType: String = "system",
    val marginLeftDp: Float = 38f,
    val marginRightDp: Float = 38f,
    val marginTopDp: Float = 64f,
    val marginBottomDp: Float = 64f,
    val readerTheme: String = "day",
    /** 亮度 0f~1f，-1f 跟随系统 */
    val brightness: Float = -1f,
    /** 自定义导入字体文件路径（当前选中的字体） */
    val customFontPath: String? = null,
    /** 所有已导入的自定义字体列表 */
    val customFonts: List<com.huangder.lumibooks.domain.model.CustomFontPreset> = emptyList(),
    /** 正在下载的远程字体 key（非空时字体按钮显示下载中） */
    val fontDownloadKey: String? = null,
    /** 上次远程字体下载失败（按钮显示失败文案，点击重试） */
    val fontDownloadFailed: Boolean = false,
    val readerBackgroundSelection: String = "day",
    val readerBackgroundColorSelection: String = "day",
    val readerBackgroundImageOpacity: Float = 1f,
    val readerBackgroundImageBlurDp: Float = 0f,
    val customReaderBackgrounds: List<ReaderBackgroundPreset> = emptyList(),
    val preserveEpubBackground: Boolean = true,
    /** 书籍原排版下整页图片按屏幕比例裁切铺满（默认等比留白）。 */
    val pageImageCrop: Boolean = false,
    val readerTextColor: Int? = null,
    val readerThemeSuites: List<ReaderThemeSuite> = ReaderThemeSuites.defaults(),
    val activeReaderThemeSuiteId: String = ReaderThemeSuites.DAY_ID,
    val globalActiveReaderThemeSuiteId: String = ReaderThemeSuites.DAY_ID,
    /**
     * 两套排版各自的活动套装配额（阅读器排版 / 书籍原排版，后者默认「原排版」）；
     * [activeReaderThemeSuiteId] 始终是"当前模式正在用"的那一个，便于 UI 与既有逻辑直接读取。
     */
    val activeReaderLayoutThemeSuiteId: String = ReaderThemeSuites.DAY_ID,
    val activeBookLayoutThemeSuiteId: String = ReaderThemeSuites.PUBLISHER_ID,
    val globalActiveBookLayoutThemeSuiteId: String = ReaderThemeSuites.PUBLISHER_ID,
    val readerThemeSuiteBookScoped: Boolean = false,
    val readerButtonContrastEnabled: Boolean = false,
    val error: String? = null,
    /** 全局页码（跨所有章节），新引擎用 */
    val globalPageIndex: Int = 0,
    /** 是否使用新 Canvas 引擎 */
    val useNewEngine: Boolean = true,
    /** 是否使用优化排版（per-book） */
    val optimizeLayout: Boolean = true,
    /** 是否加载 EPUB 自带 CSS 样式（per-book） */
    val useEpubCss: Boolean = false,
    val renderMode: EpubRenderMode = EpubRenderMode.READER_LAYOUT,
    val markdownPaginationReady: Boolean = false,
    val showEpubLayoutHint: Boolean = false,
    val showMobiLayoutHint: Boolean = false,
    val txtEncoding: TxtEncoding = TxtEncoding.AUTO,
    val txtTocRuleId: String = "auto",
    val txtTocRuleName: String? = null,
    val txtTocCustomRules: List<TxtTocRule> = emptyList(),
    val txtTocThirdPartyRules: List<TxtTocRule> = emptyList(),
    val txtTocDiagnostics: List<TxtTocRuleDiagnostics> = emptyList(),
    val isTxtTocChanging: Boolean = false,
    val txtActiveCharsetName: String = "UTF-8",
    val txtIndexState: TxtIndexState = TxtIndexState.COMPLETE,
    val txtIndexProgress: Float? = null,
    val showTxtEncodingHint: Boolean = false,
    val isTxtEncodingChanging: Boolean = false,
    val epubLocatorJson: String? = null,
    /** 简繁转换模式："original" | "simplified" | "traditional" */
    val chineseMode: String = "original",
    /** 翻页效果："slide" | "scroll" | "fade" */
    val preferredPageTransition: String = "slide",
    val pageAnimationSettings: ReaderPageAnimationSettings = ReaderPageAnimationSettings(),
    /** 阅读页显示效果："auto" | "day" | "night" */
    val readerDisplayMode: String = "auto",
    /** Theme editor bucket. This is independent from the currently rendered system mode. */
    val themeEditingDark: Boolean = false,
    /** 段间距（dp），默认 8 */
    val paragraphSpacing: Float = 2f,
    /** 首行缩进字符数，默认 2 */
    val firstLineIndent: Float = 2f,
    /** PDF 阅读模式："vertical" | "vertical_paging" | "horizontal" */
    val pdfPageMode: String = "vertical",
    /** CBZ 漫画翻页方向："ltr" | "rtl"，仅影响横向翻页。 */
    val cbzReadingDirection: String = "ltr",
    val showReaderChapterProgress: Boolean = true,
    val showReaderPageNumber: Boolean = true,
    val showReaderBattery: Boolean = true,
    val volumeKeyUpAction: ReaderVolumeKeyAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
    val volumeKeyDownAction: ReaderVolumeKeyAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
    val bookmarkRemarkPromptEnabled: Boolean = true,
    val bionicReadingEnabled: Boolean = false,
    val punctuationWidth: ReaderPunctuationWidth = ReaderPunctuationWidth.DEFAULT,
    val pageBottomAligned: Boolean = false,
    val comicModeEnabled: Boolean = false,
    val epubComicReader: Boolean = false,
    val epubComicIndex: EpubComicIndex? = null,
    val epubComicPosition: EpubComicPosition? = null,
    val epubComicPreparing: Boolean = false,
    val epubComicConfirmation: Boolean = false,
    val epubComicError: String? = null,
    val lineGuideEnabled: Boolean = false,
    val lineGuideDimLevel: Int = 2,
    val foreignLanguageMode: Boolean = false,
    val autoReadingSpeed: Float = 1f,
    val autoReadingActive: Boolean = false,
    val imageBrightness: Float = 0f,
    val imageContrast: Float = 1f,
    val imageSharpen: Float = 0f,
    val rasterHorizontalCropEnabled: Boolean = false,
    val rasterManualCropEnabled: Boolean = false,
    val rasterManualCrop: RasterManualCrop = RasterManualCrop(),
    /** 正文字重（PR #19 #24）：>=600 视为加粗 */
    val bodyFontWeight: Float = 400f,
    val eInkModeEnabled: Boolean = false,
    val twoPageSpreadEnabled: Boolean = true,
    /** PDF / CBZ 栅格页面解码清晰度："normal" | "high" | "native" */
    val pageRenderMode: String = "normal",
    /** PDF / CBZ 是否按书锁定缩放比例。 */
    val rasterZoomLocked: Boolean = false,
    val rasterZoomScale: Float = 1f,
    /** 双页对开模式当前跨页的右半页（无右页时为 null） */
    val rightPageIndex: Int? = null,
    /** 右半页所属章节；跨章对开时与 currentChapterIndex 不同。 */
    val rightChapterIndex: Int? = null,
    /** 右半页所属章节的总页数。 */
    val rightChapterTotalPages: Int? = null,
    val screenSleepTimeoutSeconds: Int = DataStoreManager.DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS,
    val readerEdgeTapMode: ReaderEdgeTapMode = ReaderEdgeTapMode.LEFT_PREVIOUS_RIGHT_NEXT,
    val preferredReaderWritingMode: ReaderWritingMode = ReaderWritingMode.HORIZONTAL,
    val readerTopLeftContent: ReaderCornerContent = defaultReaderCornerContent(ReaderPageCorner.TOP_LEFT),
    val readerTopRightContent: ReaderCornerContent = defaultReaderCornerContent(ReaderPageCorner.TOP_RIGHT),
    val readerBottomLeftContent: ReaderCornerContent = defaultReaderCornerContent(ReaderPageCorner.BOTTOM_LEFT),
    val readerBottomRightContent: ReaderCornerContent = defaultReaderCornerContent(ReaderPageCorner.BOTTOM_RIGHT),
    /** 四角信息区（页眉/页脚）边距；空字段表示跟随正文 / 沿用旧版默认位置。 */
    val readerCornerMargins: ReaderCornerMargins = ReaderCornerMargins(),
    /** 当前套装的笔记高亮/划线几何参数。 */
    val annotationStyle: com.huangder.lumibooks.ui.reader.engine.ReaderAnnotationStyle =
        com.huangder.lumibooks.ui.reader.engine.ReaderAnnotationStyle.DEFAULT,
    val contentRevision: Long = 0L,
    val txtEditRevision: Long = 0L,
    val replacementRevision: Long = 0L,
    val selectionMenuItems: SelectionMenuSettings = SelectionMenuSettings(),
    val readerControlSettings: com.huangder.lumibooks.domain.model.ReaderControlSettings =
        com.huangder.lumibooks.domain.model.ReaderControlSettings(),
    val longPressSelectionRange: LongPressSelectionRange = LongPressSelectionRange.DEFAULT
) {
    val pageTransition: String
        get() = ReaderPageTransition.effectiveKey(
            if (autoReadingActive && !eInkModeEnabled) ReaderPageTransition.CONTINUOUS.key
            else preferredPageTransition,
            eInkModeEnabled
        )

    val readerWritingMode: ReaderWritingMode
        get() = if (autoReadingActive && !eInkModeEnabled) ReaderWritingMode.HORIZONTAL
            else preferredReaderWritingMode
}

data class ReaderThemeImportReport(
    val importedCount: Int,
    val missingBackgroundImages: List<String> = emptyList()
)

data class ReaderTtsState(
    val playbackState: TtsPlaybackState = TtsPlaybackState.IDLE,
    val speechRate: Float = 1f,
    val pauseDuration: TtsPauseDuration = TtsPauseDuration.STANDARD,
    val speechRateMode: TtsProsodyMode = TtsProsodyMode.FOLLOW_ENGINE,
    val pitch: Float = 1f,
    val pitchMode: TtsProsodyMode = TtsProsodyMode.FOLLOW_ENGINE,
    val usesAndroidTts: Boolean = true,
    val activeBookId: String? = null,
    val errorMessage: String? = null,
    val sleepTimerRemainingMs: Long? = null,
    val sleepTimerDurationMs: Long? = null,
    val autoPageTurn: Boolean = true
)

data class HighlightRuleImportResult(
    val imported: Int,
    val skipped: Int,
    val renamedConflicts: Int
)

data class TtsSentencePosition(
    val chapterIndex: Int,
    val startOffset: Int,
    val endOffset: Int
)

internal fun ReaderUiState.withReaderCornerContent(
    corner: ReaderPageCorner,
    content: ReaderCornerContent
): ReaderUiState {
    var updated = this
    if (content != ReaderCornerContent.NONE) {
        if (corner != ReaderPageCorner.TOP_LEFT && updated.readerTopLeftContent == content) {
            updated = updated.copy(readerTopLeftContent = ReaderCornerContent.NONE)
        }
        if (corner != ReaderPageCorner.TOP_RIGHT && updated.readerTopRightContent == content) {
            updated = updated.copy(readerTopRightContent = ReaderCornerContent.NONE)
        }
        if (corner != ReaderPageCorner.BOTTOM_LEFT && updated.readerBottomLeftContent == content) {
            updated = updated.copy(readerBottomLeftContent = ReaderCornerContent.NONE)
        }
        if (corner != ReaderPageCorner.BOTTOM_RIGHT && updated.readerBottomRightContent == content) {
            updated = updated.copy(readerBottomRightContent = ReaderCornerContent.NONE)
        }
    }
    return when (corner) {
        ReaderPageCorner.TOP_LEFT -> updated.copy(readerTopLeftContent = content)
        ReaderPageCorner.TOP_RIGHT -> updated.copy(readerTopRightContent = content)
        ReaderPageCorner.BOTTOM_LEFT -> updated.copy(readerBottomLeftContent = content)
        ReaderPageCorner.BOTTOM_RIGHT -> updated.copy(readerBottomRightContent = content)
    }
}

/**
 * TXT can finish loading the chapter while the viewport is still restoring its
 * position. The opening transition separately waits for that restore to finish.
 */
internal fun shouldReleasePagedReaderOnFirstPage(
    isTxtBook: Boolean,
    isContinuous: Boolean,
    chapterTotalPages: Int,
    hasPendingReaderPosition: Boolean,
    reachedPendingPosition: Boolean
): Boolean {
    if (isContinuous || chapterTotalPages <= 0) return false
    return !hasPendingReaderPosition || reachedPendingPosition || isTxtBook
}

/**
 * Large TXT files can use byte-sized virtual chapters only when there is no saved semantic
 * position to restore. Virtual chapter indexes are not stable enough to persist as a locator.
 */
internal fun shouldUseFastTxtOpen(
    fileSizeBytes: Long,
    largeFileThresholdBytes: Long,
    hasPersistedReaderPosition: Boolean,
    readingProgress: Float
): Boolean = fileSizeBytes >= largeFileThresholdBytes &&
    !hasPersistedReaderPosition &&
    readingProgress <= 0f

/** TXT virtual chapters are safe to persist only when the locator also carries a byte anchor. */
internal fun shouldPersistReaderLocator(
    formatName: String?,
    txtIndexState: TxtIndexState,
    sourceByteOffset: Long?
): Boolean = formatName != "TXT" ||
    txtIndexState == TxtIndexState.COMPLETE ||
    sourceByteOffset != null

internal fun txtChapterFractionForByte(
    chapterRange: Pair<Long, Long>?,
    sourceByteOffset: Long,
    fallback: Float = 0f
): Float {
    val (start, end) = chapterRange ?: return fallback.coerceIn(0f, 0.9999f)
    val length = end - start
    if (length <= 0L) return fallback.coerceIn(0f, 0.9999f)
    return ((sourceByteOffset.coerceIn(start, end) - start).toDouble() / length.toDouble())
        .toFloat()
        .coerceIn(0f, 0.9999f)
}

internal fun continuousTtsPageFraction(pageIndex: Int, totalPages: Int): Float? {
    if (totalPages <= 0 || pageIndex !in 0 until totalPages) return null
    return ((pageIndex + 0.5f) / totalPages.toFloat()).coerceIn(0f, 0.9999f)
}

/**
 * 连续滚动模式下的听书起点：用章节内滚动比例估算章节字符偏移。
 * 该屏幕不经过分页引擎，页数索引不可用，只能按文本长度近似。
 */
internal fun continuousStartCharacterOffset(chapterFraction: Float, chapterLength: Int): Int? {
    if (chapterLength <= 0) return null
    return (chapterFraction.coerceIn(0f, 0.9999f) * chapterLength)
        .toInt()
        .coerceIn(0, chapterLength - 1)
}

internal fun shouldRecoverReaderAfterCacheClear(
    observedGeneration: Long,
    currentGeneration: Long,
    hasLoadedBook: Boolean,
    recoveryRunning: Boolean
): Boolean = hasLoadedBook && !recoveryRunning && currentGeneration != observedGeneration

internal data class ContinuousChapterPreview(val text: CharSequence, val isComplete: Boolean)

internal data class ReaderCacheRecoveryPosition(
    val readingProgress: Float,
    val locatorJson: String?
)

@HiltViewModel
class ReaderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val bookRepository: BookRepository,
    private val readingRepository: ReadingRepository,
    private val dataStoreManager: DataStoreManager,
    private val ttsController: TtsController,
    private val activityTracker: ReadingActivityTracker,
    private val pdfConversionManager: PdfConversionManager,
    private val pdfTextExtractor: PdfTextExtractor,
    private val mineruManualImportManager: MineruManualImportManager,
    private val mineruTokenStore: MineruTokenStore,
    private val webdavSyncManager: com.huangder.lumibooks.data.sync.WebdavSyncManager,
    private val webdavAutoSyncScheduler: com.huangder.lumibooks.data.sync.WebdavAutoSyncScheduler,
    private val fontDownloadManager: com.huangder.lumibooks.util.FontDownloadManager,
    private val highlightRuleRepository: HighlightRuleRepository,
    private val highlightRuleMaterializer: HighlightRuleMaterializer,
    private val highlightRuleScanManager: HighlightRuleScanManager,
    private val markdownUpdateManager: com.huangder.lumibooks.util.markdown.MarkdownUpdateManager,
    private val openingSnapshotStore: ReaderOpeningSnapshotStore
) : ViewModel() {

    private companion object {
        const val CONTINUOUS_PROGRESS_SCALE = 10_000
        const val PROGRESS_SAVE_DEBOUNCE_MS = 250L
        const val MAX_THEME_ASSET_BYTES = 32 * 1024 * 1024
    }

    private val bookId: String = savedStateHandle.get<String>("bookId") ?: ""
    // Sync must not swap this book's file for an edited cloud copy while it is open.
    init { com.huangder.lumibooks.data.sync.WebdavOpenBooks.setOpen(bookId, true) }
    private var openWorkGate = ReaderOpenWorkGate()
    private var openBackgroundJob = SupervisorJob(viewModelScope.coroutineContext[Job])
    private var openBackgroundScope = CoroutineScope(viewModelScope.coroutineContext + openBackgroundJob)
    private val preloadJobs = mutableMapOf<Int, Job>()

    private data class TxtFormattingKey(
        val chapterIndex: Int,
        val contentWidthPx: Int?,
        val fontSize: Float,
        val firstLineIndent: Float,
        val paragraphSpacing: Float,
        val chapterTitle: String?,
        val skipFirstParagraphIndent: Boolean
    )

    /** Bounded cache for the expensive TXT paragraph scan and span construction. */
    private val txtFormattingCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<TxtFormattingKey, CharSequence>(6, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<TxtFormattingKey, CharSequence>?): Boolean =
                size > 4
        }
    )

    internal fun resumeOpenDeferredWork() {
        if (openBackgroundJob.isActive) return
        openWorkGate = ReaderOpenWorkGate()
        openBackgroundJob = SupervisorJob(viewModelScope.coroutineContext[Job])
        openBackgroundScope = CoroutineScope(viewModelScope.coroutineContext + openBackgroundJob)
        preloadJobs.clear()
    }

    internal fun onOpenTransitionComplete() { openWorkGate.complete() }

    internal fun cancelOpenDeferredWork() {
        openWorkGate.cancel()
        openBackgroundJob.cancel()
        largeTxtIndexJob?.cancel()
    }

    private fun scheduleHighlightScan() {
        openWorkGate.schedule("highlight-scan") {
            if (highlightSettings.value.materializeNotes) highlightRuleScanManager.enqueue(bookId)
        }
    }

    /**
     * PageLayoutEngine 由 ViewModel 持有，跨 ReadView 实例存活。
     * ReadView 退出后 layoutCache 保留，重新进入时直接命中缓存，消除首屏等待。
     */
    val pageLayoutEngine = com.huangder.lumibooks.ui.reader.engine.PageLayoutEngine()

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    internal val catalogProgressScope = dataStoreManager.catalogProgressScope
        .stateIn(viewModelScope, SharingStarted.Eagerly, CatalogProgressScope.BOOK)

    private val _replacementRules = MutableStateFlow(BookReplacementRules())
    internal val replacementRules = _replacementRules.asStateFlow()
    private val _replacementBookLayoutNotes = MutableStateFlow<List<Note>>(emptyList())
    internal val replacementBookLayoutNotes = _replacementBookLayoutNotes.asStateFlow()
    @Volatile private var replacementProgram = ReplacementProgram.Empty
    private data class CanvasReplacementKey(val program: ReplacementProgram, val chapter: Int, val source: String)
    private val canvasReplacements = android.util.LruCache<CanvasReplacementKey, ReplacementResult>(6)

    private val _ttsState = MutableStateFlow(ReaderTtsState())
    val ttsState: StateFlow<ReaderTtsState> = _ttsState.asStateFlow()
    val ttsAllowConcurrentPlayback = dataStoreManager.ttsAllowConcurrentPlayback
    internal val ttsReaderHighlightStyle = dataStoreManager.ttsReaderHighlightStyle

    val documentState: StateFlow<ReaderDocumentState> = _uiState
        .map(ReaderUiState::toDocumentState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReaderDocumentState())
    val renderSettingsState: StateFlow<ReaderRenderSettingsState> = _uiState
        .map(ReaderUiState::toRenderSettingsState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReaderRenderSettingsState())
    val positionState: StateFlow<ReaderPositionState> = _uiState
        .map(ReaderUiState::toPositionState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReaderPositionState())
    val controlsState: StateFlow<ReaderControlsState> = _uiState
        .map(ReaderUiState::toControlsState)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReaderControlsState())

    private val _ttsSentencePosition = MutableStateFlow<TtsSentencePosition?>(null)
    val ttsSentencePosition: StateFlow<TtsSentencePosition?> = _ttsSentencePosition.asStateFlow()

    private val listeningReaderSession = ListeningReaderSession()
    val listeningResumePrompt = listeningReaderSession.prompt
    val listeningResumeJumpRequest = listeningReaderSession.jumpRequest
    val ttsReaderFollowEnabled = listeningReaderSession.followEnabled
    internal val manualListeningBrowse = listeningReaderSession.manualBrowse
    private val _ttsManualResumeSentence = MutableStateFlow<TtsSentencePosition?>(null)
    internal val ttsManualResumeSentence = _ttsManualResumeSentence.asStateFlow()
    private val ttsStartRequest = TtsStartRequest(viewModelScope, dataStoreManager, bookId)
    val ttsStartPrompt = ttsStartRequest.prompt

    fun requestTtsStart(onStart: (Boolean) -> Unit) {
        if (_uiState.value.isLoading) return
        keepReadingPosition()
        ttsStartRequest.request(_uiState.value.chapterCount, onStart)
    }

    fun chooseTtsStart(choice: TtsStartChoice, remember: Boolean) = ttsStartRequest.choose(choice, remember)

    fun dismissTtsStart() = ttsStartRequest.dismiss()

    fun hideListeningReader() {
        dismissTtsStart()
        listeningReaderSession.hide()
        ttsController.setReaderAttached(bookId, false)
    }

    fun suspendListeningReader() {
        dismissTtsStart()
        if (listeningReaderSession.suspendForBackground(liveListeningSessionId())) {
            ttsController.setReaderAttached(bookId, false)
        }
    }

    private fun liveListeningSessionId(): Long? = ttsController.currentSessionId.takeIf {
        ttsController.activeBookId.value == bookId &&
            ttsController.playbackState.value != TtsPlaybackState.IDLE
    }

    fun isListeningFollowCatchUp(position: TtsListeningPosition): Boolean =
        listeningReaderSession.isFollowCatchUp(position)

    fun isListeningResumeJumpCurrent(position: TtsListeningPosition): Boolean =
        listeningResumeJumpRequest.value == position &&
            listeningReaderSession.isJumpSessionCurrent(liveListeningSessionId())

    internal suspend fun checkListeningResume(readingChapter: Int, readingPage: Int,
        visibleStart: Int? = null, visibleEnd: Int? = null, allowPageFallback: Boolean = true,
        visibleCharacters: List<ReaderVisibleCharacters> = emptyList(),
        visibleChapters: Set<Int> = emptySet()) {
        val state = _uiState.value
        val book = state.book ?: return
        val page by lazy {
            if (book.format.isRasterPageFormat || state.renderMode == EpubRenderMode.BOOK_LAYOUT ||
                state.readerWritingMode.usesContinuousScroll(state.pageTransition, state.eInkModeEnabled)
            ) null else pageLayoutEngine.getPageLayout(readingChapter, readingPage)
        }
        val visible by lazy {
            val left = page
            if (visibleCharacters.isNotEmpty() || left == null) visibleCharacters else buildList {
                add(ReaderVisibleCharacters(readingChapter, left.startCharOffset, left.endCharOffset))
                state.rightPageIndex?.let { right ->
                    val chapter = state.rightChapterIndex ?: readingChapter
                    pageLayoutEngine.getPageLayout(chapter, right)?.let {
                        add(ReaderVisibleCharacters(chapter, it.startCharOffset, it.endCharOffset))
                    }
                }
            }
        }
        fun needsJump(position: TtsListeningPosition?): Boolean =
            shouldOfferListeningResume(position, bookId, state.chapterCount, readingChapter,
                readingPage, visibleStart ?: page?.startCharOffset,
                visibleEnd ?: page?.endCharOffset, allowPageFallback, visible, visibleChapters)

        val liveSession = liveListeningSessionId()
        var liveFollowPosition: TtsListeningPosition? = null
        val returned = listeningReaderSession.returnFromBackground(liveSession) {
            // A background catch-up can be a different position on the same estimated TTS
            // page. Let the renderer place the character anchor before it resumes following.
            val position = liveSession?.takeIf { ttsController.autoPageTurn.value }
                ?.let { ttsController.liveListeningPosition(bookId, it) }
            liveFollowPosition = position
            position?.takeIf(::needsJump)
        }
        when (returned) {
            true -> {
                if (liveSession != null && listeningReaderSession.followEnabled.value) {
                    _ttsManualResumeSentence.value = null
                    ttsController.setReaderAttached(
                        bookId, true, resumeSessionId = liveSession.takeIf { liveFollowPosition == null },
                        resumeFromPage = TtsPageLocation(readingChapter, readingPage)
                    )
                }
                return
            }
            false -> return
            null -> Unit
        }
        val generation = listeningReaderSession.beginCheck() ?: return
        try {
            val savedPosition = dataStoreManager.ttsListeningPosition(bookId).first()
            val choice = dataStoreManager.ttsReaderResumeChoice.first()
            val lastUsedSource = if (choice == TtsReaderResumeChoice.LAST_USED_POSITION) {
                dataStoreManager.bookPositionSource(bookId).first()
            } else null
            if (!listeningReaderSession.isCurrent(generation)) return
            val positionSession = liveListeningSessionId()
            val livePosition = positionSession?.let { ttsController.liveListeningPosition(bookId, it) }
            val position = livePosition ?: savedPosition
            if (needsJump(position)) {
                val readingCharacter = visibleStart
                    ?: visible.firstOrNull { it.chapter == readingChapter }?.start
                    ?: readerLocatorCharacter(state.epubLocatorJson)
                    ?: page?.startCharOffset
                val resumeChoice = effectiveListeningResumeChoice(choice,
                    hasLivePosition = livePosition != null, autoPageTurn = ttsController.autoPageTurn.value)
                if (resumeChoice == null) {
                    listeningReaderSession.offer(position!!)
                } else if (resumeChoice.shouldUseListeningPosition(position!!, readingChapter,
                        readingPage.takeIf { allowPageFallback }, readingCharacter, lastUsedSource)) {
                    listeningReaderSession.requestJump(position, positionSession.takeIf { livePosition != null })
                } else {
                    keepReadingPosition()
                }
            } else {
                enableListeningReaderFollow()
            }
        } finally {
            listeningReaderSession.cancelCheck(generation)
        }
    }

    fun keepReadingPosition() {
        listeningReaderSession.keepReading()
        ttsController.setReaderAttached(bookId, false)
    }

    fun chooseListeningResume(choice: TtsReaderResumeChoice, remember: Boolean) {
        val offeredPosition = listeningResumePrompt.value ?: return
        val positionSession = liveListeningSessionId()
        val livePosition = positionSession?.let { ttsController.liveListeningPosition(bookId, it) }
        val position = livePosition ?: offeredPosition
        if (remember) viewModelScope.launch { dataStoreManager.saveTtsReaderResumeChoice(choice) }
        val state = _uiState.value
        val readingCharacter = nativeComicAnchor?.takeIf { it.chapter == state.currentChapterIndex }?.character
            ?: readerLocatorCharacter(state.epubLocatorJson)
            ?: pageLayoutEngine.getPageLayout(state.currentChapterIndex, state.currentPageIndex)?.startCharOffset
        if (choice.shouldUseListeningPosition(position, state.currentChapterIndex,
                state.currentPageIndex, readingCharacter)) {
            listeningReaderSession.requestJump(position, positionSession.takeIf { livePosition != null })
        } else {
            keepReadingPosition()
        }
    }

    fun completeListeningResumeJump(position: TtsListeningPosition) {
        if (!isListeningResumeJumpCurrent(position)) return
        if (listeningReaderSession.completeJump(position)) {
            _ttsManualResumeSentence.value = null
            ttsController.setReaderAttached(bookId, true)
        }
    }

    fun onListeningReaderPageTurn() {
        onReadingInteraction()
        listeningReaderSession.pageTurn()
        ttsController.setReaderAttached(bookId, false)
    }

    internal fun onListeningReaderBrowseStarted(recordUse: Boolean = true) {
        if (recordUse) onReadingInteraction()
        listeningReaderSession.beginManualBrowse(liveListeningSessionId())
        ttsController.setReaderAttached(bookId, false)
    }

    internal fun onListeningReaderBrowseSettled(canPrompt: Boolean = true) {
        listeningReaderSession.settleManualBrowse(liveListeningSessionId(), canPrompt)
    }

    internal fun dismissManualListeningBrowsePrompt() = listeningReaderSession.dismissManualBrowsePrompt()

    internal fun updateManualListeningBrowse(
        generation: Long, visible: Boolean?, allowPrompt: Boolean, promptWhileBrowsing: Boolean = false
    ) {
        val browse = manualListeningBrowse.value ?: return
        if (browse.generation != generation) return
        if (browse.sessionId != liveListeningSessionId()) {
            listeningReaderSession.clearManualBrowse()
            return
        }
        if (listeningReaderSession.updateManualBrowseVisibility(
                visible, allowPrompt, promptWhileBrowsing, viewModelScope
            )) {
            _ttsManualResumeSentence.value = _ttsSentencePosition.value
            ttsController.setReaderAttached(bookId, true)
        }
    }

    /** A deliberate jump dismisses the opening hint and keeps the audio at its current position. */
    fun onListeningReaderManualNavigation() {
        onReadingInteraction()
        listeningReaderSession.navigate()
        ttsController.setReaderAttached(bookId, false)
    }

    fun onReadingInteraction() {
        val use = BookPositionUse.create(BookPositionSource.READING)
        viewModelScope.launch { dataStoreManager.saveBookPositionUse(bookId, use) }
    }

    fun enableListeningReaderFollow() {
        _ttsManualResumeSentence.value = null
        listeningReaderSession.follow()
        ttsController.setReaderAttached(bookId, true)
    }

    fun setTtsAutoPageTurn(enabled: Boolean) {
        ttsController.setAutoPageTurn(enabled)
    }

    fun saveTtsAllowConcurrentPlayback(allow: Boolean) {
        viewModelScope.launch { dataStoreManager.saveTtsAllowConcurrentPlayback(allow) }
    }

    internal fun saveTtsReaderHighlightStyle(style: TtsHighlightStyle) {
        viewModelScope.launch { dataStoreManager.saveTtsReaderHighlightStyle(style) }
    }

    private val _bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()
    val annotationTags = readingRepository.observeAnnotationTags()

    private val _readerNotes = MutableStateFlow<List<Note>>(emptyList())
    val readerNotes: StateFlow<List<Note>> = _readerNotes.asStateFlow()

    val highlightRules: StateFlow<List<HighlightRule>> = highlightRuleRepository
        .observeRulesForBook(bookId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val highlightSettings = highlightRuleRepository
        .observeSettings(bookId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, com.huangder.lumibooks.domain.model.BookHighlightSettings(bookId))
    val highlightScanState: StateFlow<HighlightRuleScanState> = highlightRuleScanManager
        .observe(bookId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, HighlightRuleScanState.Idle)

    private val _pdfConversionState = MutableStateFlow<PdfConversionState>(PdfConversionState.Idle)
    val pdfConversionState: StateFlow<PdfConversionState> = _pdfConversionState.asStateFlow()
    private val _mineruMode = MutableStateFlow(MineruMode.DISABLED)
    val mineruMode: StateFlow<MineruMode> = _mineruMode.asStateFlow()
    private var manualImportJob: Job? = null
    private var continuousProgressJob: Job? = null
    private var readerNotesJob: Job? = null
    private var processedBackgroundJob: Job? = null
    private val progressWriteMutex = Mutex()
    private var progressWriteVersion = 0L
    private var continuousViewportCharacter: Pair<Int, Int>? = null
    private var autoReadingViewportPosition: ReaderPositionLocator? = null
    private var externalPositionReloading = false
    private var lastExternalPositionReloadToken = 0L
    private var externalPositionReloadJob: Job? = null

    val ttsPageTurnRequests = ttsController.pageTurnRequests
    /** Current page spoken by TTS; the reader UI uses this to offer a one-tap return. */
    val ttsCurrentPage: StateFlow<TtsPageContent?> = ttsController.currentPage

    val readerTtsPosition = dataStoreManager.readerTtsPosition
    val floatingSubtitlesEnabled = dataStoreManager.ttsFloatingWindow
    fun saveReaderTtsPosition(position: com.huangder.lumibooks.tts.ReaderTtsPosition) {
        viewModelScope.launch { dataStoreManager.saveReaderTtsPosition(position) }
    }

    fun isTtsPageTurnRequestActive(request: TtsPageTurnRequest): Boolean =
        ttsController.isPageTurnRequestActive(request)

    fun ttsPageChangeOriginFor(chapterIndex: Int, pageIndex: Int): com.huangder.lumibooks.tts.TtsPageChangeOrigin =
        ttsController.pageChangeOriginFor(bookId, chapterIndex, pageIndex)

    fun acknowledgeTtsPageTurnRequest(request: TtsPageTurnRequest) {
        ttsController.acknowledgePageTurnRequest(request)
    }

    private fun notifyTtsPageVisible(chapterIndex: Int, pageIndex: Int) {
        notifyTtsPageVisible(
            chapterIndex,
            pageIndex,
            ttsController.pageChangeOriginFor(bookId, chapterIndex, pageIndex)
        )
    }

    private fun notifyTtsPageVisible(
        chapterIndex: Int,
        pageIndex: Int,
        origin: com.huangder.lumibooks.tts.TtsPageChangeOrigin
    ) {
        ttsController.onPageVisible(
            bookId = bookId,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            origin = origin
        )
    }

    private var parser: BookParser? = null
    private var activeReaderThemeDark: Boolean = false
    private var largeTxtIndexJob: Job? = null
    @Volatile
    private var largeTxtFastRanges: List<Pair<Long, Long>?> = emptyList()
    private val firstChapterDecodeTraced = AtomicBoolean(false)
    private var renderSession: BookRenderSession? = null
    private val readerCacheStore = ReaderCacheStore.get(context)
    private var nativePageIndexCache: ReaderPageIndexCache? = null
    private var nativePageIndexGeneration: Long? = null
    private var visiblePagedText: Triple<Int, Int, Int>? = null
    private var observedCacheGeneration = readerCacheStore.currentGeneration()
    private var cacheRecoveryJob: Job? = null
    private val bookLoadMutex = Mutex()
    private var isPaused = true

    /** Foreground reader activity is accounted together with background audio. */
    fun onAppBackgrounded() {
        // Detach even when a reader variant does not compose ObserveListeningResume.
        // Background speech must never wait for an off-screen page animation.
        suspendListeningReader()
        flushNativePageIndex()
        activityTracker.setReaderVisible(this, bookId, false)
        if (!isPaused) {
            isPaused = true
            saveProgress()
        }
    }

    /** Restores an external reader's persisted anchor without saving this session's stale page. */
    fun reloadStoredReadingPosition(requestToken: Long) {
        if (requestToken == 0L || requestToken == lastExternalPositionReloadToken) return
        val operationId = "widget-position-reload-$requestToken"
        fun traceReload(event: String, attributes: Map<String, Any?> = emptyMap(), error: Throwable? = null) =
            com.huangder.lumibooks.widget.WidgetDiagnostics.log(event, attributes,
                bookId = bookId, throwable = error, operationId = operationId)
        traceReload("position_reload_requested", mapOf("readerLoaded" to (_uiState.value.book != null)))
        lastExternalPositionReloadToken = requestToken
        // A freshly created reader already loads the latest persisted position.
        if (_uiState.value.book == null) return
        externalPositionReloading = true
        continuousProgressJob?.cancel()
        cacheRecoveryJob?.cancel()
        ++progressWriteVersion
        externalPositionReloadJob?.cancel()
        externalPositionReloadJob = viewModelScope.launch {
            try {
                traceReload("position_reload_started")
                val latest = progressWriteMutex.withLock {
                    bookRepository.getBookById(bookId)
                } ?: run {
                    traceReload("position_reload_missing_book")
                    return@launch
                }
                val preferences = dataStoreManager.readerPreferences(bookId).first()
                loadBook(preferences, latest, isCacheRecovery = true)
                pageLayoutEngine.invalidateAll()
                preloadCache.clear()
                _uiState.value = _uiState.value.copy(contentRevision = _uiState.value.contentRevision + 1)
                traceReload("position_reload_completed", mapOf("hasReaderError" to (_uiState.value.error != null)))
            } catch (error: CancellationException) {
                traceReload("position_reload_cancelled")
                throw error
            } catch (error: Exception) {
                traceReload("position_reload_failed", error = error)
                _uiState.value = _uiState.value.copy(isLoading = false, error = error.message)
            } finally {
                if (requestToken == lastExternalPositionReloadToken) externalPositionReloading = false
            }
        }
    }

    fun onAppForegrounded() {
        isPaused = false
        activityTracker.setReaderVisible(this, bookId, true)
        if (!externalPositionReloading) recoverReaderAfterCacheClearIfNeeded()
    }

    private fun recoverReaderAfterCacheClearIfNeeded() {
        val generation = runCatching { readerCacheStore.currentGeneration() }.getOrNull() ?: return
        if (!shouldRecoverReaderAfterCacheClear(
                observedGeneration = observedCacheGeneration,
                currentGeneration = generation,
                hasLoadedBook = parser != null && _uiState.value.book != null,
                recoveryRunning = cacheRecoveryJob?.isActive == true
            )
        ) return

        cacheRecoveryJob = viewModelScope.launch {
            val stateBeforeRecovery = _uiState.value
            val storedBook = stateBeforeRecovery.book ?: return@launch
            observedCacheGeneration = generation
            try {
                continuousProgressJob?.cancel()
                val recoveryPosition = progressWriteMutex.withLock {
                    progressWriteVersion++
                    captureRecoveryPosition(stateBeforeRecovery)?.also { position ->
                        persistRecoveryPosition(storedBook, position)
                    }
                }
                val latestBook = bookRepository.getBookById(bookId) ?: storedBook
                val recoveryBook = latestBook.copy(
                    readingProgress = recoveryPosition?.readingProgress ?: latestBook.readingProgress,
                    locatorJson = recoveryPosition?.locatorJson ?: latestBook.locatorJson
                )
                val preferences = dataStoreManager.readerPreferences(bookId).first()
                loadBook(preferences, recoveryBook, isCacheRecovery = true)
                if (_uiState.value.error == null) {
                    pageLayoutEngine.invalidateAll()
                    preloadCache.clear()
                    _uiState.value = _uiState.value.copy(
                        contentRevision = _uiState.value.contentRevision + 1
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = error.message
                )
            }
        }
    }

    init {
        // A live background session must not move the restored reader before the user's choice.
        ttsController.onBookOpened(bookId)
        ttsController.setReaderAttached(bookId, false)
        viewModelScope.launch {
            highlightRules.drop(1).collectLatest {
                _uiState.value = _uiState.value.copy(contentRevision = _uiState.value.contentRevision + 1)
                if (highlightSettings.value.materializeNotes) scheduleHighlightScan()
            }
        }
        viewModelScope.launch {
            highlightSettings.drop(1).collectLatest { settings ->
                _uiState.value = _uiState.value.copy(contentRevision = _uiState.value.contentRevision + 1)
                if (settings.materializeNotes) scheduleHighlightScan()
                else highlightRuleScanManager.cancel(bookId)
            }
        }
        viewModelScope.launch {
            coroutineScope {
                val bookDeferred = async {
                    ReaderOpenPerformance.traceStageSuspend(bookId, ReaderOpenStage.BOOK_RECORD) {
                        bookRepository.getBookById(bookId)
                    }
                }
                val preferencesDeferred = async {
                    ReaderOpenPerformance.traceStageSuspend(bookId, ReaderOpenStage.PREFERENCES) {
                        dataStoreManager.ensureReaderMigrations()
                        dataStoreManager.readerPreferences(bookId).first()
                    }
                }
                val initialPreferences = preferencesDeferred.await()
                val openedBook = bookDeferred.await()
                val format = openedBook?.format
                val storedPreferences = if (format == BookFormat.MARKDOWN || format?.isWord == true) {
                    dataStoreManager.initializeBookLayoutMode(
                        bookId, useDefaultRenderMode = format != BookFormat.MARKDOWN
                    )
                    dataStoreManager.readerPreferences(bookId).first()
                } else if (format?.supportsBookLayout == true) {
                    // Remember the opening layout so changing the global default cannot
                    // apply another layout's theme settings to this already-open reader.
                    dataStoreManager.migrateRenderMode(bookId)
                    dataStoreManager.readerPreferences(bookId).first()
                } else initialPreferences
                val preferences = wordReaderPreferences(storedPreferences, format)
                applyReaderPreferences(preferences)
                observeReaderSettings()
                if (format.supportsReplacementRules()) {
                    val stored = dataStoreManager.replacementRules(bookId).first()
                    _replacementRules.value = stored
                    replacementProgram = ReplacementProgram(stored.rules.takeIf { stored.enabled }.orEmpty())
                }
                loadBook(preferences, openedBook)
                if (format.supportsReplacementRules()) {
                    // A rule can be edited in another open book; refresh this reader as well.
                    dataStoreManager.replacementRules(bookId).collect {
                        replacementWrites.withLock {
                            // Re-read under the write lock to avoid applying a queued older snapshot.
                            applyReplacementRules(dataStoreManager.replacementRules(bookId).first())
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            ttsController.playbackState.collectLatest { state ->
                _ttsState.value = _ttsState.value.copy(playbackState = state)
            }
        }
        viewModelScope.launch {
            ttsController.speechRate.collectLatest { rate ->
                _ttsState.value = _ttsState.value.copy(speechRate = rate)
            }
        }
        viewModelScope.launch {
            ttsController.pauseDuration.collectLatest { duration ->
                _ttsState.value = _ttsState.value.copy(pauseDuration = duration)
            }
        }
        viewModelScope.launch {
            ttsController.speechRateMode.collectLatest { mode ->
                _ttsState.value = _ttsState.value.copy(speechRateMode = mode)
            }
        }
        viewModelScope.launch {
            ttsController.pitch.collectLatest { pitch ->
                _ttsState.value = _ttsState.value.copy(pitch = pitch)
            }
        }
        viewModelScope.launch {
            ttsController.pitchMode.collectLatest { mode ->
                _ttsState.value = _ttsState.value.copy(pitchMode = mode)
            }
        }
        viewModelScope.launch {
            ttsController.usesAndroidTts.collectLatest { usesAndroidTts ->
                _ttsState.value = _ttsState.value.copy(usesAndroidTts = usesAndroidTts)
            }
        }
        viewModelScope.launch {
            ttsController.activeBookId.collectLatest { activeBookId ->
                _ttsState.value = _ttsState.value.copy(activeBookId = activeBookId)
            }
        }
        viewModelScope.launch {
            ttsController.errors.collectLatest { error ->
                _ttsState.value = _ttsState.value.copy(errorMessage = ttsErrorMessage(error))
            }
        }
        viewModelScope.launch {
            ttsController.sleepTimerRemainingMs.collectLatest { remaining ->
                _ttsState.value = _ttsState.value.copy(sleepTimerRemainingMs = remaining)
            }
        }
        viewModelScope.launch {
            ttsController.sleepTimerDurationMs.collectLatest { duration ->
                _ttsState.value = _ttsState.value.copy(sleepTimerDurationMs = duration)
            }
        }
        viewModelScope.launch {
            ttsController.autoPageTurn.collectLatest { enabled ->
                _ttsState.value = _ttsState.value.copy(autoPageTurn = enabled)
            }
        }
        viewModelScope.launch {
            combine(ttsController.listeningFrame, ttsController.readerFrame, ttsController.fullscreenVisible,
                ttsReaderHighlightStyle) { frame, spoken, fullscreen, style ->
                val follow = spoken?.takeIf { style.focus || it.page?.location != frame.page?.location }
                (follow ?: frame).readerHighlightPosition(fullscreen)
            }.collectLatest { position ->
                _ttsSentencePosition.value = position
                if (position != null && position != _ttsManualResumeSentence.value) {
                    _ttsManualResumeSentence.value = null
                }
            }
        }
        viewModelScope.launch {
            pdfConversionManager.observe(bookId).collectLatest { state ->
                _pdfConversionState.value = state
            }
        }
        viewModelScope.launch {
            combine(
                dataStoreManager.mineruMode,
                dataStoreManager.mineruConsentVersion
            ) { mode, consentVersion ->
                mode to consentVersion
            }.collectLatest { (modeKey, consentVersion) ->
                val mode = MineruMode.fromKey(modeKey)
                _mineruMode.value = withContext(Dispatchers.IO) {
                    when {
                        consentVersion < MineruConfig.CONSENT_VERSION -> MineruMode.DISABLED
                        mode == MineruMode.PRECISE && !mineruTokenStore.hasToken() -> MineruMode.DISABLED
                        else -> mode
                    }
                }
            }
        }
    }

    suspend fun findConvertedPdfBookId(): String? {
        return pdfConversionManager.findConvertedBookId(bookId)
    }

    fun startPdfConversion(
        replaceExisting: Boolean,
        engine: PdfConversionEngine = PdfConversionEngine.LOCAL,
        mineruMode: MineruMode = MineruMode.DISABLED
    ) {
        _pdfConversionState.value = PdfConversionState.Running(0, 0, 0)
        pdfConversionManager.enqueue(bookId, replaceExisting, engine, mineruMode.key)
    }

    fun cancelPdfConversion() {
        if (manualImportJob?.isActive == true) {
            manualImportJob?.cancel()
            return
        }
        pdfConversionManager.cancel(bookId)
    }

    fun importManualMineruResult(uri: Uri, replaceExisting: Boolean) {
        if (manualImportJob?.isActive == true) return
        _pdfConversionState.value = PdfConversionState.Running(
            currentPage = 0,
            totalPages = 0,
            progress = 0,
            manualImport = true
        )
        manualImportJob = viewModelScope.launch {
            try {
                val result = mineruManualImportManager.importForPdf(
                    uri = uri,
                    sourceBookId = bookId,
                    replaceExisting = replaceExisting
                )
                _pdfConversionState.value = PdfConversionState.Succeeded(
                    bookId = result.bookId,
                    textPages = result.chapterCount,
                    totalPages = result.chapterCount,
                    manualImport = true
                )
            } catch (_: CancellationException) {
                _pdfConversionState.value = PdfConversionState.Cancelled
            } catch (error: MineruApiException) {
                _pdfConversionState.value = PdfConversionState.Failed(
                    when (error.kind) {
                        MineruApiException.Kind.FILE_LIMIT -> PdfConversionContract.ERROR_MINERU_MANUAL_TOO_LARGE
                        MineruApiException.Kind.INVALID_RESULT -> PdfConversionContract.ERROR_MINERU_MANUAL_FORMAT
                        else -> PdfConversionContract.ERROR_MINERU_MANUAL_IMPORT
                    }
                )
            } catch (_: FileNotFoundException) {
                _pdfConversionState.value = PdfConversionState.Failed(PdfConversionContract.ERROR_FILE_MISSING)
            } catch (_: IOException) {
                _pdfConversionState.value = PdfConversionState.Failed(PdfConversionContract.ERROR_STORAGE)
            } catch (_: Throwable) {
                _pdfConversionState.value = PdfConversionState.Failed(PdfConversionContract.ERROR_MINERU_MANUAL_IMPORT)
            } finally {
                manualImportJob = null
            }
        }
    }

    fun consumePdfConversionResult() {
        pdfConversionManager.dismissResultNotification(bookId)
    }

    private fun observeReaderSettings() {
        viewModelScope.launch {
            dataStoreManager.readerPreferences(bookId)
                .collectLatest { preferences ->
                    applyReaderPreferences(wordReaderPreferences(preferences, _uiState.value.book?.format))
                }
        }
    }

    private val wordWebViewAvailable by lazy {
        androidx.webkit.WebViewCompat.getCurrentWebViewPackage(context) != null
    }

    private fun wordReaderPreferences(preferences: ReaderPreferencesSnapshot, format: BookFormat?): ReaderPreferencesSnapshot =
        if (format?.isWord == true && preferences.renderMode == EpubRenderMode.BOOK_LAYOUT && !wordWebViewAvailable) {
            preferences.copy(renderMode = EpubRenderMode.READER_LAYOUT)
        } else preferences

    private fun applyReaderPreferences(preferences: ReaderPreferencesSnapshot) {
        if (pendingImageAdjustments == preferences.imageAdjustments) pendingImageAdjustments = null
        val imageSettings = pendingImageAdjustments ?: preferences.imageAdjustments
        val suiteState = preferences.readerThemeSuiteState
        val scopedReaderSuiteId = if (preferences.readerThemeSuiteBookScoped) {
            preferences.readerThemeSuiteBookActiveId
                ?.takeIf { id -> suiteState.suites.any { it.id == id } }
                ?: suiteState.activeSuiteId
        } else {
            suiteState.activeSuiteId
        }
        val scopedBookLayoutSuiteId = if (preferences.readerThemeSuiteBookScoped) {
            preferences.readerThemeSuiteBookActiveBookLayoutId
                ?.takeIf { id -> suiteState.suites.any { it.id == id } }
                ?: suiteState.activeBookLayoutSuiteId
        } else {
            suiteState.activeBookLayoutSuiteId
        }
        val layoutTarget = readerLayoutTargetFor(
            format = _uiState.value.book?.format?.name,
            renderMode = preferences.renderMode
        )
        val effectiveSuiteId = ReaderThemeSuites.resolveActiveId(
            suites = suiteState.suites,
            requestedId = when (layoutTarget) {
                ReaderLayoutTarget.READER_LAYOUT -> scopedReaderSuiteId
                ReaderLayoutTarget.BOOK_LAYOUT -> scopedBookLayoutSuiteId
            },
            layout = layoutTarget
        )
        if (preferences.readerThemeSuiteBookScoped) {
            if (preferences.readerThemeSuiteBookActiveId != scopedReaderSuiteId) {
                viewModelScope.launch {
                    dataStoreManager.saveReaderThemeSuiteBookActiveId(
                        bookId,
                        scopedReaderSuiteId,
                        ReaderLayoutTarget.READER_LAYOUT
                    )
                }
            }
            if (preferences.readerThemeSuiteBookActiveBookLayoutId != scopedBookLayoutSuiteId) {
                viewModelScope.launch {
                    dataStoreManager.saveReaderThemeSuiteBookActiveId(
                        bookId,
                        scopedBookLayoutSuiteId,
                        ReaderLayoutTarget.BOOK_LAYOUT
                    )
                }
            }
        }
        val effectiveSuite = suiteState.suites.firstOrNull { it.id == effectiveSuiteId }
        var nextState = _uiState.value.copy(
            fontSize = preferences.fontSize,
            lineHeight = preferences.lineHeight,
            letterSpacing = preferences.letterSpacing,
            textAlignment = preferences.textAlignment,
            fontType = preferences.fontType,
            marginLeftDp = preferences.marginLeft,
            marginRightDp = preferences.marginRight,
            marginTopDp = preferences.marginTop,
            marginBottomDp = preferences.marginBottom,
            readerTheme = preferences.readerTheme,
            brightness = preferences.brightness,
            customFontPath = preferences.customFontPath,
            customFonts = preferences.customFonts,
            readerBackgroundSelection = preferences.readerBackgroundSelection,
            readerBackgroundColorSelection = preferences.readerBackgroundColorSelection,
            readerBackgroundImageOpacity = preferences.readerBackgroundImageOpacity,
            readerBackgroundImageBlurDp = preferences.readerBackgroundImageBlurDp,
            customReaderBackgrounds = preferences.customReaderBackgrounds,
            preserveEpubBackground = preferences.preserveEpubBackground,
            pageImageCrop = preferences.pageImageCrop,
            readerTextColor = preferences.readerTextColor,
            pageAnimationSettings = preferences.pageAnimationSettings,
            preferredPageTransition = preferences.pageTransition,
            readerThemeSuites = suiteState.suites,
            activeReaderThemeSuiteId = effectiveSuiteId,
            activeReaderLayoutThemeSuiteId = scopedReaderSuiteId,
            globalActiveReaderThemeSuiteId = suiteState.activeSuiteId,
            activeBookLayoutThemeSuiteId = scopedBookLayoutSuiteId,
            globalActiveBookLayoutThemeSuiteId = suiteState.activeBookLayoutSuiteId,
            readerThemeSuiteBookScoped = preferences.readerThemeSuiteBookScoped,
            readerButtonContrastEnabled = preferences.readerButtonContrastEnabled,
            pdfPageMode = preferences.pdfPageMode,
            showReaderChapterProgress = preferences.showReaderChapterProgress,
            showReaderPageNumber = preferences.showReaderPageNumber,
            showReaderBattery = preferences.showReaderBattery,
            volumeKeyUpAction = preferences.volumeKeyUpAction,
            volumeKeyDownAction = preferences.volumeKeyDownAction,
            bookmarkRemarkPromptEnabled = preferences.bookmarkRemarkPromptEnabled,
            bionicReadingEnabled = preferences.bionicReadingEnabled,
            punctuationWidth = preferences.punctuationWidth,
            pageBottomAligned = preferences.pageBottomAligned,
            comicModeEnabled = preferences.comicModeEnabled,
            lineGuideEnabled = preferences.lineGuideEnabled,
            lineGuideDimLevel = preferences.lineGuideDimLevel,
            foreignLanguageMode = preferences.foreignLanguageMode,
            autoReadingSpeed = preferences.autoReadingSpeed,
            imageBrightness = imageSettings.brightness,
            imageContrast = imageSettings.contrast,
            imageSharpen = imageSettings.sharpen,
            rasterHorizontalCropEnabled = preferences.rasterHorizontalCropEnabled,
            rasterManualCropEnabled = preferences.rasterManualCropEnabled,
            rasterManualCrop = preferences.rasterManualCrop,
            bodyFontWeight = preferences.bodyFontWeight,
            eInkModeEnabled = preferences.eInkModeEnabled,
            twoPageSpreadEnabled = preferences.twoPageSpreadEnabled,
            pageRenderMode = preferences.pageRenderMode,
            rasterZoomLocked = preferences.rasterZoomLocked,
            rasterZoomScale = preferences.rasterZoomScale,
            screenSleepTimeoutSeconds = preferences.screenSleepTimeoutSeconds,
            readerEdgeTapMode = preferences.readerEdgeTapMode,
            readerTopLeftContent = preferences.readerTopLeftContent,
            readerTopRightContent = preferences.readerTopRightContent,
            readerBottomLeftContent = preferences.readerBottomLeftContent,
            readerBottomRightContent = preferences.readerBottomRightContent,
            readerCornerMargins = preferences.readerCornerMargins,
            readerDisplayMode = preferences.readerDisplayMode,
            paragraphSpacing = preferences.paragraphSpacing,
            firstLineIndent = preferences.firstLineIndent,
            chineseMode = preferences.chineseMode,
            selectionMenuItems = preferences.selectionMenuItems,
            readerControlSettings = preferences.readerControlSettings,
            longPressSelectionRange = preferences.longPressSelectionRange
        )
        if (effectiveSuite != null) {
            nextState = nextState
                .withReaderThemeSettings(effectiveSuite.settingsFor(layoutTarget, nextState.themeEditingDark))
                .copy(
                    readerThemeSuites = suiteState.suites,
                    activeReaderThemeSuiteId = effectiveSuiteId,
                    activeReaderLayoutThemeSuiteId = scopedReaderSuiteId,
                    globalActiveReaderThemeSuiteId = suiteState.activeSuiteId,
                    activeBookLayoutThemeSuiteId = scopedBookLayoutSuiteId,
                    globalActiveBookLayoutThemeSuiteId = suiteState.activeBookLayoutSuiteId,
                    readerThemeSuiteBookScoped = preferences.readerThemeSuiteBookScoped
                )
        }
        _uiState.value = nextState
        val parserThemeSettings = effectiveThemeSettingsForBook(
            preferences = preferences,
            format = nextState.book?.format?.name,
            renderMode = preferences.renderMode,
            dark = activeReaderThemeDark
        )
        syncParserParagraphFormatting(
            paragraphSpacing = parserThemeSettings?.paragraphSpacing ?: nextState.paragraphSpacing,
            firstLineIndent = parserThemeSettings?.firstLineIndent ?: nextState.firstLineIndent,
            spacingEdited = parserThemeSettings?.paragraphSpacingEdited == true
        )
        updateHighlightPalettes(
            preferences.customHighlightPalettes,
            preferences.activeHighlightPaletteId
        )
        hydrateReaderBackgrounds(preferences.customReaderBackgrounds)
    }

    private fun hydrateReaderBackgrounds(presets: List<ReaderBackgroundPreset>) {
        if (presets.none { it.type == ReaderBackgroundType.IMAGE && it.dominantColor == null }) return
        viewModelScope.launch {
            val hydrated = withContext(Dispatchers.IO) {
                presets.map { preset ->
                    if (preset.type == ReaderBackgroundType.IMAGE && preset.dominantColor == null) {
                        File(preset.value).takeIf(File::exists)
                            ?.let { preset.copy(dominantColor = extractDominantColor(it)) }
                            ?: preset
                    } else {
                        preset
                    }
                }
            }
            if (hydrated != presets) {
                presets.zip(hydrated).forEach { (original, sampled) ->
                    if (sampled != original) dataStoreManager.saveProcessedReaderBackground(original, sampled)
                }
            }
        }
    }

    @Suppress("unused")
    private fun loadReaderSettingsLegacy() {
        viewModelScope.launch {
            dataStoreManager.fontSize.collectLatest { size ->
                _uiState.value = _uiState.value.copy(fontSize = size)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerTheme.collectLatest { theme ->
                _uiState.value = _uiState.value.copy(readerTheme = theme)
            }
        }
        viewModelScope.launch {
            dataStoreManager.lineHeight.collectLatest { lh ->
                _uiState.value = _uiState.value.copy(lineHeight = lh)
            }
        }
        viewModelScope.launch {
            dataStoreManager.letterSpacing.collectLatest { ls ->
                _uiState.value = _uiState.value.copy(letterSpacing = ls)
            }
        }
        viewModelScope.launch {
            dataStoreManager.textAlignment.collectLatest { alignment ->
                _uiState.value = _uiState.value.copy(textAlignment = alignment)
            }
        }
        viewModelScope.launch {
            dataStoreManager.fontType.collectLatest { ft ->
                _uiState.value = _uiState.value.copy(fontType = ft)
                // 旧版本已选仿宋的用户升级后无本地字体：后台自动补下（失败则保持系统字体降级）
                if (ft == "fangsong" && DownloadedFonts.file(context, "fangsong") == null) {
                    fontDownloadManager.ensure("fangsong")
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.marginLeft.collectLatest { margin ->
                _uiState.value = _uiState.value.copy(marginLeftDp = margin)
            }
        }
        viewModelScope.launch {
            dataStoreManager.marginRight.collectLatest { margin ->
                _uiState.value = _uiState.value.copy(marginRightDp = margin)
            }
        }
        viewModelScope.launch {
            dataStoreManager.marginTop.collectLatest { margin ->
                _uiState.value = _uiState.value.copy(marginTopDp = margin)
            }
        }
        viewModelScope.launch {
            dataStoreManager.marginBottom.collectLatest { margin ->
                _uiState.value = _uiState.value.copy(marginBottomDp = margin)
            }
        }
        viewModelScope.launch {
            dataStoreManager.brightness.collectLatest { b ->
                _uiState.value = _uiState.value.copy(brightness = b)
            }
        }
        viewModelScope.launch {
            dataStoreManager.customFontPath.collectLatest { path ->
                _uiState.value = _uiState.value.copy(customFontPath = path)
            }
        }
        viewModelScope.launch {
            dataStoreManager.customFonts.collectLatest { fonts ->
                _uiState.value = _uiState.value.copy(customFonts = fonts)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerBackgroundSelection.collectLatest { selection ->
                _uiState.value = _uiState.value.copy(readerBackgroundSelection = selection)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerBackgroundColorSelection.collectLatest { selection ->
                _uiState.value = _uiState.value.copy(readerBackgroundColorSelection = selection)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerBackgroundImageOpacity.collectLatest { opacity ->
                _uiState.value = _uiState.value.copy(readerBackgroundImageOpacity = opacity)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerBackgroundImageBlurDp.collectLatest { blurDp ->
                _uiState.value = _uiState.value.copy(readerBackgroundImageBlurDp = blurDp)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerPageAnimationSettings.collectLatest { settings ->
                _uiState.value = _uiState.value.copy(pageAnimationSettings = settings)
            }
        }
        viewModelScope.launch {
            combine(dataStoreManager.pageTransition(), dataStoreManager.eInkModeEnabled) { mode, eInk ->
                mode to eInk
            }.collectLatest { (mode, eInk) ->
                _uiState.value = _uiState.value.copy(
                    preferredPageTransition = mode,
                    eInkModeEnabled = eInk
                )
            }
        }
        viewModelScope.launch {
            combine(dataStoreManager.preserveEpubBackground, dataStoreManager.eInkModeEnabled) { keep, ink ->
                keep to (keep && !ink)
            }.collectLatest { (preserve, effective) ->
                _uiState.value = _uiState.value.copy(preserveEpubBackground = preserve)
                // 阅读器排版用它决定是否还原原书背景装饰，变更后要重排已缓存的章节。
                val activeParser = parser
                if (activeParser != null && activeParser.preserveEpubBackground != effective) {
                    activeParser.preserveEpubBackground = effective
                    activeParser.clearHtmlCache()
                    preloadCache.clear()
                    _uiState.value = _uiState.value.copy(contentRevision = _uiState.value.contentRevision + 1)
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.pageImageCrop.collectLatest { crop ->
                _uiState.value = _uiState.value.copy(pageImageCrop = crop)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerTextColor.collectLatest { color ->
                _uiState.value = _uiState.value.copy(readerTextColor = color)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerThemeSuiteState.collectLatest { state ->
                val current = _uiState.value
                val readerSuiteId = if (current.readerThemeSuiteBookScoped) {
                    current.activeReaderLayoutThemeSuiteId
                        .takeIf { id -> state.suites.any { it.id == id } }
                        ?: state.activeSuiteId
                } else state.activeSuiteId
                val bookLayoutSuiteId = if (current.readerThemeSuiteBookScoped) {
                    current.activeBookLayoutThemeSuiteId
                        .takeIf { id -> state.suites.any { it.id == id } }
                        ?: state.activeBookLayoutSuiteId
                } else state.activeBookLayoutSuiteId
                val layout = current.readerLayoutTarget()
                val effectiveId = ReaderThemeSuites.resolveActiveId(
                    suites = state.suites,
                    requestedId = when (layout) {
                        ReaderLayoutTarget.READER_LAYOUT -> readerSuiteId
                        ReaderLayoutTarget.BOOK_LAYOUT -> bookLayoutSuiteId
                    },
                    layout = layout
                )
                val effectiveSuite = state.suites.firstOrNull { it.id == effectiveId }
                val updated = current.copy(
                    readerThemeSuites = state.suites,
                    activeReaderThemeSuiteId = effectiveId,
                    activeReaderLayoutThemeSuiteId = readerSuiteId,
                    globalActiveReaderThemeSuiteId = state.activeSuiteId,
                    activeBookLayoutThemeSuiteId = bookLayoutSuiteId,
                    globalActiveBookLayoutThemeSuiteId = state.activeBookLayoutSuiteId
                )
                _uiState.value = effectiveSuite?.let {
                    updated.withReaderThemeSettings(it.settingsFor(layout, updated.themeEditingDark))
                }
                    ?.copy(
                        readerThemeSuites = state.suites,
                        activeReaderThemeSuiteId = effectiveId,
                        activeReaderLayoutThemeSuiteId = readerSuiteId,
                        globalActiveReaderThemeSuiteId = state.activeSuiteId,
                        activeBookLayoutThemeSuiteId = bookLayoutSuiteId,
                        globalActiveBookLayoutThemeSuiteId = state.activeBookLayoutSuiteId
                    ) ?: updated
                reconcileProcessedBackgrounds()
            }
        }
        viewModelScope.launch {
            dataStoreManager.customReaderBackgrounds.collectLatest { presets ->
                _uiState.value = _uiState.value.copy(customReaderBackgrounds = presets)
                reconcileProcessedBackgrounds()
                val hydrated = withContext(Dispatchers.IO) {
                    presets.map { preset ->
                        if (preset.type == ReaderBackgroundType.IMAGE && preset.dominantColor == null) {
                            val file = File(preset.value)
                            if (file.exists()) {
                                preset.copy(dominantColor = extractDominantColor(file))
                            } else {
                                preset
                            }
                        } else {
                            preset
                        }
                    }
                }
                if (hydrated != presets) {
                    presets.zip(hydrated).forEach { (original, sampled) ->
                        if (sampled != original) dataStoreManager.saveProcessedReaderBackground(original, sampled)
                    }
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.pdfPageMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(pdfPageMode = mode)
            }
        }
        viewModelScope.launch {
            dataStoreManager.showReaderChapterProgress.collectLatest { show ->
                _uiState.value = _uiState.value.copy(showReaderChapterProgress = show)
            }
        }
        viewModelScope.launch {
            dataStoreManager.showReaderPageNumber.collectLatest { show ->
                _uiState.value = _uiState.value.copy(showReaderPageNumber = show)
            }
        }
        viewModelScope.launch {
            dataStoreManager.showReaderBattery.collectLatest { show ->
                _uiState.value = _uiState.value.copy(showReaderBattery = show)
            }
        }
        viewModelScope.launch {
            dataStoreManager.volumeKeyActions.collectLatest { (up, down) ->
                _uiState.value = _uiState.value.copy(
                    volumeKeyUpAction = up,
                    volumeKeyDownAction = down
                )
            }
        }
        viewModelScope.launch {
            dataStoreManager.bookmarkRemarkPromptEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(bookmarkRemarkPromptEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerPunctuationWidth.collectLatest(::updateReaderPunctuationWidth)
        }
        viewModelScope.launch {
            dataStoreManager.bionicReadingEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(bionicReadingEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.pageBottomAligned.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(pageBottomAligned = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.comicMode.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(comicModeEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.bodyFontWeight.collectLatest { weight ->
                // When a book has its own suite selection, the effective suite settings
                // (applied by readerPreferences/readerThemeSuiteState) are authoritative.
                if (!_uiState.value.readerThemeSuiteBookScoped) {
                    _uiState.value = _uiState.value.copy(bodyFontWeight = weight)
                }
            }
        }
        viewModelScope.launch {
            dataStoreManager.twoPageSpreadEnabled.collectLatest { enabled ->
                _uiState.value = _uiState.value.copy(twoPageSpreadEnabled = enabled)
            }
        }
        viewModelScope.launch {
            dataStoreManager.pageRenderMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(pageRenderMode = mode)
            }
        }
        viewModelScope.launch {
            dataStoreManager.screenSleepTimeoutSeconds.collectLatest { seconds ->
                _uiState.value = _uiState.value.copy(screenSleepTimeoutSeconds = seconds)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerEdgeTapMode.collectLatest { mode ->
                _uiState.value = _uiState.value.copy(readerEdgeTapMode = mode)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerCornerContent(ReaderPageCorner.TOP_LEFT).collectLatest { content ->
                _uiState.value = _uiState.value.copy(readerTopLeftContent = content)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerCornerContent(ReaderPageCorner.TOP_RIGHT).collectLatest { content ->
                _uiState.value = _uiState.value.copy(readerTopRightContent = content)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerCornerContent(ReaderPageCorner.BOTTOM_LEFT).collectLatest { content ->
                _uiState.value = _uiState.value.copy(readerBottomLeftContent = content)
            }
        }
        viewModelScope.launch {
            dataStoreManager.readerCornerContent(ReaderPageCorner.BOTTOM_RIGHT).collectLatest { content ->
                _uiState.value = _uiState.value.copy(readerBottomRightContent = content)
            }
        }
        viewModelScope.launch {
            dataStoreManager.displayMode().collectLatest { mode ->
                _uiState.value = _uiState.value.copy(readerDisplayMode = mode)
            }
        }
        viewModelScope.launch {
            combine(
                dataStoreManager.customHighlightPalettes,
                dataStoreManager.activeHighlightPaletteId
            ) { palettes, activeId -> palettes to activeId }
                .collectLatest { (palettes, activeId) ->
                    updateHighlightPalettes(palettes, activeId)
                }
        }
        viewModelScope.launch {
            dataStoreManager.selectionMenuItems.collectLatest { items ->
                _uiState.value = _uiState.value.copy(selectionMenuItems = items)
            }
        }
        viewModelScope.launch {
            dataStoreManager.longPressSelectionRange.collectLatest { range ->
                _uiState.value = _uiState.value.copy(longPressSelectionRange = range)
            }
        }
    }

    fun saveFontSize(size: Float) {
        updateCurrentThemeSettings { copy(fontSize = size) }
    }

    fun adjustFontSizeBy(delta: Int) {
        if (delta == 0) return
        val state = _uiState.value
        saveFontSize((state.fontSize + delta).coerceIn(state.readerLayoutTarget().fontSizeRange))
    }

    fun previewFontSize(size: Float) {
        previewCurrentThemeSettings { copy(fontSize = size) }
    }

    fun saveBodyFontWeight(weight: Float) {
        val target = (weight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
        updateCurrentThemeSettings { copy(bodyFontWeight = target) }
    }

    fun previewBodyFontWeight(weight: Float) {
        val target = (weight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
        previewCurrentThemeSettings { copy(bodyFontWeight = target) }
    }

    fun saveReaderDarkMaskOpacity(opacity: Float) {
        updateReaderDarkMaskOpacity(opacity, persist = true)
    }

    fun previewReaderDarkMaskOpacity(opacity: Float) {
        updateReaderDarkMaskOpacity(opacity, persist = false)
    }

    private fun updateReaderDarkMaskOpacity(opacity: Float, persist: Boolean) {
        val state = _uiState.value
        val suiteId = state.activeThemeSuiteIdFor(state.readerLayoutTarget())
        val target = (opacity * 100f).roundToInt().coerceIn(0, 80) / 100f
        if (state.readerThemeSuites.none { it.id == suiteId }) return
        val updated = state.readerThemeSuites.map { suite ->
            if (suite.id == suiteId) suite.copy(darkMaskOpacity = target) else suite
        }
        _uiState.value = state.copy(readerThemeSuites = updated)
        if (persist) {
            viewModelScope.launch { dataStoreManager.updateReaderThemeSuiteDarkMask(suiteId, target) }
        }
    }

    fun saveLineHeight(lh: Float) {
        updateCurrentThemeSettings { copy(lineHeight = lh) }
    }

    fun previewLineHeight(value: Float) {
        previewCurrentThemeSettings { copy(lineHeight = value) }
    }

    fun saveLetterSpacing(ls: Float) {
        updateCurrentThemeSettings { copy(letterSpacing = ls) }
    }

    fun previewLetterSpacing(value: Float) {
        previewCurrentThemeSettings { copy(letterSpacing = value) }
    }

    fun saveTextAlignment(alignment: ReaderTextAlignment) {
        if (_uiState.value.textAlignment == alignment) return
        updateCurrentThemeSettings { copy(textAlignment = alignment) }
        _uiState.value = _uiState.value.copy(contentRevision = _uiState.value.contentRevision + 1)
        viewModelScope.launch {
            loadChapterContent()
        }
    }

    fun saveFontType(ft: String) {
        // 仿宋为按需下载字体：本地无文件时先下载，成功后再切换
        if (ft == "fangsong" && DownloadedFonts.file(context, "fangsong") == null) {
            _uiState.value = _uiState.value.copy(fontDownloadKey = "fangsong", fontDownloadFailed = false)
            viewModelScope.launch {
                val ok = fontDownloadManager.ensure("fangsong") != null
                _uiState.value = _uiState.value.copy(fontDownloadKey = null, fontDownloadFailed = !ok)
                if (ok) applyFontType(ft)
            }
            return
        }
        applyFontType(ft)
    }

    private fun applyFontType(ft: String) {
        updateCurrentThemeSettings { copy(fontType = ft) }
        var newState = _uiState.value
        // 🔥 选自定义字体时同步更新 customFontPath，让 ReadView 立即生效
        if (ft.startsWith("custom:")) {
            val id = ft.removePrefix("custom:")
            val path = _uiState.value.customFonts.find { it.id == id }?.path
            if (path != null) newState = newState.copy(customFontPath = path)
        }
        _uiState.value = newState
        viewModelScope.launch {
            if (ft.startsWith("custom:")) {
                val id = ft.removePrefix("custom:")
                val path = newState.customFontPath
                if (path != null) dataStoreManager.saveCustomFontPath(path)
            }
        }
    }

    fun saveMarginLeft(value: Float) {
        updateCurrentThemeSettings { copy(marginLeft = value) }
    }

    fun saveMarginRight(value: Float) {
        updateCurrentThemeSettings { copy(marginRight = value) }
    }

    fun saveMarginTop(value: Float) {
        updateCurrentThemeSettings { copy(marginTop = value) }
    }

    fun saveMarginBottom(value: Float) {
        updateCurrentThemeSettings { copy(marginBottom = value) }
    }

    private fun previewCurrentThemeSettings(
        transform: ReaderThemeSettings.() -> ReaderThemeSettings
    ): ReaderThemeSettings {
        val state = _uiState.value
        val layout = state.readerLayoutTarget()
        val updated = state.currentThemeSettings(layout).transform()
        val next = state.withUpdatedActiveThemeSettings(layout) { updated }
        val renderSettings = next.activeThemeSuite()?.settingsFor(layout, activeReaderThemeDark) ?: updated
        // The preview starts repagination as soon as its state is published.
        syncParserParagraphFormatting(renderSettings.paragraphSpacing, renderSettings.firstLineIndent, renderSettings.paragraphSpacingEdited)
        _uiState.value = next.withReaderThemeSettings(renderSettings)
        return updated
    }

    fun previewMarginLeft(value: Float) {
        previewCurrentThemeSettings { copy(marginLeft = value) }
    }

    fun previewMarginRight(value: Float) {
        previewCurrentThemeSettings { copy(marginRight = value) }
    }

    fun previewMarginTop(value: Float) {
        previewCurrentThemeSettings { copy(marginTop = value) }
    }

    fun previewMarginBottom(value: Float) {
        previewCurrentThemeSettings { copy(marginBottom = value) }
    }

    fun previewParagraphSpacing(value: Float) {
        previewCurrentThemeSettings { copy(paragraphSpacing = value, paragraphSpacingEdited = true) }
    }

    fun previewFirstLineIndent(value: Float) {
        previewCurrentThemeSettings { copy(firstLineIndent = value) }
    }

    fun updateReaderContentWidth(widthPx: Int) {
        val activeParser = parser ?: return
        val normalizedWidth = widthPx.coerceAtLeast(1)
        if (activeParser.contentWidth == normalizedWidth) return
        activeParser.contentWidth = normalizedWidth
        activeParser.clearHtmlCache()
        preloadCache.clear()
    }

    /**
     * 阅读区域内容高度：整页图（漫画页）按"宽高都放得下"等比适配，
     * 只按宽度放大会让竖长漫画页超出一页、翻页时图被拆到两页上。
     */
    fun updateReaderContentHeight(heightPx: Int) {
        val activeParser = parser ?: return
        val normalizedHeight = heightPx.coerceAtLeast(0)
        if (activeParser.contentHeight == normalizedHeight) return
        activeParser.contentHeight = normalizedHeight
        activeParser.clearHtmlCache()
        preloadCache.clear()
    }

    /** 排版引擎量出来的正文盒子（宽 × 高），整页图按它等比适配。 */
    fun updateReaderContentSize(widthPx: Int, heightPx: Int) {
        val activeParser = parser ?: return
        val normalizedWidth = widthPx.coerceAtLeast(1)
        val normalizedHeight = heightPx.coerceAtLeast(0)
        // 视图测量期间的来回抖动不要每次都清缓存重排（那会把打开书籍拖慢）；
        // 只有尺寸真的变了（超过 8px / 16px）才重建。
        val widthChanged = kotlin.math.abs(activeParser.contentWidth - normalizedWidth) >= 8
        val heightChanged = kotlin.math.abs(activeParser.contentHeight - normalizedHeight) >= 16
        if (!widthChanged && !heightChanged) return
        activeParser.contentWidth = normalizedWidth
        activeParser.contentHeight = normalizedHeight
        activeParser.clearHtmlCache()
        preloadCache.clear()
    }

    fun saveReaderTheme(theme: String) {
        // 「原排版」套装锁定配色：底色与文字颜色只能靠切换套装来改变。
        if (_uiState.value.keepsPublisherPaint()) return
        updateCurrentThemeSettings {
            copy(backgroundSelection = theme, backgroundColorSelection = theme)
        }
    }
    fun savePreserveEpubBackground(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(preserveEpubBackground = enabled)
        viewModelScope.launch { dataStoreManager.savePreserveEpubBackground(enabled) }
    }

    fun savePageImageCrop(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(pageImageCrop = enabled)
        viewModelScope.launch { dataStoreManager.savePageImageCrop(enabled) }
    }

    fun saveReaderTextColor(color: Int?) {
        if (_uiState.value.keepsPublisherPaint()) return
        updateCurrentThemeSettings { copy(textColor = color) }
    }

    fun selectReaderThemeSuite(suiteId: String) {
        val state = _uiState.value
        val layout = state.readerLayoutTarget()
        val suite = state.readerThemeSuites.firstOrNull { it.id == suiteId } ?: return
        // 「原排版」只属于书籍原排版，阅读器排版里不可选。
        if (!ReaderThemeSuites.supportsLayout(suite, layout)) return
        if (state.activeThemeSuiteId() == suiteId) return

        val selectedSettings = suite.settingsFor(layout, state.themeEditingDark)
        parser?.paragraphSpacingDp = selectedSettings.paragraphSpacing
        (parser as? EpubParser)?.paragraphSpacingEdited = selectedSettings.paragraphSpacingEdited
        parser?.firstLineIndentChars = selectedSettings.firstLineIndent
        parser?.clearHtmlCache()
        _uiState.value = state.withReaderThemeSettings(
            suite.settingsFor(layout, state.themeEditingDark)
        ).copy(
            activeReaderThemeSuiteId = suiteId,
            activeReaderLayoutThemeSuiteId = if (layout == ReaderLayoutTarget.READER_LAYOUT) {
                suiteId
            } else {
                state.activeReaderLayoutThemeSuiteId
            },
            activeBookLayoutThemeSuiteId = if (layout == ReaderLayoutTarget.BOOK_LAYOUT) {
                suiteId
            } else {
                state.activeBookLayoutThemeSuiteId
            },
            globalActiveReaderThemeSuiteId =
                if (layout == ReaderLayoutTarget.READER_LAYOUT &&
                    !state.readerThemeSuiteBookScoped
                ) {
                    suiteId
                } else {
                    state.globalActiveReaderThemeSuiteId
                },
            globalActiveBookLayoutThemeSuiteId =
                if (layout == ReaderLayoutTarget.BOOK_LAYOUT &&
                    !state.readerThemeSuiteBookScoped
                ) {
                    suiteId
                } else {
                    state.globalActiveBookLayoutThemeSuiteId
                }
        )
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            if (state.readerThemeSuiteBookScoped) {
                dataStoreManager.saveReaderThemeSuiteBookActiveId(bookId, suiteId, layout)
            } else {
                val next = _uiState.value
                dataStoreManager.saveReaderThemeSuiteState(
                    suites = next.readerThemeSuites,
                    activeSuiteId = next.globalActiveReaderThemeSuiteId,
                    applyActiveSuite = layout == ReaderLayoutTarget.READER_LAYOUT,
                    activeBookLayoutSuiteId = next.globalActiveBookLayoutThemeSuiteId
                )
            }
            loadChapterContent()
        }
    }

    fun saveReaderButtonContrastEnabled(enabled: Boolean) {
        _uiState.update { it.copy(readerButtonContrastEnabled = enabled) }
        viewModelScope.launch { dataStoreManager.saveReaderButtonContrastEnabled(enabled) }
    }

    fun setApplyThemeSuiteToBook(enabled: Boolean) {
        val state = _uiState.value
        if (state.readerThemeSuiteBookScoped == enabled) return
        val layout = state.readerLayoutTarget()
        val nextActiveId = if (enabled) {
            state.activeThemeSuiteId()
        } else {
            when (layout) {
                ReaderLayoutTarget.READER_LAYOUT -> state.globalActiveReaderThemeSuiteId
                ReaderLayoutTarget.BOOK_LAYOUT -> state.globalActiveBookLayoutThemeSuiteId
            }
        }
        val suite = state.readerThemeSuites.firstOrNull { it.id == nextActiveId } ?: return
        val selectedSettings = suite.settingsFor(layout, state.themeEditingDark)
        parser?.paragraphSpacingDp = selectedSettings.paragraphSpacing
        (parser as? EpubParser)?.paragraphSpacingEdited = selectedSettings.paragraphSpacingEdited
        parser?.firstLineIndentChars = selectedSettings.firstLineIndent
        parser?.clearHtmlCache()
        _uiState.value = state
            .withReaderThemeSettings(suite.settingsFor(layout, state.themeEditingDark))
            .copy(
                activeReaderThemeSuiteId = nextActiveId,
                activeReaderLayoutThemeSuiteId =
                    if (layout == ReaderLayoutTarget.READER_LAYOUT) {
                        nextActiveId
                    } else {
                        state.activeReaderLayoutThemeSuiteId
                    },
                activeBookLayoutThemeSuiteId =
                    if (layout == ReaderLayoutTarget.BOOK_LAYOUT) {
                        nextActiveId
                    } else {
                        state.activeBookLayoutThemeSuiteId
                    },
                globalActiveReaderThemeSuiteId = state.globalActiveReaderThemeSuiteId,
                globalActiveBookLayoutThemeSuiteId = state.globalActiveBookLayoutThemeSuiteId,
                readerThemeSuiteBookScoped = enabled
            )
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            dataStoreManager.setReaderThemeSuiteBookScoped(
                bookId = bookId,
                enabled = enabled,
                activeSuiteId = state.activeReaderLayoutThemeSuiteId.takeIf { enabled },
                activeBookLayoutSuiteId = state.activeBookLayoutThemeSuiteId.takeIf { enabled }
            )
            loadChapterContent()
        }
    }

    fun createReaderThemeSuite(rawName: String) {
        val name = normalizeReaderThemeSuiteName(rawName)
        if (readerThemeSuiteNameCodePointCount(name) !in 1..20) return
        val state = _uiState.value
        val reservedNames = setOf(
            context.getString(R.string.theme_day),
            context.getString(R.string.theme_night),
            context.getString(R.string.theme_sepia),
            context.getString(R.string.theme_green),
            context.getString(R.string.reader_theme_publisher)
        )
        if (reservedNames.any { it.equals(name, ignoreCase = true) }) return
        if (state.readerThemeSuites.any {
                it.customName?.equals(name, ignoreCase = true) == true
            }
        ) return

        val suite = ReaderThemeSuites.newCustom(UUID.randomUUID().toString(), name)
        val updated = state.readerThemeSuites + suite
        val layout = state.readerLayoutTarget()
        val selectedSettings = suite.settingsFor(layout, state.themeEditingDark)
        parser?.paragraphSpacingDp = selectedSettings.paragraphSpacing
        (parser as? EpubParser)?.paragraphSpacingEdited = selectedSettings.paragraphSpacingEdited
        parser?.firstLineIndentChars = selectedSettings.firstLineIndent
        parser?.clearHtmlCache()
        _uiState.value = state.withReaderThemeSettings(
            suite.settingsFor(layout, state.themeEditingDark)
        ).copy(
            readerThemeSuites = updated,
            activeReaderThemeSuiteId = suite.id,
            activeReaderLayoutThemeSuiteId =
                if (layout == ReaderLayoutTarget.READER_LAYOUT) {
                    suite.id
                } else {
                    state.activeReaderLayoutThemeSuiteId
                },
            activeBookLayoutThemeSuiteId =
                if (layout == ReaderLayoutTarget.BOOK_LAYOUT) {
                    suite.id
                } else {
                    state.activeBookLayoutThemeSuiteId
                },
            globalActiveReaderThemeSuiteId =
                if (!state.readerThemeSuiteBookScoped && layout == ReaderLayoutTarget.READER_LAYOUT) {
                    suite.id
                } else {
                    state.globalActiveReaderThemeSuiteId
                },
            globalActiveBookLayoutThemeSuiteId =
                if (!state.readerThemeSuiteBookScoped && layout == ReaderLayoutTarget.BOOK_LAYOUT) {
                    suite.id
                } else {
                    state.globalActiveBookLayoutThemeSuiteId
                }
        )
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            val next = _uiState.value
            dataStoreManager.saveReaderThemeSuiteState(
                suites = updated,
                activeSuiteId = next.globalActiveReaderThemeSuiteId,
                applyActiveSuite = !state.readerThemeSuiteBookScoped &&
                    layout == ReaderLayoutTarget.READER_LAYOUT,
                activeBookLayoutSuiteId = next.globalActiveBookLayoutThemeSuiteId
            )
            if (state.readerThemeSuiteBookScoped) {
                dataStoreManager.saveReaderThemeSuiteBookActiveId(bookId, suite.id, layout)
            }
            loadChapterContent()
        }
    }

    fun deleteReaderThemeSuite(suiteId: String) {
        val state = _uiState.value
        val removedIndex = state.readerThemeSuites.indexOfFirst { it.id == suiteId }
        val removed = state.readerThemeSuites.getOrNull(removedIndex) ?: return
        if (removed.isBuiltIn) return

        val remaining = state.readerThemeSuites.filterNot { it.id == suiteId }
        val neighbor = remaining.getOrNull(removedIndex) ?: remaining.getOrNull(removedIndex - 1)
        val layout = state.readerLayoutTarget()

        // 阅读器排版：落到相邻套装（跳过「原排版」），兜底日间。
        val readerBucketAffected = state.activeReaderLayoutThemeSuiteId == suiteId ||
            state.globalActiveReaderThemeSuiteId == suiteId
        val nextReaderBucketId = if (readerBucketAffected) {
            neighbor?.takeIf { !it.isBookLayoutOnly }?.id
                ?: remaining.firstOrNull { it.id == ReaderThemeSuites.DAY_ID }?.id
                ?: remaining.firstOrNull { !it.isBookLayoutOnly }?.id
                ?: ReaderThemeSuites.DAY_ID
        } else {
            state.activeReaderLayoutThemeSuiteId
        }
        val nextGlobalReaderId = if (state.globalActiveReaderThemeSuiteId == suiteId) {
            nextReaderBucketId
        } else {
            state.globalActiveReaderThemeSuiteId
        }

        // 书籍原排版：删除后回落内置「原排版」。
        val bookBucketAffected = state.activeBookLayoutThemeSuiteId == suiteId ||
            state.globalActiveBookLayoutThemeSuiteId == suiteId
        val nextBookBucketId = if (bookBucketAffected) {
            ReaderThemeSuites.PUBLISHER_ID
        } else {
            state.activeBookLayoutThemeSuiteId
        }
        val nextGlobalBookId = if (state.globalActiveBookLayoutThemeSuiteId == suiteId) {
            ReaderThemeSuites.PUBLISHER_ID
        } else {
            state.globalActiveBookLayoutThemeSuiteId
        }

        val wasEffectiveRemoved = state.activeThemeSuiteId() == suiteId
        val nextEffectiveId = ReaderThemeSuites.resolveActiveId(
            suites = remaining,
            requestedId = when (layout) {
                ReaderLayoutTarget.READER_LAYOUT -> nextReaderBucketId
                ReaderLayoutTarget.BOOK_LAYOUT -> nextBookBucketId
            },
            layout = layout
        )
        var next = state.copy(
            readerThemeSuites = remaining,
            activeReaderThemeSuiteId = nextEffectiveId,
            activeReaderLayoutThemeSuiteId = nextReaderBucketId,
            activeBookLayoutThemeSuiteId = nextBookBucketId,
            globalActiveReaderThemeSuiteId = nextGlobalReaderId,
            globalActiveBookLayoutThemeSuiteId = nextGlobalBookId
        )
        if (wasEffectiveRemoved) {
            remaining.firstOrNull { it.id == nextEffectiveId }?.let { replacement ->
                val replacementSettings = replacement.settingsFor(layout, state.themeEditingDark)
                parser?.paragraphSpacingDp = replacementSettings.paragraphSpacing
                (parser as? EpubParser)?.paragraphSpacingEdited = replacementSettings.paragraphSpacingEdited
                parser?.firstLineIndentChars = replacementSettings.firstLineIndent
                parser?.clearHtmlCache()
                next = next.withReaderThemeSettings(replacement.settingsFor(layout, state.themeEditingDark))
            }
            refreshReaderNotes(_notes.value)
        }
        _uiState.value = next
        viewModelScope.launch {
            dataStoreManager.saveReaderThemeSuiteState(
                suites = remaining,
                activeSuiteId = nextGlobalReaderId,
                applyActiveSuite = !state.readerThemeSuiteBookScoped &&
                    wasEffectiveRemoved && layout == ReaderLayoutTarget.READER_LAYOUT,
                activeBookLayoutSuiteId = nextGlobalBookId
            )
            if (state.readerThemeSuiteBookScoped) {
                if (state.activeReaderLayoutThemeSuiteId == suiteId) {
                    dataStoreManager.saveReaderThemeSuiteBookActiveId(
                        bookId,
                        nextReaderBucketId,
                        ReaderLayoutTarget.READER_LAYOUT
                    )
                }
                if (state.activeBookLayoutThemeSuiteId == suiteId) {
                    dataStoreManager.saveReaderThemeSuiteBookActiveId(
                        bookId,
                        nextBookBucketId,
                        ReaderLayoutTarget.BOOK_LAYOUT
                    )
                }
            }
            if (wasEffectiveRemoved) loadChapterContent()
        }
    }

    fun reorderReaderThemeSuites(orderedIds: List<String>) {
        val state = _uiState.value
        if (orderedIds.size != state.readerThemeSuites.size ||
            orderedIds.toSet() != state.readerThemeSuites.map { it.id }.toSet()
        ) return

        val byId = state.readerThemeSuites.associateBy(ReaderThemeSuite::id)
        val reordered = orderedIds.mapNotNull(byId::get)
        _uiState.value = state.copy(readerThemeSuites = reordered)
        viewModelScope.launch {
            dataStoreManager.saveReaderThemeSuiteState(
                reordered,
                state.globalActiveReaderThemeSuiteId,
                applyActiveSuite = false,
                activeBookLayoutSuiteId = state.globalActiveBookLayoutThemeSuiteId
            )
        }
    }

    private fun ReaderUiState.withReaderThemeSettings(settings: ReaderThemeSettings): ReaderUiState {
        val resolvedCustomFontPath = settings.fontType
            .takeIf { it.startsWith("custom:") }
            ?.removePrefix("custom:")
            ?.let { id -> customFonts.firstOrNull { it.id == id }?.path }
        return copy(
            fontSize = settings.fontSize,
            lineHeight = settings.lineHeight,
            letterSpacing = settings.letterSpacing,
            textAlignment = settings.textAlignment,
            fontType = if (settings.fontType.startsWith("custom:") && resolvedCustomFontPath == null) {
                "system"
            } else {
                settings.fontType
            },
            customFontPath = resolvedCustomFontPath ?: customFontPath,
            marginLeftDp = settings.marginLeft,
            marginRightDp = settings.marginRight,
            marginTopDp = settings.marginTop,
            marginBottomDp = settings.marginBottom,
            readerCornerMargins = settings.cornerMargins,
            annotationStyle = settings.toAnnotationStyle(),
            paragraphSpacing = settings.paragraphSpacing,
            firstLineIndent = settings.firstLineIndent,
            readerTheme = settings.backgroundSelection
                .takeIf { id -> id in ReaderThemeSuites.THEME_IDS }
                ?: ReaderThemeSuites.DAY_ID,
            readerBackgroundSelection = settings.backgroundSelection,
            readerBackgroundColorSelection = settings.backgroundColorSelection,
            readerBackgroundImageOpacity = settings.backgroundImageOpacity,
            readerBackgroundImageBlurDp = settings.backgroundImageBlurDp,
            bodyFontWeight = settings.bodyFontWeight,
            readerTextColor = settings.textColor
        )
    }

    private fun ReaderUiState.withUpdatedActiveThemeSettings(
        layout: ReaderLayoutTarget = readerLayoutTarget(),
        transform: ReaderThemeSettings.() -> ReaderThemeSettings
    ): ReaderUiState = copy(
        readerThemeSuites = readerThemeSuites.map { suite ->
            if (suite.id == activeThemeSuiteIdFor(layout)) {
                suite.withModeSettings(layout, themeEditingDark, suite.settingsFor(layout, themeEditingDark).transform())
            } else {
                suite
            }
        }
    )

    private fun ReaderUiState.currentThemeSettings(
        layout: ReaderLayoutTarget = readerLayoutTarget()
    ): ReaderThemeSettings =
        readerThemeSuites.firstOrNull { it.id == activeThemeSuiteIdFor(layout) }
            ?.settingsFor(layout, themeEditingDark)
            ?: ReaderThemeSettings(
                backgroundSelection = readerBackgroundSelection,
                backgroundColorSelection = readerBackgroundColorSelection,
                backgroundImageOpacity = readerBackgroundImageOpacity,
                backgroundImageBlurDp = readerBackgroundImageBlurDp,
                textColor = readerTextColor,
                fontSize = fontSize,
                fontType = fontType,
                bodyFontWeight = bodyFontWeight,
                lineHeight = lineHeight,
                letterSpacing = letterSpacing,
                textAlignment = textAlignment,
                paragraphSpacing = paragraphSpacing,
                firstLineIndent = firstLineIndent,
                marginLeft = marginLeftDp,
                marginRight = marginRightDp,
                marginTop = marginTopDp,
                marginBottom = marginBottomDp,
                cornerMargins = readerCornerMargins,
                highlightWidthDp = annotationStyle.highlightWidthDp,
                highlightHeightDp = annotationStyle.highlightHeightDp,
                highlightOffsetYDp = annotationStyle.highlightOffsetYDp,
                underlineThicknessDp = annotationStyle.underlineThicknessDp,
                underlineOffsetYDp = annotationStyle.underlineOffsetYDp
            )

    private fun effectiveThemeSettingsForBook(
        preferences: ReaderPreferencesSnapshot,
        format: String?,
        renderMode: EpubRenderMode,
        dark: Boolean
    ): ReaderThemeSettings? {
        return resolveReaderParserThemeSettings(preferences, format, renderMode, dark)
    }

    private fun syncParserParagraphFormatting(
        paragraphSpacing: Float,
        firstLineIndent: Float,
        spacingEdited: Boolean
    ) {
        val activeParser = parser ?: return
        val spacingChanged = kotlin.math.abs(activeParser.paragraphSpacingDp - paragraphSpacing) > 0.01f
        val indentChanged = kotlin.math.abs(activeParser.firstLineIndentChars - firstLineIndent) > 0.01f
        val epub = activeParser as? EpubParser
        if (!spacingChanged && !indentChanged && (epub == null || epub.paragraphSpacingEdited == spacingEdited)) return
        epub?.paragraphSpacingEdited = spacingEdited

        activeParser.paragraphSpacingDp = paragraphSpacing
        activeParser.firstLineIndentChars = firstLineIndent
        activeParser.clearHtmlCache()
        preloadCache.clear()
    }

    private fun persistCurrentThemeSettings(
        settings: ReaderThemeSettings,
        layout: ReaderLayoutTarget = _uiState.value.readerLayoutTarget()
    ) {
        val suiteId = _uiState.value.activeThemeSuiteIdFor(layout)
        val modeDark = _uiState.value.themeEditingDark
        viewModelScope.launch {
            dataStoreManager.updateReaderThemeSuite(
                suiteId,
                layout,
                settings,
                modeDark = modeDark
            )
        }
    }

    /**
     * 把当前排版模式对应的那套设置同步到扁平字段。
     * 打开过程的早期还不知道书籍格式（判断不出该用哪套），书籍信息到位后需要补一次。
     */
    private fun applyActiveThemeSettingsForCurrentLayout() {
        val state = _uiState.value
        val layout = state.readerLayoutTarget()
        val activeSuiteId = state.activeThemeSuiteIdFor(layout)
        val suite = state.readerThemeSuites.firstOrNull { it.id == activeSuiteId }
            ?: return
        val settings = suite.settingsFor(layout, state.themeEditingDark)
        val parserSettings = suite.settingsFor(layout, activeReaderThemeDark)
        // 同时把"当前模式正在用的套装"写回，主题面板高亮的卡片才会和真正生效的套装一致。
        _uiState.value = state.withReaderThemeSettings(
            settings
        ).copy(activeReaderThemeSuiteId = activeSuiteId)
        syncParserParagraphFormatting(
            paragraphSpacing = parserSettings.paragraphSpacing,
            firstLineIndent = parserSettings.firstLineIndent,
            spacingEdited = parserSettings.paragraphSpacingEdited
        )
    }

    private fun updateCurrentThemeSettings(
        transform: ReaderThemeSettings.() -> ReaderThemeSettings
    ): ReaderThemeSettings {
        val updated = previewCurrentThemeSettings(transform)
        persistCurrentThemeSettings(updated)
        return updated
    }

    fun saveReaderThemeForMode(dark: Boolean, theme: String) {
        if (_uiState.value.keepsPublisherPaint()) return
        selectThemeEditMode(dark)
        updateThemeSettingsForMode(dark) { copy(backgroundSelection = theme, backgroundColorSelection = theme) }
    }

    fun selectThemeEditMode(dark: Boolean) {
        val state = _uiState.value
        if (state.themeEditingDark == dark) return
        // The edit-mode tag is UI selection only. The reader itself must keep
        // rendering from the actual display mode until the settings sheet closes.
        _uiState.value = state.copy(themeEditingDark = dark)
    }

    /** Refreshes the flattened render state from the active suite when the effective system mode changes. */
    fun applyReaderThemeMode(dark: Boolean) {
        activeReaderThemeDark = dark
        val state = _uiState.value
        val layout = state.readerLayoutTarget()
        val suite = state.readerThemeSuites.firstOrNull { it.id == state.activeThemeSuiteIdFor(layout) }
            ?: return
        val settings = suite.settingsFor(layout, dark)
        // Apply the complete mode-specific settings. Comparing only a few fields
        // leaves stale line-height, image, alignment, or other values visible when
        // light and dark themes differ only in one of those fields.
        _uiState.value = state.withReaderThemeSettings(settings)
        syncParserParagraphFormatting(
            paragraphSpacing = settings.paragraphSpacing,
            firstLineIndent = settings.firstLineIndent,
            spacingEdited = settings.paragraphSpacingEdited
        )
    }

    fun saveReaderTextColorForMode(dark: Boolean, color: Int?) {
        if (_uiState.value.keepsPublisherPaint()) return
        updateThemeSettingsForMode(dark) { copy(textColor = color) }
    }

    private fun updateThemeSettingsForMode(
        dark: Boolean,
        transform: ReaderThemeSettings.() -> ReaderThemeSettings
    ) {
        val state = _uiState.value
        val layout = state.readerLayoutTarget()
        val suiteId = state.activeThemeSuiteIdFor(layout)
        val suite = state.readerThemeSuites.firstOrNull { it.id == suiteId } ?: return
        val updated = suite.settingsFor(layout, dark).transform()
        val replaced = state.readerThemeSuites.map { current ->
            if (current.id != suiteId) current
            else current.withModeSettings(layout, dark, updated)
        }
        _uiState.value = state.copy(readerThemeSuites = replaced, themeEditingDark = dark)
            .let { next -> if (dark == next.themeEditingDark) next.withReaderThemeSettings(updated) else next }
        viewModelScope.launch {
            dataStoreManager.saveReaderThemeSuiteState(
                replaced,
                state.globalActiveReaderThemeSuiteId,
                applyActiveSuite = false,
                activeBookLayoutSuiteId = state.globalActiveBookLayoutThemeSuiteId
            )
        }
    }

    /** Ensures persisted image blur has a bitmap copy that curl snapshots can retain. */
    private fun reconcileProcessedBackgrounds() {
        processedBackgroundJob?.cancel()
        val state = _uiState.value
        val settings = state.currentThemeSettings()
        val selected = state.customReaderBackgrounds.firstOrNull {
            it.selectionKey == settings.backgroundSelection && it.type == ReaderBackgroundType.IMAGE
        } ?: return
        val blur = settings.backgroundImageBlurDp.coerceIn(0f, 40f)
        if (blur < 0.01f ||
            (selected.processedValue != null && selected.processedBlurDp != null &&
                kotlin.math.abs(selected.processedBlurDp - blur) < 0.01f &&
                File(selected.processedValue).isFile)
        ) return
        processedBackgroundJob = viewModelScope.launch {
            val target = withContext(Dispatchers.IO) {
                val blurKey = "%.2f".format(Locale.US, blur).replace('.', '_')
                val file = File(context.filesDir, "reader_backgrounds/${selected.id}.blurred-$blurKey.jpg")
                if (file.isFile || ReaderBackgroundImageProcessor.createBlurredCopy(
                        File(selected.value), file, blur, context.resources.displayMetrics.density
                    )
                ) file.absolutePath else null
            } ?: return@launch

            val latestState = _uiState.value
            val latestSettings = latestState.currentThemeSettings()
            val latestSelected = latestState.customReaderBackgrounds.firstOrNull {
                it.id == selected.id && it.value == selected.value &&
                    it.selectionKey == latestSettings.backgroundSelection
            } ?: return@launch
            if (kotlin.math.abs(latestSettings.backgroundImageBlurDp.coerceIn(0f, 40f) - blur) >= 0.01f) {
                return@launch
            }

            val processed = latestSelected.copy(processedValue = target, processedBlurDp = blur)
            if (processed != latestSelected) {
                dataStoreManager.saveProcessedReaderBackground(latestSelected, processed)
                latestSelected.processedValue
                    ?.takeUnless { it == target }
                    ?.let { oldPath -> withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } } }
            }
        }
    }

    fun selectReaderBackground(selection: String) {
        if (_uiState.value.keepsPublisherPaint()) return
        if (selection in setOf("day", "night", "sepia", "green")) {
            saveReaderTheme(selection)
            return
        }
        if (_uiState.value.customReaderBackgrounds.none { it.selectionKey == selection }) return

        val selectedPreset = _uiState.value.customReaderBackgrounds.first {
            it.selectionKey == selection
        }
        updateCurrentThemeSettings {
            copy(
                backgroundSelection = selection,
                backgroundColorSelection = if (selectedPreset.type == ReaderBackgroundType.COLOR) {
                    selection
                } else {
                    backgroundColorSelection
                }
            )
        }
    }

    fun addCustomReaderBackgroundColor(color: Int, displayName: String = "") {
        if (_uiState.value.keepsPublisherPaint()) return
        val preset = ReaderBackgroundPreset(
            id = UUID.randomUUID().toString(),
            type = ReaderBackgroundType.COLOR,
            value = String.format(Locale.US, "#%08X", color),
            dominantColor = color,
            name = displayName.trim().ifBlank { context.getString(R.string.background_name_default) }
        )
        saveAddedReaderBackground(preset)
    }

    fun addCustomReaderBackgroundImage(uri: Uri, displayName: String = "") {
        val state = _uiState.value
        if (state.keepsPublisherPaint()) return
        val layout = state.readerLayoutTarget()
        val suiteId = state.activeThemeSuiteIdFor(layout)
        val dark = state.themeEditingDark
        viewModelScope.launch {
            val preset = withContext(Dispatchers.IO) {
                val id = UUID.randomUUID().toString()
                val directory = File(context.filesDir, "reader_backgrounds").apply { mkdirs() }
                val file = File(directory, "$id.image")
                try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@withContext null
                    ReaderBackgroundPreset(
                        id = id,
                        type = ReaderBackgroundType.IMAGE,
                        value = file.absolutePath,
                        dominantColor = extractDominantColor(file),
                        name = displayName.trim().ifBlank { context.getString(R.string.background_name_default) }
                    )
                } catch (_: Exception) {
                    file.delete()
                    null
                }
            } ?: return@launch
            dataStoreManager.addReaderThemeSuiteBackground(
                suiteId,
                layout,
                preset,
                modeDark = dark
            )
        }
    }

    fun deleteCustomReaderBackground(id: String) {
        val state = _uiState.value
        val removed = state.customReaderBackgrounds.firstOrNull { it.id == id } ?: return
        val remaining = state.customReaderBackgrounds.filterNot { it.id == id }
        val repairedSuites = state.readerThemeSuites.map {
            it.withoutReaderBackground(removed.selectionKey)
        }
        val restoredSettings = repairedSuites
            .firstOrNull { it.id == state.activeThemeSuiteId() }
            ?.settingsFor(state.readerLayoutTarget(), activeReaderThemeDark)
        val next = state.copy(
            customReaderBackgrounds = remaining,
            readerThemeSuites = repairedSuites
        )
        _uiState.value = restoredSettings?.let { next.withReaderThemeSettings(it) } ?: next
        viewModelScope.launch {
            dataStoreManager.saveCustomReaderBackgrounds(remaining)
            dataStoreManager.saveReaderThemeSuiteState(
                repairedSuites,
                state.globalActiveReaderThemeSuiteId,
                applyActiveSuite = !state.readerThemeSuiteBookScoped &&
                    state.globalActiveReaderThemeSuiteId == state.activeReaderThemeSuiteId,
                activeBookLayoutSuiteId = state.globalActiveBookLayoutThemeSuiteId
            )
            if (removed.type == ReaderBackgroundType.IMAGE) {
                withContext(Dispatchers.IO) {
                    runCatching { File(removed.value).delete() }
                    removed.processedValue?.let { runCatching { File(it).delete() } }
                }
            }
        }
    }

    private fun saveAddedReaderBackground(preset: ReaderBackgroundPreset) {
        val state = _uiState.value
        val layout = state.readerLayoutTarget()
        val updated = state.customReaderBackgrounds + preset
        val updatedSuites = state.readerThemeSuites.map { suite ->
            if (suite.id == state.activeThemeSuiteIdFor(layout)) {
                val current = suite.settingsFor(layout, state.themeEditingDark)
                val updated = current.copy(
                        backgroundSelection = preset.selectionKey,
                        backgroundColorSelection = if (preset.type == ReaderBackgroundType.COLOR) {
                            preset.selectionKey
                        } else {
                            current.backgroundColorSelection
                        }
                    )
                suite.withModeSettings(layout, state.themeEditingDark, updated)
            } else {
                suite
            }
        }
        _uiState.value = _uiState.value.copy(
            customReaderBackgrounds = updated,
            readerThemeSuites = updatedSuites,
            readerTheme = "day",
            readerBackgroundSelection = preset.selectionKey,
            readerBackgroundColorSelection = if (preset.type == ReaderBackgroundType.COLOR) {
                preset.selectionKey
            } else {
                _uiState.value.readerBackgroundColorSelection
            }
        )
        val targetSuiteId = state.activeThemeSuiteIdFor(layout)
        viewModelScope.launch {
            dataStoreManager.addReaderThemeSuiteBackground(
                targetSuiteId,
                layout,
                preset,
                modeDark = state.themeEditingDark
            )
        }
    }

    private fun extractDominantColor(file: File): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sampleSize = 1
        while (bounds.outWidth / sampleSize > 256 || bounds.outHeight / sampleSize > 256) {
            sampleSize *= 2
        }
        val bitmap = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
        ) ?: return 0xFFFBFBFC.toInt()
        return try {
            Palette.from(bitmap)
                .maximumColorCount(24)
                .generate()
                .getDominantColor(0xFFFBFBFC.toInt()) or 0xFF000000.toInt()
        } finally {
            bitmap.recycle()
        }
    }

    fun saveBrightness(value: Float) {
        _uiState.value = _uiState.value.copy(brightness = value)
        viewModelScope.launch { dataStoreManager.saveBrightness(value) }
    }

    /** Applies a brightness while a slider is dragged; [saveBrightness] persists it. */
    fun previewBrightness(value: Float) {
        _uiState.value = _uiState.value.copy(brightness = value)
    }

    fun adjustBrightnessBy(delta: Float) {
        if (delta == 0f) return
        val current = _uiState.value.brightness.takeIf { it >= 0f } ?: 0.8f
        saveBrightness((current + delta).coerceIn(0f, 1f))
    }

    fun saveCustomFontPath(path: String?) {
        _uiState.value = _uiState.value.copy(customFontPath = path)
        viewModelScope.launch { dataStoreManager.saveCustomFontPath(path) }
    }

    /** 删除指定自定义字体：从列表移除、删文件、若当前正用该字体则切换回 system */
    fun deleteCustomFont(id: String) {
        val current = _uiState.value
        val updated = current.customFonts.filter { it.id != id }
        val deletedPath = current.customFonts.find { it.id == id }?.path
        val deletedFontKey = "custom:$id"
        fun ReaderThemeSettings.repairFont(): ReaderThemeSettings =
            if (fontType == deletedFontKey) copy(fontType = "system") else this
        val repairedSuites = current.readerThemeSuites.map { suite ->
            suite.copy(
                settings = suite.settings.repairFont(),
                bookLayoutSettings = suite.bookLayoutSettings.repairFont(),
                lightSettings = suite.lightSettings?.repairFont(),
                darkSettings = suite.darkSettings?.repairFont(),
                bookLayoutLightSettings = suite.bookLayoutLightSettings?.repairFont(),
                bookLayoutDarkSettings = suite.bookLayoutDarkSettings?.repairFont()
            )
        }
        // 如果当前用的是被删字体，切回 system
        if (current.fontType == deletedFontKey) {
            saveFontType("system")
            saveCustomFontPath(updated.firstOrNull()?.path)
        }
        _uiState.value = _uiState.value.copy(
            customFonts = updated,
            readerThemeSuites = repairedSuites
        )
        viewModelScope.launch {
            dataStoreManager.saveCustomFonts(updated)
            dataStoreManager.saveReaderThemeSuiteState(
                repairedSuites,
                current.globalActiveReaderThemeSuiteId,
                applyActiveSuite = false,
                activeBookLayoutSuiteId = current.globalActiveBookLayoutThemeSuiteId
            )
            if (deletedPath != null) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { java.io.File(deletedPath).delete() }
                }
            }
        }
    }

    fun onMarkdownPaginationReady(ready: Boolean) {
        _uiState.value = _uiState.value.copy(markdownPaginationReady = ready)
    }
    fun onMarkdownRenderError(message: String) {
        _uiState.value = _uiState.value.copy(isLoading = false, pageReady = false, error = message)
    }
    fun getMarkdownBlockSource() = (parser as? com.huangder.lumibooks.util.parser.MarkdownParser)?.blockSource

    @Synchronized
    fun getRenderSession(): BookRenderSession? {
        renderSession?.let { return it }
        val source = parser as? BookRenderSource ?: return null
        return openReplacementSession(source, replacementProgram).also { renderSession = it }
    }

    private fun openReplacementSession(source: BookRenderSource, program: ReplacementProgram): BookRenderSession =
        when (source) {
            is EpubParser -> source.openRenderSession(program)
            is KindleParser -> source.openRenderSession(program)
            else -> source.openRenderSession()
        }

    @Synchronized
    private fun changeReplacementProgram(program: ReplacementProgram) {
        replacementProgram = program
        renderSession?.close()
        renderSession = null
    }

    private fun BookRenderSession?.chapterReplacement(
        chapter: Int,
        program: ReplacementProgram? = null,
        preview: String? = null
    ): ReplacementResult? = when (this) {
        is EpubRenderSession -> if (program == null) replacementResult(chapter) else replacementResult(chapter, program, preview)
        is MobiRenderSession -> if (program == null) replacementResult(chapter) else replacementResult(chapter, program, preview)
        else -> null
    }

    internal suspend fun previewReplacement(
        chapter: Int,
        rules: BookReplacementRules,
        draft: ReplacementRule
    ): ReplacementPreview? = kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
        val program = ReplacementProgram(rules.upsert(draft.copy(enabled = true)).rules)
        val state = _uiState.value
        if (state.epubComicReader) return@runInterruptible null
        val source = parser ?: return@runInterruptible null
        if (source is TxtParser) {
            return@runInterruptible program.apply(source.getChapterContent(chapter).toString(), previewRule = draft.id).preview
        }
        if (state.renderMode == EpubRenderMode.READER_LAYOUT) {
            val epub = source.epubParserOrNull
            if (epub?.isReflowableChapter(chapter) == false) return@runInterruptible null
            val text = epub?.getChapterContent(chapter, epub.contentWidth, epub.contentHeight,
                textSizePx = state.fontSize * context.resources.displayMetrics.density)
                ?: source.getChapterContent(chapter)
            return@runInterruptible program.applyToReaderText(text, txt = false, previewRule = draft.id).preview
        }
        (source as? BookRenderSource)?.let { getRenderSession().chapterReplacement(chapter, program, draft.id)?.preview }
    }

    internal suspend fun updateReplacementRules(transform: (BookReplacementRules) -> BookReplacementRules) = viewModelScope.async {
        // Closing the sheet can cancel its caller after the DataStore write has completed.
        // The reader owns applying the saved rules to the live chapter.
        replacementWrites.withLock {
            dataStoreManager.updateReplacementRules(bookId, transform)
            applyReplacementRules(dataStoreManager.replacementRules(bookId).first())
        }
    }.await()

    /** Caller holds replacementWrites, including updates observed from another reader. */
    private suspend fun applyReplacementRules(after: BookReplacementRules) {
        val before = _replacementRules.value
        val oldRules = before.rules.filter { before.enabled && it.enabled }.map { it.copy(name = "", group = "", defaultOn = false) }
        val newRules = after.rules.filter { after.enabled && it.enabled }.map { it.copy(name = "", group = "", defaultOn = false) }
        if (oldRules == newRules) {
            _replacementRules.value = after
            return
        }
        val state = _uiState.value
        val chapter = state.currentChapterIndex
        val bookLayout = state.renderMode == EpubRenderMode.BOOK_LAYOUT
        val flow = if (state.readerWritingMode.usesContinuousScroll(state.pageTransition, state.eInkModeEnabled)) {
            ReaderPositionFlow.CONTINUOUS
        } else ReaderPositionFlow.PAGED
        val visible = if (flow == ReaderPositionFlow.CONTINUOUS) {
            continuousViewportCharacter?.takeIf { it.first == chapter }?.second
        } else pageLayoutEngine.getPageLayout(chapter, state.currentPageIndex)?.startCharOffset
        val program = ReplacementProgram(newRules)
        ++progressWriteVersion
        val nextPosition = withContext(Dispatchers.IO) {
            val original = if (bookLayout) epubReplacementLocator(chapter, state.epubLocatorJson, toSource = true) else null
            val sourceOffset = if (!bookLayout) visible?.let { canvasReplacement(chapter)?.offsets?.source(it) ?: it } else null
            changeReplacementProgram(program)
            val locator = if (bookLayout) epubReplacementLocator(chapter, original, toSource = false) else null
            val displayOffset = sourceOffset?.let { canvasReplacement(chapter)?.offsets?.display(it) ?: it }
            locator to displayOffset
        }
        if (_ttsState.value.activeBookId == bookId) stopTts()
        preloadJobs.values.forEach { it.cancel() }
        preloadJobs.clear()
        preloadCache.clear()
        pageLayoutEngine.invalidateAll()
        val current = _uiState.value
        val fraction = (state.currentPageIndex.toFloat() / state.totalPages.coerceAtLeast(1)).coerceIn(0f, 0.9999f)
        _uiState.value = current.copy(
            contentRevision = current.contentRevision + 1,
            replacementRevision = current.replacementRevision + 1,
            epubLocatorJson = nextPosition.first,
            pendingPageFraction = fraction,
            pendingReaderPosition = if (!bookLayout) ReaderPositionLocator(
                chapter, fraction, flow, characterOffset = nextPosition.second
            ) else null
        )
        _replacementRules.value = after
        refreshReaderNotes(_notes.value)
    }

    private val replacementWrites = kotlinx.coroutines.sync.Mutex()

    private fun epubReplacementLocator(chapter: Int, raw: String?, toSource: Boolean): String? {
        if (raw == null || !replacementProgram.active) return raw
        return getRenderSession().chapterReplacement(chapter)?.projectLocator(raw, toSource) ?: raw
    }

    private fun canvasReplacement(chapter: Int): ReplacementResult? {
        val program = replacementProgram
        if (!program.active) return null
        var result: ReplacementResult? = null
        buildChapterText(chapter, null, null, frameworkDrawsText = false,
            trackReplacement = { result = it })
        return result
    }

    private fun displayCharacterOffset(chapter: Int, offset: Int, txtDecodedOffset: Boolean = false): Int {
        val result = canvasReplacement(chapter)
        val decoded = if (txtDecodedOffset) (parser as? TxtParser)?.getChapterContent(chapter) else null
        val readerText = decoded?.let { result?.source ?: getChapterText(chapter) }
        val original = if (decoded != null && readerText != null) {
            mapReaderTxtOffsetToSource(readerText, decoded, offset)
        } else offset
        return result?.offsets?.display(original) ?: original
    }

    internal suspend fun displayedBookmark(bookmark: Bookmark): Bookmark = withContext(Dispatchers.IO) {
        if (!replacementProgram.active) return@withContext bookmark
        val chapter = bookmark.chapterIndex
        if (_uiState.value.renderMode == EpubRenderMode.BOOK_LAYOUT) {
            bookmark.copy(locatorJson = epubReplacementLocator(chapter, bookmark.locatorJson, toSource = false))
        } else {
            val offset = bookmark.characterOffset ?: return@withContext bookmark
            bookmark.copy(position = bookmarkPositionForCharacterOffset(displayCharacterOffset(chapter, offset)))
        }
    }

    private fun canvasReplacement(chapter: Int, source: CharSequence, program: ReplacementProgram): ReplacementResult? {
        val state = _uiState.value
        if (!program.active || !state.book?.format.supportsReplacementRules() || state.epubComicReader ||
            parser.epubParserOrNull?.isReflowableChapter(chapter) == false) return null
        val key = CanvasReplacementKey(program, chapter, source.toString())
        return canvasReplacements.get(key) ?: program.applyToReaderText(source, state.book?.format == BookFormat.TXT)
            .also { canvasReplacements.put(key, it) }
    }

    private fun noteInOriginalText(note: Note, webSelection: Boolean): Note {
        val replacement = canvasReplacement(note.chapterIndex) ?: return note
        val start = replacement.offsets.source(note.startPosition).coerceIn(0, replacement.source.length)
        val end = replacement.offsets.source(note.endPosition, end = true).coerceIn(start, replacement.source.length)
        val exact = replacement.source.substring(start, end.coerceAtLeast(start))
        val web = if (webSelection) getRenderSession().chapterReplacement(note.chapterIndex) else null
        val rawStart = readerLocatorCharacter(note.startLocatorJson)
        val rawEnd = readerLocatorCharacter(note.endLocatorJson)
        val webRange = if (rawStart != null && rawEnd != null) rawStart until rawEnd else null
        val locators = if (web != null && webRange != null) {
            web.projectLocator(note.startLocatorJson, true, selection = webRange) to
                web.projectLocator(note.endLocatorJson, true, end = true, selection = webRange)
        } else createHighlightLocatorPair(replacement.source, start, end.coerceAtLeast(start), exact)
        return note.copy(startPosition = start, endPosition = end,
            startLocatorJson = locators.first, endLocatorJson = locators.second)
    }

    private fun ReplacementResult.projectNote(note: Note, web: Boolean): Note? {
        val startLocator = note.startLocatorJson
        val endLocator = note.endLocatorJson
        val rawStart = if (web) readerLocatorCharacter(startLocator) else null
        val rawEnd = if (web) readerLocatorCharacter(endLocator) else null
        val existing = if (rawStart == null || rawEnd == null) resolveReaderNote(note, source) else null
        val start = (rawStart ?: existing?.startPosition ?: note.startPosition).coerceIn(0, source.length)
        val end = (rawEnd ?: existing?.endPosition ?: note.endPosition).coerceIn(start, source.length)
        val startDisplay = offsets.display(start).coerceIn(0, display.length)
        val endDisplay = offsets.display(end, end = true).coerceIn(startDisplay, display.length)
        if (end > start && startDisplay == endDisplay) return null
        val exact = display.substring(startDisplay, endDisplay)
        val href = if (web) getRenderSession()?.chapterHref(note.chapterIndex) else null
        val locators = createHighlightLocatorPair(display, startDisplay, endDisplay, exact, href)
        return note.copy(startPosition = startDisplay, endPosition = endDisplay, selectedText = exact,
            startLocatorJson = locators.first, endLocatorJson = locators.second)
    }

    private fun resolveReplacementBookLayoutNotes(notes: List<Note>): List<Note> {
        if (notes.isEmpty() || !replacementProgram.active) return notes
        val session = getRenderSession() ?: return notes
        val chapters = mutableMapOf<Int, ReplacementResult?>()
        return notes.mapNotNull { note ->
            if (note.isStale || isEpubComicInk(note.type)) return@mapNotNull null
            val result = chapters.getOrPut(note.chapterIndex) { session.chapterReplacement(note.chapterIndex) }
            if (result == null || !result.offsets.changed) note else result.projectNote(note, web = true)
        }
    }

    fun dismissEpubLayoutHint(doNotShowAgain: Boolean = false) {
        if (!_uiState.value.showEpubLayoutHint) return
        _uiState.value = _uiState.value.copy(showEpubLayoutHint = false)
        viewModelScope.launch {
            dataStoreManager.markEpubLayoutHintShown(bookId, doNotShowAgain)
        }
    }

    fun hideEpubLayoutHint() {
        _uiState.value = _uiState.value.copy(showEpubLayoutHint = false)
    }

    fun dismissMobiLayoutHint(doNotShowAgain: Boolean = false) {
        if (!_uiState.value.showMobiLayoutHint) return
        _uiState.value = _uiState.value.copy(showMobiLayoutHint = false)
        viewModelScope.launch {
            dataStoreManager.markMobiLayoutHintShown(bookId, doNotShowAgain)
        }
    }

    fun hideMobiLayoutHint() {
        _uiState.value = _uiState.value.copy(showMobiLayoutHint = false)
    }

    fun dismissTxtEncodingHint(doNotShowAgain: Boolean = false) {
        if (!_uiState.value.showTxtEncodingHint) return
        _uiState.value = _uiState.value.copy(showTxtEncodingHint = false)
        viewModelScope.launch {
            dataStoreManager.markTxtEncodingHintShown(bookId, doNotShowAgain)
        }
    }

    fun hideTxtEncodingHint() {
        _uiState.value = _uiState.value.copy(showTxtEncodingHint = false)
    }

    fun saveTxtEncoding(encoding: TxtEncoding) {
        val txtParser = parser as? TxtParser ?: return
        val state = _uiState.value
        val book = state.book ?: return
        if (state.isTxtEncodingChanging || state.txtEncoding == encoding) return

        viewModelScope.launch {
            val previousEncoding = state.txtEncoding
            _uiState.value = state.copy(isTxtEncodingChanging = true, pageReady = false)
            try {
                txtParser.selectedEncoding = encoding
                val content = withContext(Dispatchers.IO) { txtParser.parse(book.filePath) }
                val chapterTitles = content.chapters.map { it.title }
                val chapterCount = chapterTitles.size
                require(chapterCount > 0) { context.getString(R.string.error_txt_no_chapters) }
                val restoredChapter = state.currentChapterIndex.coerceIn(0, chapterCount - 1)
                val pageFraction = if (state.totalPages > 0) {
                    state.currentPageIndex.toFloat() / state.totalPages
                } else {
                    state.pendingPageFraction
                }.coerceIn(0f, 0.9999f)

                dataStoreManager.saveTxtEncoding(bookId, encoding.storageValue)
                preloadCache.clear()
                pageLayoutEngine.invalidateAll()
                _uiState.value = _uiState.value.copy(
                    chapterCount = chapterCount,
                    chapterTitles = chapterTitles,
                    tocEntries = content.tocEntries.ifEmpty {
                        chapterTitles.mapIndexed { index, title ->
                            com.huangder.lumibooks.util.parser.TocEntry(title, 1, index)
                        }
                    },
                    currentChapterIndex = restoredChapter,
                    currentPageIndex = 0,
                    totalPages = 0,
                    rightPageIndex = null,
                    rightChapterIndex = null,
                    rightChapterTotalPages = null,
                    pendingPageFraction = pageFraction,
                    pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
                    pendingReaderPosition = null,
                    txtEncoding = encoding,
                    txtActiveCharsetName = txtParser.activeCharsetName,
                    isTxtEncodingChanging = false,
                    contentRevision = _uiState.value.contentRevision + 1
                )
                loadChapterContent()
                preloadAdjacentChapters()
                saveProgress()
            } catch (error: Exception) {
                txtParser.selectedEncoding = previousEncoding
                runCatching { withContext(Dispatchers.IO) { txtParser.parse(book.filePath) } }
                _uiState.value = _uiState.value.copy(
                    isTxtEncodingChanging = false,
                    pageReady = true,
                    error = error.message
                )
            }
        }
    }

    private var nativeComicAnchor: ContinuousViewportAnchor? = null
    internal fun onNativeComicAnchor(anchor: ContinuousViewportAnchor?, revision: Long) {
        if (!textCallbacksBlocked && revision == _uiState.value.contentRevision) nativeComicAnchor = anchor
    }

    private var epubComicJob: Job? = null
    private var pendingComicIndex: EpubComicIndex? = null
    private var comicSwitchCommitting = false
    private val textCallbacksBlocked: Boolean
        get() = externalPositionReloading || _uiState.value.epubComicReader || comicSwitchCommitting

    fun requestEpubComicReader() {
        val book = _uiState.value.book ?: return
        if (!book.format.supportsEpubFeatures || book.format.isWord || _uiState.value.epubComicReader || epubComicJob?.isActive == true) return
        _uiState.value = _uiState.value.copy(epubComicPreparing = true, epubComicError = null)
        epubComicJob = viewModelScope.launch {
            try {
                val index = prepareComicIndex(book)
                pendingComicIndex = index
                _uiState.value = _uiState.value.copy(epubComicPreparing = false)
                if (index.hasOmittedContent) {
                    _uiState.value = _uiState.value.copy(epubComicConfirmation = true)
                } else enterComicReader(index)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(epubComicPreparing = false,
                    epubComicError = context.getString(R.string.epub_comic_open_failed))
            }
        }
    }

    private suspend fun prepareComicIndex(book: Book): EpubComicIndex = withContext(Dispatchers.IO) {
        val index = EpubComicArchive.index(context, book.filePath)
        require(index.pages.isNotEmpty()) { "No comic images" }
        CbzPageDecoder(EpubComicArchive.open(context, book.filePath, index)).use { decoder ->
            require(index.pages.indices.any { page ->
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                decoder.dimensions(page) != null
            }) { "No readable comic images" }
        }
        index
    }

    fun cancelEpubComicSwitch() {
        if (comicSwitchCommitting) return
        epubComicJob?.cancel()
        epubComicJob = null
        pendingComicIndex = null
        _uiState.value = _uiState.value.copy(epubComicPreparing = false, epubComicConfirmation = false, epubComicError = null)
    }

    fun confirmEpubComicSwitch() {
        val index = pendingComicIndex ?: return
        _uiState.value = _uiState.value.copy(epubComicConfirmation = false)
        epubComicJob = viewModelScope.launch { enterComicReader(index) }
    }

    private suspend fun enterComicReader(index: EpubComicIndex) {
        if (comicSwitchCommitting) return
        comicSwitchCommitting = true
        try {
            stopTts()
            continuousProgressJob?.cancel()
            ++progressWriteVersion
            val state = _uiState.value
            val book = state.book ?: return
            progressWriteMutex.withLock { saveProgressFor(state) }
            val saved = comicPositionFromLocator(state.epubLocatorJson)
                ?: comicPositionFromLocator(book.locatorJson)?.takeIf { it.chapterIndex == state.currentChapterIndex }
            val continuous = state.readerWritingMode.usesContinuousScroll(state.pageTransition, state.eInkModeEnabled)
            val liveAnchor = nativeComicAnchor?.takeIf { continuous && it.chapter == state.currentChapterIndex }
            val nativeImagePage = if (state.renderMode == EpubRenderMode.READER_LAYOUT) withContext(Dispatchers.IO) {
                val text = getChapterText(state.currentChapterIndex) as? Spanned
                val offset = liveAnchor?.character ?: pageLayoutEngine.getPageLayout(state.currentChapterIndex, state.currentPageIndex)?.startCharOffset
                if (text != null && offset != null) {
                    val images = text.getSpans(0, text.length, android.text.style.ImageSpan::class.java).sortedBy { text.getSpanStart(it) }
                    val ordinal = liveAnchor?.imageIndex ?: images.indexOfFirst { text.getSpanEnd(it) > offset }
                    index.pages.indices.filter { index.pages[it].chapterIndex == state.currentChapterIndex }
                        .takeIf { it.size == images.size }?.getOrNull(ordinal)
                } else null
            } else null
            val page = saved?.let(index::find) ?: nativeImagePage ?: index.pageForChapter(state.currentChapterIndex)
            val position = EpubComicPosition.fromPage(index.pages[page],
                if (nativeImagePage != null) liveAnchor?.imageFraction ?: 0f else saved?.scrollFraction ?: 0f)
            dataStoreManager.saveEpubComicReader(book.id, true)
            val direction = dataStoreManager.cbzReadingDirection(book.id).first()
                ?: if (index.rightToLeft) "rtl" else "ltr"
            _uiState.value = state.copy(epubComicReader = true, epubComicIndex = index,
                epubComicPosition = position, epubComicPreparing = false, epubComicConfirmation = false,
                isLoading = false, pageReady = true, cbzReadingDirection = direction,
                book = book.copy(readingProgress = index.textProgress(page, position.scrollFraction), locatorJson = position.encode()),
                contentRevision = state.contentRevision + 1)
            pendingComicIndex = null
            comicSwitchCommitting = false
            progressWriteMutex.withLock { saveProgressFor(_uiState.value) }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            _uiState.value = _uiState.value.copy(epubComicPreparing = false,
                epubComicError = context.getString(R.string.epub_comic_open_failed))
        } finally { comicSwitchCommitting = false }
    }

    private suspend fun restoreComicReaderOnOpen(enabled: Boolean) {
        val state = _uiState.value
        val book = state.book ?: return
        if (!book.format.supportsEpubFeatures || book.format.isWord) return
        val saved = comicPositionFromLocator(book.locatorJson)
        if (!enabled) {
            if (saved != null) applyTextComicPosition(saved)
            return
        }
        try {
            val index = prepareComicIndex(book)
            val page = saved?.let(index::restore) ?: index.pageForChapter(state.currentChapterIndex)
            val position = EpubComicPosition.fromPage(index.pages[page], saved?.scrollFraction ?: 0f)
            val direction = dataStoreManager.cbzReadingDirection(book.id).first()
                ?: if (index.rightToLeft) "rtl" else "ltr"
            _uiState.value = state.copy(epubComicReader = true, epubComicIndex = index,
                epubComicPosition = position, isLoading = false, pageReady = true,
                cbzReadingDirection = direction,
                book = book.copy(readingProgress = index.textProgress(page, position.scrollFraction), locatorJson = position.encode()))
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
        } catch (error: Exception) {
            dataStoreManager.saveEpubComicReader(book.id, false)
            if (saved != null) applyTextComicPosition(saved)
            _uiState.value = _uiState.value.copy(epubComicError = context.getString(R.string.epub_comic_open_failed))
        }
    }

    private fun applyTextComicPosition(position: EpubComicPosition) {
        val state = _uiState.value
        val book = state.book ?: return
        val chapter = position.chapterIndex.coerceIn(0, (state.chapterCount - 1).coerceAtLeast(0))
        val locator = epubTextLocator(position.copy(chapterIndex = chapter), state.renderMode).let { json ->
            if (state.renderMode == EpubRenderMode.BOOK_LAYOUT) {
                val href = runCatching { getRenderSession()?.chapterHref(chapter) }.getOrNull()
                if (href != null) org.json.JSONObject(json).put("href", href).toString() else json
            } else json
        }
        _uiState.value = state.copy(epubComicReader = false, epubComicIndex = null,
            epubComicPosition = null, currentChapterIndex = chapter, currentPageIndex = 0,
            totalPages = 0, rightPageIndex = null, rightChapterIndex = null,
            rightChapterTotalPages = null,
            pendingPageFraction = 0f, pendingReaderPosition = ReaderPositionLocator.fromJson(locator),
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            epubLocatorJson = locator.takeIf { state.renderMode == EpubRenderMode.BOOK_LAYOUT },
            book = book.copy(locatorJson = locator), pageReady = false, isLoading = false,
            contentRevision = state.contentRevision + 1)
    }

    fun switchBackFromEpubComicReader() {
        if (!_uiState.value.epubComicReader || comicSwitchCommitting) return
        comicSwitchCommitting = true
        epubComicJob = viewModelScope.launch {
            try {
                stopTts()
                ++progressWriteVersion
                progressWriteMutex.withLock { saveProgressFor(_uiState.value) }
                val position = _uiState.value.epubComicPosition ?: return@launch
                if (_uiState.value.renderMode == EpubRenderMode.BOOK_LAYOUT) withContext(Dispatchers.IO) { getRenderSession() }
                dataStoreManager.saveEpubComicReader(bookId, false)
                applyTextComicPosition(position)
                comicSwitchCommitting = false
                progressWriteMutex.withLock {
                    val book = _uiState.value.book ?: return@withLock
                    persistRecoveryPosition(book, ReaderCacheRecoveryPosition(book.readingProgress, book.locatorJson))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(epubComicError = context.getString(R.string.epub_comic_switch_failed))
            } finally { comicSwitchCommitting = false }
        }
    }

    suspend fun flushEpubComicProgress() {
        if (!_uiState.value.epubComicReader) return
        ++progressWriteVersion
        progressWriteMutex.withLock { saveProgressFor(_uiState.value) }
    }

    fun onEpubComicPageVisible(page: Int, fraction: Float, revision: Long, paged: Boolean = false) {
        val state = _uiState.value
        if (!state.epubComicReader || comicSwitchCommitting || revision != state.contentRevision) return
        val index = state.epubComicIndex ?: return
        val item = index.pages.getOrNull(page) ?: return
        val position = EpubComicPosition.fromPage(item, fraction)
        val progress = index.textProgress(page, if (paged) 1f else fraction)
        if (position == state.epubComicPosition && state.book?.readingProgress == progress) return
        _uiState.value = state.copy(epubComicPosition = position,
            book = state.book?.copy(readingProgress = progress, locatorJson = position.encode()))
        scheduleProgressSave()
    }

    fun saveRenderMode(mode: EpubRenderMode) {
        if (_uiState.value.book?.format == BookFormat.MARKDOWN) return
        val state = _uiState.value
        if (state.book?.format?.isWord == true && mode == EpubRenderMode.BOOK_LAYOUT && !wordWebViewAvailable) return
        val format = state.book?.format?.name
        if (!readerFormatSupportsBookLayout(format)) return
        if (state.renderMode == mode) return
        val chapterProgression = if (state.totalPages > 0) {
            state.currentPageIndex.toFloat() / state.totalPages
        } else {
            state.pendingPageFraction
        }.coerceIn(0f, 1f)
        saveProgress()
        autoReadingViewportPosition = null
        val nextLayout = readerLayoutTargetFor(format, mode)
        val nextSuiteId = ReaderThemeSuites.resolveActiveId(
            suites = state.readerThemeSuites,
            requestedId = state.activeThemeSuiteIdFor(nextLayout),
            layout = nextLayout
        )
        val nextSuite = state.readerThemeSuites
            .firstOrNull { it.id == nextSuiteId }
        val switched = state.copy(
            renderMode = mode,
            activeReaderThemeSuiteId = nextSuiteId,
            currentPageIndex = 0,
            totalPages = 0,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null,
            pageReady = false,
            isEpubChapterHandoffInProgress = false,
            isLoading = state.isLoading,
            pendingPageFraction = chapterProgression,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null,
            epubLocatorJson = null
        )
        // Each layout keeps its own typography/background; mirror the newly
        // active bucket into the flat reader fields right away.
        _uiState.value = nextSuite
            ?.let { switched.withReaderThemeSettings(it.settingsFor(nextLayout, switched.themeEditingDark)) }
            ?: switched
        viewModelScope.launch {
            runCatching {
                dataStoreManager.saveRenderMode(bookId, mode)
                if (mode == EpubRenderMode.BOOK_LAYOUT && renderSession == null) {
                    withContext(Dispatchers.IO) { getRenderSession() }
                }
            }.onFailure { error ->
                android.util.Log.e("ReaderViewModel", "Failed to change render mode", error)
                DiagnosticLoggerRegistry.logger?.log(
                    category = "reader",
                    event = "render_mode_change_failed",
                    level = DiagnosticLevel.ERROR,
                    throwable = error
                )
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    pageReady = true,
                    error = error.localizedMessage ?: "EPUB ????????"
                )
            }
        }
    }

    fun fallbackFromUnsupportedEpubWebView() {
        val state = _uiState.value
        val format = state.book?.format?.name
        if ((!readerFormatSupportsEpubFeatures(format)) || state.renderMode != EpubRenderMode.BOOK_LAYOUT) return
        val chapterProgression = if (state.totalPages > 0) {
            state.currentPageIndex.toFloat() / state.totalPages
        } else {
            state.pendingPageFraction
        }.coerceIn(0f, 1f)
        _uiState.value = state.copy(
            renderMode = EpubRenderMode.READER_LAYOUT,
            currentPageIndex = 0,
            totalPages = 0,
            pageReady = false,
            isEpubChapterHandoffInProgress = false,
            isLoading = true,
            pendingPageFraction = chapterProgression,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null,
            epubLocatorJson = null
        )
    }

    fun onEpubPageReady(pageIndex: Int, pageCount: Int, locatorJson: String?,
        origin: com.huangder.lumibooks.tts.TtsPageChangeOrigin? = null) {
        if (textCallbacksBlocked) return
        val previous = _uiState.value
        _uiState.value = previous.copy(
            currentPageIndex = pageIndex.coerceAtLeast(0),
            totalPages = pageCount.coerceAtLeast(1),
            pageReady = true,
            isEpubChapterHandoffInProgress = false,
            isLoading = false,
            // 没有新锚点时不要沿用旧锚点，否则退出时会把上一页的位置存进进度。
            epubLocatorJson = retainedEpubLocator(
                previous = previous.epubLocatorJson,
                incoming = locatorJson,
                chapterChanged = false,
                pageChanged = previous.currentPageIndex != pageIndex.coerceAtLeast(0)
            ),
            pendingPageFraction = 0f,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        ReaderOpenPerformance.updateState(
            bookId = bookId,
            phase = "epub_page_ready",
            isLoading = false,
            pageReady = true,
            chapterIndex = _uiState.value.currentChapterIndex,
            pageIndex = pageIndex,
            totalPages = pageCount,
            event = "renderer_page_ready"
        )
        updateMarkdownTocPosition(locatorJson)
        val chapter = _uiState.value.currentChapterIndex
        notifyTtsPageVisible(chapter, pageIndex, origin ?: ttsPageChangeOriginFor(chapter, pageIndex))
        if (previous.book?.format == BookFormat.MARKDOWN) scheduleProgressSave() else saveProgress()
    }

    fun onEpubPageCommitted(
        chapterIndex: Int,
        pageIndex: Int,
        pageCount: Int,
        locatorJson: String?,
        origin: com.huangder.lumibooks.tts.TtsPageChangeOrigin = ttsPageChangeOriginFor(chapterIndex, pageIndex)
    ) {
        if (textCallbacksBlocked) return
        val previousState = _uiState.value
        val chapterChanged = previousState.currentChapterIndex != chapterIndex
        val normalizedPageIndex = pageIndex.coerceAtLeast(0)
        _uiState.value = previousState.copy(
            currentChapterIndex = chapterIndex,
            currentPageIndex = normalizedPageIndex,
            totalPages = pageCount.coerceAtLeast(1),
            pageReady = true,
            isEpubChapterHandoffInProgress = false,
            isLoading = false,
            epubLocatorJson = retainedEpubLocator(
                previous = previousState.epubLocatorJson,
                incoming = locatorJson,
                chapterChanged = chapterChanged,
                pageChanged = previousState.currentPageIndex != normalizedPageIndex
            ),
            pendingPageFraction = 0f,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        ReaderOpenPerformance.updateState(
            bookId = bookId,
            phase = "epub_page_committed",
            isLoading = false,
            pageReady = true,
            chapterIndex = chapterIndex,
            pageIndex = pageIndex,
            totalPages = pageCount,
            event = "renderer_page_ready"
        )
        updateMarkdownTocPosition(locatorJson)
        notifyTtsPageVisible(chapterIndex, pageIndex, origin)
        if (chapterChanged) preloadAdjacentChapters()
        saveProgress()
    }

    fun onEpubChapterTurn(direction: Int) {
        val state = _uiState.value
        val target = epubChapterTurnTarget(
            currentChapterIndex = state.currentChapterIndex,
            chapterCount = state.chapterCount,
            direction = direction
        ) ?: return
        _uiState.value = state.copy(
            currentChapterIndex = target.chapterIndex,
            currentPageIndex = 0,
            totalPages = 0,
            pageReady = false,
            isEpubChapterHandoffInProgress = true,
            isLoading = true,
            epubLocatorJson = null,
            pendingPageFraction = target.chapterFraction,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        preloadAdjacentChapters()
    }

    fun saveOptimizeLayout(enabled: Boolean) {
        // 开启"优化排版"时，自动关闭"使用书籍CSS"
        val newUseEpubCss = if (enabled) false else _uiState.value.useEpubCss
        _uiState.value = _uiState.value.copy(optimizeLayout = enabled, useEpubCss = newUseEpubCss)
        parser?.useEpubCss = newUseEpubCss
        viewModelScope.launch {
            dataStoreManager.saveOptimizeLayout(bookId, enabled)
            if (enabled) dataStoreManager.saveUseEpubCss(bookId, false)
            parser?.clearHtmlCache()
            preloadCache.clear()  // 清空 ViewModel 预加载缓存
            loadChapterContent()
        }
    }

    fun saveUseEpubCss(enabled: Boolean) {
        // 开启"使用书籍CSS"时，自动关闭"优化排版"
        val newOptimize = if (enabled) false else _uiState.value.optimizeLayout
        _uiState.value = _uiState.value.copy(useEpubCss = enabled, optimizeLayout = newOptimize)
        parser?.useEpubCss = enabled
        viewModelScope.launch {
            dataStoreManager.saveUseEpubCss(bookId, enabled)
            if (enabled) dataStoreManager.saveOptimizeLayout(bookId, false)
            parser?.clearHtmlCache()
            preloadCache.clear()
            loadChapterContent()
        }
    }

    fun saveChineseMode(mode: String) {
        _uiState.value = _uiState.value.copy(chineseMode = mode)
        viewModelScope.launch {
            dataStoreManager.saveChineseMode(mode)
            // 简繁模式变更需要重新加载当前页（清缓存）
            loadChapterContent()
        }
    }

    fun savePageTransition(
        mode: String,
        visibleAnchor: com.huangder.lumibooks.ui.reader.engine.ReaderTextAnchor? = null
    ) {
        val normalizedMode = ReaderPageTransition.normalizeKey(mode)
        if (_uiState.value.eInkModeEnabled && !ReaderPageTransition.isAvailableInEInk(normalizedMode)) return
        val state = _uiState.value
        updateReaderFlow(
            state,
            state.copy(preferredPageTransition = normalizedMode, autoReadingActive = false),
            visibleAnchor
        )
        viewModelScope.launch {
            dataStoreManager.savePageTransition(normalizedMode)
        }
    }

    fun setAutoReadingActive(
        active: Boolean,
        visibleAnchor: com.huangder.lumibooks.ui.reader.engine.ReaderTextAnchor? = null
    ) {
        val state = _uiState.value
        if (state.autoReadingActive == active || (active && state.eInkModeEnabled)) return
        updateReaderFlow(state, state.copy(autoReadingActive = active), visibleAnchor)
    }

    internal fun stopEpubAutoReading(position: EpubReadingPosition?) {
        val state = _uiState.value
        if (!state.autoReadingActive) return
        if (position != null && position.chapterIndex == state.currentChapterIndex) {
            onEpubPageReady(position.pageIndex, position.pageCount, position.locatorJson)
        }
        setAutoReadingActive(false)
    }

    private fun updateReaderFlow(
        state: ReaderUiState,
        updated: ReaderUiState,
        visibleAnchor: com.huangder.lumibooks.ui.reader.engine.ReaderTextAnchor? = null
    ) {
        val wasContinuous = state.readerWritingMode.usesContinuousScroll(
            state.pageTransition, state.eInkModeEnabled
        )
        val isContinuous = updated.readerWritingMode.usesContinuousScroll(
            updated.pageTransition, updated.eInkModeEnabled
        )
        val livePosition = autoReadingViewportPosition.takeIf {
            state.autoReadingActive && !updated.autoReadingActive &&
                !hasPendingReaderRestore(state.pendingReaderPosition, state.pendingPageFraction)
        }
        if (livePosition != null) saveProgress()
        if (state.autoReadingActive != updated.autoReadingActive) autoReadingViewportPosition = null
        if (wasContinuous == isContinuous) {
            val destination = livePosition?.let { updated.withContinuousViewport(it) } ?: updated
            _uiState.value = destination.copy(
                markdownPaginationReady = updated.markdownPaginationReady &&
                    state.pageTransition == updated.pageTransition
            )
            return
        }
        val destination = if (isContinuous) ReaderPositionFlow.CONTINUOUS else ReaderPositionFlow.PAGED
        val supportsBookLayout = readerFormatSupportsBookLayout(state.book?.format?.name)
        val readerLayout = state.useNewEngine &&
            !(supportsBookLayout && state.renderMode == EpubRenderMode.BOOK_LAYOUT)
        val position = positionForReaderFlowChange(
            chapterIndex = state.currentChapterIndex,
            pageIndex = state.currentPageIndex,
            pageCount = state.totalPages,
            pendingPosition = state.pendingReaderPosition,
            pendingFraction = state.pendingPageFraction,
            characterOffset = when {
                !readerLayout -> null
                wasContinuous -> continuousViewportCharacter
                    ?.takeIf { it.first == state.currentChapterIndex }?.second
                else -> pageLayoutEngine.getPageLayout(
                    state.currentChapterIndex, state.currentPageIndex
                )?.startCharOffset
            },
            destination = destination,
            livePosition = livePosition
        ).let { pending ->
            if (readerLayout && state.pendingReaderPosition == null && livePosition == null && visibleAnchor != null) {
                pending.copy(chapterIndex = visibleAnchor.chapterIndex, characterOffset = visibleAnchor.characterOffset)
            } else pending
        }
        _uiState.value = updated.copy(
            markdownPaginationReady = false,
            currentChapterIndex = position.chapterIndex,
            currentPageIndex = 0,
            totalPages = 0,
            pendingPageFraction = position.chapterFraction,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = position.takeIf { readerLayout },
            pageReady = false
        )
    }

    fun saveReaderDisplayMode(mode: String) {
        if (_uiState.value.eInkModeEnabled) return
        _uiState.value = _uiState.value.copy(readerDisplayMode = mode)
        viewModelScope.launch {
            dataStoreManager.saveDisplayMode(mode)
        }
    }

    fun saveReaderWritingMode(mode: ReaderWritingMode) {
        val state = _uiState.value
        if (!state.useNewEngine) return
        updateReaderFlow(state, state.copy(preferredReaderWritingMode = mode, autoReadingActive = false))
        viewModelScope.launch {
            dataStoreManager.saveReaderWritingMode(bookId, mode)
        }
    }

    fun togglePdfPageMode() {
        if (_uiState.value.eInkModeEnabled) return
        val nextMode = PdfPageMode.fromKey(_uiState.value.pdfPageMode).next().key
        _uiState.value = _uiState.value.copy(pdfPageMode = nextMode)
        viewModelScope.launch { dataStoreManager.savePdfPageMode(nextMode) }
    }

    /** CBZ 翻页方向：按书切换并记住；未设置过时交给 ComicInfo.xml 决定。 */
    fun toggleCbzReadingDirection() {
        val book = _uiState.value.book ?: return
        if (book.format.name != "CBZ" && !_uiState.value.epubComicReader) return
        val next = com.huangder.lumibooks.domain.model.CbzReadingDirection
            .fromKey(_uiState.value.cbzReadingDirection)
            ?.next()
            ?: com.huangder.lumibooks.domain.model.CbzReadingDirection.RIGHT_TO_LEFT
        _uiState.value = _uiState.value.copy(cbzReadingDirection = next.key)
        viewModelScope.launch { dataStoreManager.saveCbzReadingDirection(book.id, next.key) }
    }

    /** 漫画双页对开跟随全局阅读设置，从阅读器内直接切换。 */
    fun setTwoPageSpreadEnabled(enabled: Boolean) {
        if (_uiState.value.twoPageSpreadEnabled == enabled) return
        _uiState.value = _uiState.value.copy(twoPageSpreadEnabled = enabled)
        viewModelScope.launch { dataStoreManager.saveTwoPageSpreadEnabled(enabled) }
    }

    /** 栅格页面解码清晰度：正常 → 高清 → 原图 → 正常，全局生效并记住。 */
    fun togglePageRenderMode() {
        val next = com.huangder.lumibooks.domain.model.PageRenderMode
            .fromKey(_uiState.value.pageRenderMode)
            .next()
            .key
        _uiState.value = _uiState.value.copy(pageRenderMode = next)
        viewModelScope.launch { dataStoreManager.savePageRenderMode(next) }
    }

    /** Locks or unlocks the current PDF/CBZ zoom ratio for this book. */
    fun setRasterZoomLocked(locked: Boolean, scale: Float) {
        val normalizedScale = scale.coerceIn(1f, 5f)
        _uiState.value = _uiState.value.copy(
            rasterZoomLocked = locked,
            rasterZoomScale = normalizedScale
        )
        viewModelScope.launch {
            dataStoreManager.saveRasterZoom(bookId, locked, normalizedScale)
        }
    }

    /** Applies a built-in or user TXT TOC rule and keeps the reader near its old byte anchor. */
    fun saveTxtTocRuleSelection(ruleId: String?) {
        val txtParser = parser as? TxtParser ?: return
        val state = _uiState.value
        val book = state.book ?: return
        if (state.isTxtTocChanging) return
        viewModelScope.launch {
            val previousId = state.txtTocRuleId
            val previousRule = txtParser.selectedTocRule
            val oldRange = txtParser.getChapterByteRange(state.currentChapterIndex)
            val oldFraction = if (state.totalPages > 0) {
                state.currentPageIndex.toFloat() / state.totalPages.toFloat()
            } else state.pendingPageFraction
            val oldAnchor = oldRange?.let { (start, end) ->
                start + ((end - start).coerceAtLeast(0L) * oldFraction.coerceIn(0f, 1f)).toLong()
            }
            val oldBookmarks = readingRepository.getBookmarksByBookId(book.id).first()
            val oldNotes = readingRepository.getNotesByBookId(book.id).first()
            val bookmarkAnchors = oldBookmarks.mapNotNull { bookmark ->
                val offset = bookmark.characterOffset ?: 0
                txtParser.characterOffsetToByte(bookmark.chapterIndex, offset)?.let { bookmark to it }
            }
            val noteAnchors = oldNotes.mapNotNull { note ->
                val start = txtParser.characterOffsetToByte(note.chapterIndex, note.startPosition) ?: return@mapNotNull null
                val end = txtParser.characterOffsetToByte(note.chapterIndex, note.endPosition, endBias = true) ?: start
                note to (start to end.coerceAtLeast(start))
            }
            val sourceFile = File(book.filePath).takeIf { it.isFile }
            val sourceLengthBefore = sourceFile?.length()
            val sourceModifiedBefore = sourceFile?.lastModified()
            if (sourceFile != null &&
                (sourceFile.length() != sourceLengthBefore || sourceFile.lastModified() != sourceModifiedBefore)
            ) {
                error("TXT source changed while preparing annotation migration")
            }
            _uiState.value = state.copy(isTxtTocChanging = true, pageReady = false)
            try {
                dataStoreManager.saveTxtTocRuleSelection(book.id, ruleId)
                val resolvedRule = dataStoreManager.resolveTxtTocRule(book.id)
                val effectiveRuleId = if (
                    !ruleId.isNullOrBlank() && ruleId != "auto" && resolvedRule == null
                ) {
                    dataStoreManager.saveTxtTocRuleSelection(book.id, null)
                    "auto"
                } else {
                    ruleId?.takeIf { it.isNotBlank() } ?: "auto"
                }
                txtParser.selectedTocRule = resolvedRule
                val content = withContext(Dispatchers.IO) { txtParser.parse(book.filePath) }
                if (sourceFile != null &&
                    (sourceFile.length() != sourceLengthBefore || sourceFile.lastModified() != sourceModifiedBefore)
                ) {
                    error("TXT source changed while migrating annotations")
                }
                require(content.chapters.isNotEmpty()) { context.getString(R.string.error_txt_no_chapters) }
                val bookmarkUpdates = bookmarkAnchors.mapNotNull { (bookmark, anchor) ->
                    txtParser.byteToCharacterPosition(anchor)?.let { (chapter, offset) ->
                        bookmark.copy(
                            chapterIndex = chapter,
                            position = bookmarkPositionForCharacterOffset(offset)
                        )
                    }
                }
                val noteUpdates = mutableListOf<Note>()
                val noteInserts = mutableListOf<Note>()
                noteAnchors.forEach { (note, range) ->
                    val startPosition = txtParser.byteToCharacterPosition(range.first) ?: return@forEach
                    val endPosition = txtParser.byteToCharacterPosition(range.second) ?: startPosition
                    if (startPosition.first == endPosition.first) {
                        noteUpdates += note.copy(
                            chapterIndex = startPosition.first,
                            startPosition = startPosition.second,
                            endPosition = endPosition.second.coerceAtLeast(startPosition.second)
                        )
                    } else {
                        var firstFragment = true
                        for (chapter in startPosition.first..endPosition.first) {
                            val chapterRange = txtParser.getChapterByteRange(chapter) ?: continue
                            val fragmentStart = if (chapter == startPosition.first) range.first else chapterRange.first
                            val fragmentEnd = if (chapter == endPosition.first) range.second else chapterRange.second
                            if (fragmentEnd <= fragmentStart) continue
                            val mappedStart = txtParser.byteToCharacterPosition(fragmentStart) ?: continue
                            val mappedEnd = txtParser.byteToCharacterPosition(fragmentEnd) ?: mappedStart
                            val relativeStart = (((fragmentStart - range.first).toDouble() / (range.second - range.first).coerceAtLeast(1L)) * note.selectedText.length)
                                .toInt().coerceIn(0, note.selectedText.length)
                            val relativeEnd = (((fragmentEnd - range.first).toDouble() / (range.second - range.first).coerceAtLeast(1L)) * note.selectedText.length)
                                .toInt().coerceIn(relativeStart, note.selectedText.length)
                            val fragment = note.copy(
                                id = if (firstFragment) note.id else 0L,
                                chapterIndex = chapter,
                                startPosition = mappedStart.second,
                                endPosition = mappedEnd.second.coerceAtLeast(mappedStart.second),
                                selectedText = note.selectedText.substring(relativeStart, relativeEnd)
                            )
                            if (firstFragment) noteUpdates += fragment else noteInserts += fragment
                            firstFragment = false
                        }
                    }
                }
                readingRepository.applyTxtResegmentation(bookmarkUpdates, noteUpdates, noteInserts)
                val targetChapter = oldAnchor?.let { anchor ->
                    (0 until txtParser.getChapterCount()).firstOrNull { index ->
                        val range = txtParser.getChapterByteRange(index) ?: return@firstOrNull false
                        anchor >= range.first && anchor < range.second
                    }
                } ?: state.currentChapterIndex.coerceIn(0, content.chapters.lastIndex)
                preloadCache.clear()
                pageLayoutEngine.invalidateAll()
                _uiState.value = _uiState.value.copy(
                    chapterCount = content.chapters.size,
                    chapterTitles = content.chapters.map { it.title },
                    tocEntries = content.tocEntries,
                    currentChapterIndex = targetChapter,
                    currentPageIndex = 0,
                    totalPages = 0,
                    pendingPageFraction = oldFraction.coerceIn(0f, 0.9999f),
                    pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
                    pendingReaderPosition = null,
                    txtTocRuleId = effectiveRuleId,
                    txtTocRuleName = resolvedRule?.name,
                    txtTocDiagnostics = txtParser.lastTocDiagnostics,
                    isTxtTocChanging = false,
                    contentRevision = _uiState.value.contentRevision + 1
                )
                loadChapterContent()
                preloadAdjacentChapters()
                saveProgress()
            } catch (error: Exception) {
                dataStoreManager.saveTxtTocRuleSelection(book.id, previousId)
                txtParser.selectedTocRule = previousRule
                runCatching { withContext(Dispatchers.IO) { txtParser.parse(book.filePath) } }
                _uiState.value = _uiState.value.copy(
                    isTxtTocChanging = false,
                    pageReady = true,
                    error = error.message
                )
            }
        }
    }

    fun saveTxtTocRule(rule: TxtTocRule) {
        viewModelScope.launch {
            val updated = dataStoreManager.upsertTxtTocRule(rule)
            _uiState.value = _uiState.value.copy(txtTocCustomRules = updated)
            saveTxtTocRuleSelection(rule.id)
        }
    }

    fun saveShowReaderChapterProgress(show: Boolean) {
        _uiState.value = _uiState.value.copy(showReaderChapterProgress = show)
        viewModelScope.launch { dataStoreManager.saveShowReaderChapterProgress(show) }
    }

    fun saveShowReaderPageNumber(show: Boolean) {
        _uiState.value = _uiState.value.copy(showReaderPageNumber = show)
        viewModelScope.launch { dataStoreManager.saveShowReaderPageNumber(show) }
    }

    fun saveShowReaderBattery(show: Boolean) {
        _uiState.value = _uiState.value.copy(showReaderBattery = show)
        viewModelScope.launch { dataStoreManager.saveShowReaderBattery(show) }
    }

    fun saveVolumeKeyActions(up: ReaderVolumeKeyAction, down: ReaderVolumeKeyAction) {
        _uiState.value = _uiState.value.copy(volumeKeyUpAction = up, volumeKeyDownAction = down)
        viewModelScope.launch { dataStoreManager.saveVolumeKeyActions(up, down) }
    }

    fun saveBookmarkRemarkPromptEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(bookmarkRemarkPromptEnabled = enabled)
        viewModelScope.launch { dataStoreManager.saveBookmarkRemarkPromptEnabled(enabled) }
    }

    fun saveReaderPunctuationWidth(width: ReaderPunctuationWidth) {
        updateReaderPunctuationWidth(width)
        viewModelScope.launch { dataStoreManager.saveReaderPunctuationWidth(width) }
    }

    private fun updateReaderPunctuationWidth(width: ReaderPunctuationWidth) {
        val state = _uiState.value
        if (state.punctuationWidth != width) {
            _uiState.value = state.copy(punctuationWidth = width, contentRevision = state.contentRevision + 1)
        }
    }

    fun saveShowReaderStatusBar(show: Boolean) {
        viewModelScope.launch { dataStoreManager.saveShowReaderStatusBar(show) }
    }

    fun saveBionicReadingEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(bionicReadingEnabled = enabled)
        viewModelScope.launch { dataStoreManager.saveBionicReadingEnabled(enabled) }
    }

    fun savePageBottomAligned(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(pageBottomAligned = enabled)
        viewModelScope.launch { dataStoreManager.savePageBottomAligned(enabled) }
    }

    fun saveComicMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(comicModeEnabled = enabled)
        viewModelScope.launch { dataStoreManager.saveComicMode(enabled) }
    }

    fun saveLineGuideEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(lineGuideEnabled = enabled)
        viewModelScope.launch { dataStoreManager.saveLineGuideEnabled(bookId, enabled) }
    }

    fun saveForeignLanguageMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(foreignLanguageMode = enabled)
        viewModelScope.launch { dataStoreManager.saveForeignLanguageMode(bookId, enabled) }
    }

    fun saveLineGuideDimLevel(level: Int) {
        val value = level.coerceIn(0, 4)
        _uiState.value = _uiState.value.copy(lineGuideDimLevel = value)
        viewModelScope.launch { dataStoreManager.saveLineGuideDimLevel(bookId, value) }
    }

    /** Applies an auto-reading speed while a slider is dragged; [saveAutoReadingSpeed] persists it. */
    fun previewAutoReadingSpeed(speed: Float) {
        _uiState.value = _uiState.value.copy(autoReadingSpeed = speed.coerceIn(0.25f, 12f))
    }

    fun saveAutoReadingSpeed(speed: Float) {
        val value = speed.coerceIn(0.25f, 12f)
        _uiState.value = _uiState.value.copy(autoReadingSpeed = value)
        viewModelScope.launch { dataStoreManager.saveAutoReadingSpeed(bookId, value) }
    }

    fun saveSelectionMenuItems(settings: SelectionMenuSettings) {
        _uiState.value = _uiState.value.copy(selectionMenuItems = settings)
        viewModelScope.launch { dataStoreManager.saveSelectionMenuItems(settings) }
    }

    fun replaceTxtText(
        searchText: String,
        replaceWith: String,
        onResult: (Boolean) -> Unit = {}
    ) {
        val book = _uiState.value.book
        val txtParser = parser as? TxtParser
        if (book?.format?.name != "TXT" || txtParser == null || searchText.isEmpty()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    txtParser.rewriteWithOperations(
                        listOf(
                            TxtReplaceText(
                                chapterIndex = null,
                                query = searchText,
                                replacement = replaceWith,
                                ignoreCase = false
                            )
                        )
                    )
                }
                if (result.success && result.changedChapterCount > 0) {
                    preloadCache.clear()
                    pageLayoutEngine.invalidateAll()
                    _uiState.value = _uiState.value.copy(
                        txtActiveCharsetName = txtParser.activeCharsetName,
                        contentRevision = _uiState.value.contentRevision + 1,
                        error = result.errorMessage
                    )
                    onResult(true)
                } else {
                    result.errorMessage?.let { message ->
                        _uiState.value = _uiState.value.copy(error = message)
                    }
                    onResult(false)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
                onResult(false)
            }
        }
    }

    /** 仅替换选中处：按章节内字符区间精确改写，不影响其他同名文本。 */
    fun replaceTxtRange(
        chapterIndex: Int,
        start: Int,
        endExclusive: Int,
        replaceWith: String,
        onResult: (Boolean) -> Unit = {}
    ) {
        val book = _uiState.value.book
        val txtParser = parser as? TxtParser
        if (book?.format?.name != "TXT" || txtParser == null ||
            start < 0 || endExclusive <= start
        ) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    txtParser.rewriteWithOperations(
                        listOf(
                            TxtReplaceRange(
                                chapterIndex = chapterIndex,
                                start = start,
                                endExclusive = endExclusive,
                                replacement = replaceWith
                            )
                        )
                    )
                }
                if (result.success && result.changedChapterCount > 0) {
                    preloadCache.clear()
                    pageLayoutEngine.invalidateAll()
                    _uiState.value = _uiState.value.copy(
                        txtActiveCharsetName = txtParser.activeCharsetName,
                        contentRevision = _uiState.value.contentRevision + 1,
                        error = result.errorMessage
                    )
                    onResult(true)
                } else {
                    result.errorMessage?.let { message ->
                        _uiState.value = _uiState.value.copy(error = message)
                    }
                    onResult(false)
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(error = e.message)
                onResult(false)
            }
        }
    }

    fun saveScreenSleepTimeoutSeconds(seconds: Int) {
        if (seconds !in DataStoreManager.SCREEN_SLEEP_TIMEOUT_SECONDS_OPTIONS) return
        _uiState.value = _uiState.value.copy(screenSleepTimeoutSeconds = seconds)
        viewModelScope.launch { dataStoreManager.saveScreenSleepTimeoutSeconds(seconds) }
    }

    fun saveReaderCornerContent(corner: ReaderPageCorner, content: ReaderCornerContent) {
        _uiState.value = _uiState.value.withReaderCornerContent(corner, content)
        viewModelScope.launch { dataStoreManager.saveReaderCornerContent(corner, content) }
    }

    /** 四角信息区（页眉/页脚）边距；空字段写回"跟随正文 / 旧版默认位置"。 */
    fun saveReaderCornerMargins(margins: ReaderCornerMargins) {
        updateCurrentThemeSettings { copy(cornerMargins = margins) }
    }

    fun previewReaderCornerMargins(margins: ReaderCornerMargins) {
        previewCurrentThemeSettings { copy(cornerMargins = margins) }
    }

    fun saveParagraphSpacing(value: Float) {
        updateCurrentThemeSettings { copy(paragraphSpacing = value, paragraphSpacingEdited = true) }
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            loadChapterContent()
        }
    }

    fun saveFirstLineIndent(value: Float) {
        updateCurrentThemeSettings { copy(firstLineIndent = value) }
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            loadChapterContent()
        }
    }

    fun resetAdvancedReaderSettings() {
        val suiteId = _uiState.value.activeThemeSuiteIdFor(ReaderLayoutTarget.READER_LAYOUT)
        val editingDark = _uiState.value.themeEditingDark
        parser?.paragraphSpacingDp = 2f
        (parser as? EpubParser)?.paragraphSpacingEdited = false
        parser?.firstLineIndentChars = 2f
        parser?.clearHtmlCache()
        val resetSettings = _uiState.value.currentThemeSettings(
            ReaderLayoutTarget.READER_LAYOUT
        ).copy(
            textColor = null,
            fontType = "system",
            lineHeight = 1.5f,
            letterSpacing = 0f,
            textAlignment = ReaderTextAlignment.NATURAL,
            paragraphSpacing = 2f,
            paragraphSpacingEdited = false,
            firstLineIndent = 2f,
            marginLeft = 38f,
            marginRight = 38f,
            marginTop = 64f,
            marginBottom = 64f,
            cornerMargins = ReaderCornerMargins()
        ).withDefaultAnnotationGeometry()
        _uiState.value = _uiState.value
            .withUpdatedActiveThemeSettings(ReaderLayoutTarget.READER_LAYOUT) { resetSettings }
            .withReaderThemeSettings(resetSettings)
            .copy(
                lineHeight = 1.5f,
                letterSpacing = 0f,
                textAlignment = ReaderTextAlignment.NATURAL,
                fontType = "system",
                marginLeftDp = 38f,
                marginRightDp = 38f,
                marginTopDp = 64f,
                marginBottomDp = 64f,
                paragraphSpacing = 2f,
                firstLineIndent = 2f,
                readerTextColor = null,
                showReaderChapterProgress = true,
                showReaderPageNumber = true,
                showReaderBattery = true,
                volumeKeyUpAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
                volumeKeyDownAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
                bookmarkRemarkPromptEnabled = true,
                bionicReadingEnabled = false,
                screenSleepTimeoutSeconds = DataStoreManager.DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS,
                readerEdgeTapMode = ReaderEdgeTapMode.LEFT_PREVIOUS_RIGHT_NEXT,
                readerTopLeftContent = defaultReaderCornerContent(ReaderPageCorner.TOP_LEFT),
                readerTopRightContent = defaultReaderCornerContent(ReaderPageCorner.TOP_RIGHT),
                readerBottomLeftContent = defaultReaderCornerContent(ReaderPageCorner.BOTTOM_LEFT),
                readerBottomRightContent = defaultReaderCornerContent(ReaderPageCorner.BOTTOM_RIGHT),
                readerCornerMargins = ReaderCornerMargins()
            )
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            dataStoreManager.resetAdvancedReaderSettings(
                suiteId, ReaderLayoutTarget.READER_LAYOUT, editingDark
            )
            loadChapterContent()
        }
    }

    /** 从 URI 导入字体文件到内部存储，注册到自定义字体列表，返回新建的 CustomFontPreset */
    fun resetBookLayoutReaderSettings() {
        val suiteId = _uiState.value.activeThemeSuiteIdFor(ReaderLayoutTarget.BOOK_LAYOUT)
        val editingDark = _uiState.value.themeEditingDark
        val resetSettings = _uiState.value.currentThemeSettings(ReaderLayoutTarget.BOOK_LAYOUT).copy(
            textColor = null, fontType = "system", lineHeight = 1.5f,
            letterSpacing = 0f, textAlignment = ReaderTextAlignment.NATURAL,
            paragraphSpacing = 2f, paragraphSpacingEdited = false, firstLineIndent = 2f,
            marginLeft = 38f, marginRight = 38f,
            marginTop = 64f, marginBottom = 64f,
            cornerMargins = ReaderCornerMargins()
        ).withDefaultAnnotationGeometry()
        _uiState.value = _uiState.value
            .withUpdatedActiveThemeSettings(ReaderLayoutTarget.BOOK_LAYOUT) { resetSettings }
            .withReaderThemeSettings(resetSettings)
            .copy(
                volumeKeyUpAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
                volumeKeyDownAction = ReaderVolumeKeyAction.SYSTEM_VOLUME,
                bookmarkRemarkPromptEnabled = true,
                bionicReadingEnabled = false,
                screenSleepTimeoutSeconds = DataStoreManager.DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS,
                readerEdgeTapMode = ReaderEdgeTapMode.LEFT_PREVIOUS_RIGHT_NEXT,
                readerTopLeftContent = defaultReaderCornerContent(ReaderPageCorner.TOP_LEFT),
                readerTopRightContent = defaultReaderCornerContent(ReaderPageCorner.TOP_RIGHT),
                readerBottomLeftContent = defaultReaderCornerContent(ReaderPageCorner.BOTTOM_LEFT),
                readerBottomRightContent = defaultReaderCornerContent(ReaderPageCorner.BOTTOM_RIGHT),
                readerCornerMargins = ReaderCornerMargins()
            )
        viewModelScope.launch {
            dataStoreManager.resetAdvancedReaderSettings(suiteId, ReaderLayoutTarget.BOOK_LAYOUT, editingDark)
        }
    }

    suspend fun importFont(
        context: android.content.Context,
        uri: android.net.Uri,
        displayName: String = ""
    ): com.huangder.lumibooks.domain.model.CustomFontPreset? {
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val trimmedName = displayName.trim()
                val nameEnd = trimmedName.offsetByCodePoints(
                    0,
                    trimmedName.codePointCount(0, trimmedName.length).coerceAtMost(12)
                )
                val safeName = trimmedName.substring(0, nameEnd)
                val id = java.util.UUID.randomUUID().toString().replace("-", "").take(12)
                val fontDir = java.io.File(context.filesDir, "fonts").apply { mkdirs() }
                val temporary = File(fontDir, "custom_$id.tmp")
                val target = try {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        temporary.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@withContext null
                    val format = ReaderFontFileFormat.detect(temporary) ?: return@withContext null
                    val destination = File(fontDir, "custom_$id.${format.extension}")
                    if (!temporary.renameTo(destination)) return@withContext null
                    destination
                } finally {
                    temporary.delete()
                }
                if (target.exists() && target.length() > 0) {
                    val preset = com.huangder.lumibooks.domain.model.CustomFontPreset(
                        id = id,
                        path = target.absolutePath,
                        name = safeName
                    )
                    val updated = _uiState.value.customFonts + preset
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        // Importing makes the font available to selectors. Applying it to
                        // the body font is an explicit action owned by the theme editor;
                        // highlight-rule imports must not change the reader's body font.
                        _uiState.value = _uiState.value.copy(customFonts = updated)
                    }
                    dataStoreManager.saveCustomFonts(updated)
                    preset
                } else null
            } catch (_: Exception) { null }
        }
    }

    /** 用户离开阅读页时调用（DisposableEffect.onDispose） */
    fun saveAndPause() {
        flushNativePageIndex()
        continuousProgressJob?.cancel()
        saveProgress()
        activityTracker.setReaderVisible(this, bookId, false)
        webdavAutoSyncScheduler.onReaderExited()
    }

    private fun closeActiveBookSession() {
        flushNativePageIndex()
        nativePageIndexCache?.close()
        nativePageIndexCache = null
        nativePageIndexGeneration = null
        stopTts()
        largeTxtIndexJob?.cancel()
        largeTxtIndexJob = null
        runCatching { renderSession?.close() }
        renderSession = null
        runCatching { parser?.close() }
        parser = null
        largeTxtFastRanges = emptyList()
        firstChapterDecodeTraced.set(false)
        preloadCache.clear()
        pageLayoutEngine.invalidateAll()
    }

    fun dismissMarkdownUpdate() {
        _uiState.value = _uiState.value.copy(markdownSourceUpdated = false)
    }

    fun dismissMarkdownSourceMessage() {
        _uiState.value = _uiState.value.copy(markdownSourceMessage = null)
    }

    fun updateMarkdownSource() {
        val current = _uiState.value.book ?: return
        if (current.format != BookFormat.MARKDOWN || _uiState.value.isLoading) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(markdownSourceUpdated = false, isLoading = true)
            try {
                ++progressWriteVersion
                val updated = progressWriteMutex.withLock {
                    val position = captureRecoveryPosition(_uiState.value)
                    withContext(Dispatchers.IO) { markdownUpdateManager.update(current.copy(
                        readingProgress = position?.readingProgress ?: current.readingProgress,
                        locatorJson = position?.locatorJson ?: current.locatorJson)) }
                }
                closeActiveBookSession()
                _uiState.value = _uiState.value.copy(book = updated, epubLocatorJson = null,
                    contentRevision = _uiState.value.contentRevision + 1)
                loadBook(dataStoreManager.readerPreferences(bookId).first(), updated)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
            } catch (error: Exception) {
                _uiState.value = _uiState.value.copy(isLoading = false,
                    markdownSourceMessage = context.getString(R.string.markdown_update_failed))
            }
        }
    }

    private fun updateMarkdownTocPosition(locatorJson: String?) {
        val md = parser as? com.huangder.lumibooks.util.parser.MarkdownParser ?: return
        val offset = runCatching { org.json.JSONObject(locatorJson ?: "{}").optInt("textPosition") }.getOrDefault(0)
        val anchor = md.headingAnchorAt(offset)
        if (_uiState.value.currentTocAnchor != anchor) _uiState.value = _uiState.value.copy(currentTocAnchor = anchor)
    }

    internal fun markdownCatalogPosition(locatorJson: String?): Pair<IntRange, Int>? {
        val markdown = parser as? com.huangder.lumibooks.util.parser.MarkdownParser ?: return null
        val offset = runCatching { org.json.JSONObject(locatorJson ?: "{}").optInt("textPosition") }.getOrDefault(0)
        val range = markdown.headingRangeAt(offset)
        if (range.isEmpty()) return null
        return range to offset
    }

    private suspend fun loadBook(
        preferences: ReaderPreferencesSnapshot,
        bookSnapshot: Book?,
        isCacheRecovery: Boolean = false
    ) = bookLoadMutex.withLock {
            // Always check Room, including direct intents and cache-recovery paths.
            val book = bookRepository.getBookById(bookId) ?: bookSnapshot
            if (book?.isArchived == true) {
                closeActiveBookSession()
                _uiState.value = _uiState.value.copy(book = book, isLoading = false, pageReady = false,
                    error = context.getString(R.string.archive_reader_message))
                return@withLock
            }
            val generationAtLoadStart = runCatching {
                readerCacheStore.currentGeneration()
            }.getOrDefault(observedCacheGeneration)
            if (isCacheRecovery) closeActiveBookSession()
            _uiState.value = _uiState.value.copy(isLoading = true, epubComicReader = false, epubComicIndex = null)
            ReaderOpenPerformance.updateState(
                bookId = bookId,
                phase = "view_model_loading",
                isLoading = true,
                pageReady = false,
                details = mapOf(
                    "cacheGeneration" to generationAtLoadStart,
                    "cacheRecovery" to isCacheRecovery
                ),
                event = "book_load_entered"
            )
            largeTxtIndexJob?.cancel()
            largeTxtIndexJob = null
            try {
                if (book != null) {
                    if (book.format == BookFormat.MARKDOWN && !isCacheRecovery && book.sourceUri != null) {
                        try {
                            val changed = withContext(Dispatchers.IO) {
                                com.huangder.lumibooks.util.markdown.MarkdownSnapshotStore.sourceChanged(context, File(book.filePath), book.sourceUri)
                            }
                            _uiState.value = _uiState.value.copy(markdownSourceUpdated = changed)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled
                        } catch (_: Exception) {
                            _uiState.value = _uiState.value.copy(markdownSourceMessage = context.getString(R.string.markdown_source_unavailable))
                        }
                    }
                    val fileSizeBytes = withContext(Dispatchers.IO) {
                        runCatching { BookFileAccess.size(context, book.filePath) }.getOrNull()
                    }
                    val sourceType = withContext(Dispatchers.IO) {
                        when {
                            BookFileAccess.isContentUri(book.filePath) -> "content_uri"
                            FileUtils.isAppManagedBookLocation(context, book.filePath) -> "app_managed"
                            else -> "file_path"
                        }
                    }
                    ReaderOpenPerformance.updateState(
                        bookId = bookId,
                        phase = "book_record_ready",
                        bookFormat = book.format.name,
                        details = buildMap {
                            put("sourceType", sourceType)
                            put("hasSavedLocator", book.locatorJson != null)
                            put("hasReadingProgress", book.readingProgress > 0f)
                            fileSizeBytes?.let { put("fileSizeBytes", it) }
                        },
                        event = "book_record_ready"
                    )
                    // 复制进应用目录的书本副本可能被系统清理（部分 ROM 的"清除缓存/清理垃圾"
                    // 会连 /Android/data/<包名>/files 一起删掉）。这种情况必须直接告诉用户
                    // 文件已经不在本机，而不是让解析器抛一串路径异常。
                    appManagedBookSourceMissingMessage(book)?.let { message ->
                        markBookSourceMissing(book)
                        _uiState.value = _uiState.value.copy(isLoading = false, error = message)
                        ReaderOpenPerformance.recordDiagnosticEvent(
                            bookId = bookId,
                            event = "book_source_missing",
                            level = DiagnosticLevel.ERROR,
                            attributes = mapOf("sourceType" to sourceType),
                            result = "missing"
                        )
                        ReaderOpenPerformance.cancel(bookId, "book_source_missing")
                        return
                    }
                    val activeParser = ReaderOpenPerformance.traceStage(
                        bookId,
                        ReaderOpenStage.PARSER_CREATE
                    ) {
                        BookParserFactory.createParser(book.format, context)
                    }
                    parser = activeParser
                    largeTxtFastRanges = emptyList()

                    val isEpub = book.format == BookFormat.EPUB
                    val supportsBookLayout = book.format.supportsBookLayout
                    val isTxt = book.format.name == "TXT"
                    val renderMode = if (book.format == BookFormat.MARKDOWN) EpubRenderMode.BOOK_LAYOUT else if (supportsBookLayout) preferences.renderMode
                    else EpubRenderMode.READER_LAYOUT
                    val opensInWebView = supportsBookLayout && renderMode == EpubRenderMode.BOOK_LAYOUT &&
                        book.format != BookFormat.MARKDOWN && !preferences.epubComicReader
                    if (opensInWebView) EpubWebViewStartup.prepare(context)
                    val showEpubLayoutHint = ReaderFirstOpenHintPolicy.shouldShow(
                        isSupportedFormat = isEpub && renderMode == EpubRenderMode.READER_LAYOUT,
                        wasShownForBook = preferences.epubLayoutHintShown,
                        acknowledgementCount = preferences.readerFirstOpenHintAcknowledgementCount,
                        disabled = preferences.readerFirstOpenHintsDisabled
                    )
                    val showMobiLayoutHint = ReaderFirstOpenHintPolicy.shouldShow(
                        isSupportedFormat = book.format.isKindle && renderMode == EpubRenderMode.READER_LAYOUT,
                        wasShownForBook = preferences.mobiLayoutHintShown,
                        acknowledgementCount = preferences.readerFirstOpenHintAcknowledgementCount,
                        disabled = preferences.readerFirstOpenHintsDisabled
                    )
                    val txtEncoding = if (isTxt) {
                        TxtEncoding.fromStorage(preferences.txtEncoding)
                    } else {
                        TxtEncoding.AUTO
                    }
                    val txtTocRule = if (isTxt) dataStoreManager.resolveTxtTocRule(book.id) else null
                    val txtTocCustomRules = if (isTxt) dataStoreManager.txtTocCustomRules().first() else emptyList()
                    val txtTocThirdPartyRules =
                        if (isTxt) dataStoreManager.txtTocThirdPartyRules().first() else emptyList()
                    val txtTocSalt = if (isTxt) dataStoreManager.txtTocThirdPartyRulesSalt() else ""
                    val txtTocRuleId = if (
                        isTxt && preferences.txtTocRuleId != "auto" && txtTocRule == null
                    ) "auto" else preferences.txtTocRuleId
                    if (isTxt && txtTocRuleId == "auto" && preferences.txtTocRuleId != "auto") {
                        dataStoreManager.saveTxtTocRuleSelection(book.id, null)
                    }
                    val showTxtEncodingHint = ReaderFirstOpenHintPolicy.shouldShow(
                        isSupportedFormat = isTxt,
                        wasShownForBook = preferences.txtEncodingHintShown,
                        acknowledgementCount = preferences.readerFirstOpenHintAcknowledgementCount,
                        disabled = preferences.readerFirstOpenHintsDisabled
                    )

                    val optimize = preferences.optimizeLayout
                    val useEpubCss = preferences.useEpubCss
                    val readerWritingMode = preferences.readerWritingMode
                    val chineseMode = preferences.chineseMode
                    val eInkModeEnabled = preferences.eInkModeEnabled
                    val twoPageSpreadEnabled = preferences.twoPageSpreadEnabled
                    val pageTransition = ReaderPageTransition.effectiveKey(preferences.pageTransition, eInkModeEnabled)
                    val readerDisplayMode = preferences.readerDisplayMode
                    // Theme-suite edits are persisted in the active light/dark bucket. The
                    // legacy flat fields can therefore be stale after the reader is reopened.
                    val effectiveThemeSettings = effectiveThemeSettingsForBook(
                        preferences = preferences,
                        format = book.format.name,
                        renderMode = renderMode,
                        dark = activeReaderThemeDark
                    )
                    val paragraphSpacing = effectiveThemeSettings?.paragraphSpacing
                        ?: preferences.paragraphSpacing
                    val firstLineIndent = effectiveThemeSettings?.firstLineIndent
                        ?: preferences.firstLineIndent
                    val textAlignment = effectiveThemeSettings?.textAlignment
                        ?: preferences.textAlignment
                    val pdfPageMode = preferences.pdfPageMode
                    val serializedReaderPosition = book.locatorJson
                        ?.let(ReaderPositionLocator::fromJson)
                        ?.takeIf { renderMode == EpubRenderMode.READER_LAYOUT }
                    ReaderOpenPerformance.updateState(
                        bookId = bookId,
                        phase = "parser_configured",
                        details = mapOf(
                            "renderMode" to renderMode.name,
                            "writingMode" to readerWritingMode.name,
                            "continuous" to readerWritingMode.usesContinuousScroll(
                                pageTransition,
                                eInkModeEnabled
                            ),
                            "hasReaderRestore" to (serializedReaderPosition != null),
                            "pageTransition" to pageTransition
                        ),
                        event = "parser_created"
                    )

                    // 应用段间距和首行缩进到 parser
                    activeParser.paragraphSpacingDp = paragraphSpacing
                    (activeParser as? EpubParser)?.paragraphSpacingEdited = effectiveThemeSettings?.paragraphSpacingEdited == true
                    activeParser.firstLineIndentChars = firstLineIndent
                    activeParser.useEpubCss = useEpubCss
                    activeParser.preserveEpubBackground = preferences.preserveEpubBackground && !preferences.eInkModeEnabled
                    (activeParser as? TxtParser)?.selectedEncoding = txtEncoding
                    (activeParser as? TxtParser)?.selectedTocRule = txtTocRule
                    (activeParser as? TxtParser)?.customTocRules = txtTocCustomRules
                    (activeParser as? TxtParser)?.thirdPartyTocRules = txtTocThirdPartyRules
                    (activeParser as? TxtParser)?.autoRuleSalt = txtTocSalt

                    var fastTxtOpen: TxtOpenResult? = null
                    val content = ReaderOpenPerformance.traceStageSuspend(
                        bookId,
                        ReaderOpenStage.METADATA_PARSE
                    ) {
                        withContext(Dispatchers.IO) {
                            val useFastTxtOpen = activeParser is TxtParser && shouldUseFastTxtOpen(
                                fileSizeBytes = fileSizeBytes ?: 0L,
                                largeFileThresholdBytes = TxtParser.LARGE_FILE_THRESHOLD_BYTES,
                                hasPersistedReaderPosition = serializedReaderPosition != null,
                                readingProgress = book.readingProgress
                            )
                            try {
                                if (useFastTxtOpen) {
                                    activeParser.parseFastOpen(book.filePath).also { fastTxtOpen = it }.content
                                } else if (activeParser is MarkdownParser || book.format.isWord) {
                                    kotlinx.coroutines.runInterruptible { activeParser.parse(book.filePath) }
                                } else {
                                    activeParser.parse(book.filePath)
                                }
                            } catch (firstError: Throwable) {
                                if (firstError is CancellationException) throw firstError
                                // A malformed or stale TXT TOC rule must not prevent the
                                // readable body from opening. Retry the same source as plain
                                // fallback chunks while keeping the user's rule unchanged.
                                if (activeParser is TxtParser) {
                                    runCatching {
                                        activeParser.parseWithoutToc(book.filePath)
                                    }.getOrElse { throw firstError }
                                } else {
                                    throw firstError
                                }
                            }
                        }
                    }

                    // 解析出更准确的作者时，静默回填数据库并用新值更新 UI
                    val parsedAuthor = content.author.usableBookAuthor()
                    var displayBook = if (activeParser is com.huangder.lumibooks.util.parser.MarkdownParser) {
                        withContext(Dispatchers.IO) { markdownUpdateManager.migrateNative(book, activeParser.searchText) }
                    } else book
                    if (book.format.isWord && com.huangder.lumibooks.util.word.isWordCacheTitle(book.title)) {
                        val sourceTitle = book.sourceDisplayName?.substringBeforeLast('.')
                        val repairedTitle = content.title.ifBlank { sourceTitle.orEmpty() }
                        if (repairedTitle.isNotBlank()) displayBook = displayBook.copy(title = repairedTitle)
                    }
                    if (book.author.usableBookAuthor() == null && parsedAuthor != null) {
                        displayBook = displayBook.copy(author = parsedAuthor)
                    }
                    val parsedCoverPath = content.coverPath?.takeIf { it.isNotBlank() }
                    if (displayBook.coverPath.isNullOrBlank() && parsedCoverPath != null) {
                        displayBook = displayBook.copy(coverPath = parsedCoverPath)
                    }
                    if (displayBook.title != book.title || displayBook.author != book.author || displayBook.coverPath != book.coverPath) {
                        val metadata = displayBook
                        openWorkGate.schedule("metadata") {
                            openBackgroundScope.launch {
                                try {
                                    bookRepository.compareAndSetBookMetadata(
                                        expected = book,
                                        title = metadata.title,
                                        author = metadata.author,
                                        newCoverPath = metadata.coverPath?.takeIf { it != book.coverPath }
                                    )
                                }
                                catch (cancelled: CancellationException) { throw cancelled }
                                catch (error: Exception) { android.util.Log.w("Reader", "Metadata backfill failed", error) }
                            }
                        }
                    }

                    val chapterCount = content.chapters.size
                    require(chapterCount > 0) { context.getString(R.string.error_book_no_content) }
                    val prepareOpeningChapter = (isEpub || book.format.isKindle) && opensInWebView &&
                        comicPositionFromLocator(displayBook.locatorJson) == null
                    val (epubSessionForOpening, excludeLeadingCoverFromProgress) =
                        if (isEpub && chapterCount > 1 || prepareOpeningChapter) withContext(Dispatchers.IO) {
                            val session = getRenderSession() as? EpubRenderSession
                            session.takeIf { prepareOpeningChapter } to
                                (isEpub && chapterCount > 1 && session?.hasLeadingProgressCover() == true)
                        } else null to false
                    ReaderOpenPerformance.beginStage(bookId, ReaderOpenStage.PAGINATION)
                    val chapterTitles = content.chapters.map { it.title }
                    val tocEntries = if (book.format == BookFormat.MARKDOWN) content.tocEntries else content.tocEntries.ifEmpty {
                        content.chapters.map { com.huangder.lumibooks.util.parser.TocEntry(it.title, 1, it.index) }
                    }
                    ReaderOpenPerformance.updateState(
                        bookId = bookId,
                        phase = "metadata_parsed",
                        details = mapOf(
                            "chapterCount" to chapterCount,
                            "tocEntryCount" to tocEntries.size,
                            "fastTxtState" to (fastTxtOpen?.state?.name ?: "none")
                        ),
                        event = "metadata_ready"
                    )
                    // CBZ 的目录是"话"分组，位图页阅读器用它给缩略图目录加分组标题。
                    val comicChapterEntries =
                        if (book.format.name == "CBZ") content.tocEntries else emptyList()
                    val storedReaderPosition = serializedReaderPosition?.let { saved ->
                        val byteOffset = saved.sourceByteOffset
                        if (activeParser is TxtParser && byteOffset != null) {
                            activeParser.byteToCharacterPosition(byteOffset)?.let { (chapter, offset) ->
                                saved.copy(
                                    chapterIndex = chapter,
                                    chapterFraction = txtChapterFractionForByte(
                                        activeParser.getChapterByteRange(chapter),
                                        byteOffset,
                                        saved.chapterFraction
                                    ),
                                    characterOffset = offset
                                )
                            } ?: saved
                        } else {
                            saved
                        }
                    }?.takeIf { it.chapterIndex in 0 until chapterCount }
                    val fallbackRestorePoint = bookLayoutRestorePoint(
                        readingProgress = book.readingProgress,
                        chapterCount = chapterCount,
                        locatorJson = book.locatorJson.takeIf { isEpub }
                    )
                    val isContinuousReader = readerWritingMode.usesContinuousScroll(
                        pageTransition,
                        eInkModeEnabled
                    )
                    // At a continuous chapter's start, its whole-book progress is also
                    // the previous chapter's paginated end. Use the saved document identity.
                    val epubScrollChapter = if (renderMode == EpubRenderMode.BOOK_LAYOUT && isContinuousReader) {
                        val href = displayBook.locatorJson?.let {
                            runCatching { org.json.JSONObject(it).optString("href") }.getOrNull()
                        }?.takeIf(String::isNotBlank)
                        if (href == null) null else withContext(Dispatchers.IO) {
                            getRenderSession()?.let { session ->
                                (0 until minOf(chapterCount, session.chapterCount))
                                    .firstOrNull { session.chapterHref(it) == href }
                            }
                        }
                    } else null
                    val startChapter = storedReaderPosition?.chapterIndex ?: epubScrollChapter
                        ?: fallbackRestorePoint.chapterIndex
                    val pageFraction = storedReaderPosition?.chapterFraction
                        ?: fallbackRestorePoint.chapterFraction.takeIf { startChapter == fallbackRestorePoint.chapterIndex }
                        ?: 0f
                    val isRasterPageFormat = book.format.isRasterPageFormat
                    val continuousPlaceholderReady = isContinuousReader && !isRasterPageFormat &&
                        !(renderMode == EpubRenderMode.BOOK_LAYOUT && book.format.supportsEpubFeatures)
                    val cbzReadingDirection = if (book.format.name == "CBZ") {
                        com.huangder.lumibooks.domain.model.CbzReadingDirection.resolve(
                            storedKey = preferences.cbzReadingDirection,
                            prefersRightToLeft = (activeParser as? CbzParser)?.prefersRightToLeft == true
                        )
                    } else {
                        com.huangder.lumibooks.domain.model.CbzReadingDirection.LEFT_TO_RIGHT
                    }
                    val displayEpubLocator = if (renderMode == EpubRenderMode.BOOK_LAYOUT && replacementProgram.active) {
                        withContext(Dispatchers.IO) {
                            epubReplacementLocator(startChapter, displayBook.locatorJson, toSource = false)
                        }
                    } else displayBook.locatorJson
                    val savedCharacter = storedReaderPosition?.characterOffset?.takeIf {
                        renderMode == EpubRenderMode.READER_LAYOUT && replacementProgram.active
                    }
                    if (epubSessionForOpening != null) {
                        if (!displayBook.isHidden && !displayBook.isArchived) {
                            epubSessionForOpening.configureOpeningWebChapter(context, book.filePath, startChapter)
                        }
                        openBackgroundScope.launch(Dispatchers.IO) {
                            try {
                                epubSessionForOpening.prepareOpeningWebChapter(startChapter)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                android.util.Log.w("Reader", "Opening chapter preparation failed", error)
                            }
                        }
                    }
                    _uiState.value = _uiState.value.copy(
                        book = displayBook,
                        chapterCount = chapterCount,
                        excludeLeadingCoverFromProgress = excludeLeadingCoverFromProgress,
                        chapterTitles = chapterTitles,
                        tocEntries = tocEntries,
                        comicChapterEntries = comicChapterEntries,
                        currentChapterIndex = startChapter,
                        pendingPageFraction = pageFraction,
                        pendingPageFractionSemantics = if (
                            storedReaderPosition == null && !isContinuousReader
                        ) {
                            ReaderPageFractionSemantics.INCLUSIVE_PAGE_END
                        } else {
                            ReaderPageFractionSemantics.START
                        },
                        pendingReaderPosition = storedReaderPosition,
                        preparingSavedReaderPosition = savedCharacter != null,
                        // TXT/EPUB 用新 Canvas 引擎；PDF/CBZ 由位图页阅读器渲染。
                        useNewEngine = !isRasterPageFormat,
                        optimizeLayout = optimize,
                        useEpubCss = useEpubCss,
                        preferredReaderWritingMode = readerWritingMode,
                        renderMode = renderMode,
                        markdownPaginationReady = false,
                        showEpubLayoutHint = showEpubLayoutHint,
                        showMobiLayoutHint = showMobiLayoutHint,
                        txtEncoding = txtEncoding,
                        txtTocRuleId = txtTocRuleId,
                        txtTocRuleName = txtTocRule?.name,
                        txtTocCustomRules = txtTocCustomRules,
                        txtTocThirdPartyRules = txtTocThirdPartyRules,
                        txtTocDiagnostics = (activeParser as? TxtParser)?.lastTocDiagnostics.orEmpty(),
                        txtActiveCharsetName = (activeParser as? TxtParser)?.activeCharsetName ?: "UTF-8",
                        txtIndexState = fastTxtOpen?.state ?: TxtIndexState.COMPLETE,
                        txtIndexProgress = fastTxtOpen?.let { 0f },
                        showTxtEncodingHint = showTxtEncodingHint,
                        epubLocatorJson = displayEpubLocator.takeIf {
                            renderMode == EpubRenderMode.BOOK_LAYOUT &&
                                ReaderPositionLocator.fromJson(it) == null
                        },
                        chineseMode = chineseMode,
                        preferredPageTransition = preferences.pageTransition,
                        readerDisplayMode = readerDisplayMode,
                        paragraphSpacing = paragraphSpacing,
                        firstLineIndent = firstLineIndent,
                        textAlignment = textAlignment,
                        pdfPageMode = pdfPageMode,
                        cbzReadingDirection = cbzReadingDirection.key,
                        eInkModeEnabled = eInkModeEnabled,
                        twoPageSpreadEnabled = twoPageSpreadEnabled,
                        pageRenderMode = preferences.pageRenderMode,
                        error = null,
                        // Original-layout scrolling reports readiness from its renderer, including at chapter start.
                        isLoading = if (continuousPlaceholderReady) false else _uiState.value.isLoading,
                        pageReady = if (continuousPlaceholderReady) true else _uiState.value.pageReady
                    )
                    ReaderOpenPerformance.updateState(
                        bookId = bookId,
                        phase = "awaiting_first_page",
                        isLoading = _uiState.value.isLoading,
                        pageReady = _uiState.value.pageReady,
                        chapterIndex = startChapter,
                        details = mapOf(
                            "restoreSource" to if (storedReaderPosition != null) "locator" else "progress",
                            "rasterFormat" to isRasterPageFormat,
                            "renderMode" to renderMode.name
                        ),
                        event = "reader_state_initialized"
                    )

                    if (continuousPlaceholderReady) {
                        ReaderOpenPerformance.updateState(
                            bookId = bookId,
                            phase = "continuous_placeholder_ready",
                            isLoading = false,
                            pageReady = true,
                            chapterIndex = startChapter,
                            details = mapOf("placeholder" to true),
                            event = "renderer_placeholder_ready"
                        )
                    }

                    // 书还没加载时 applyReaderPreferences 判断不出排版模式归属
                    // （format 为空 → 一律按阅读器排版取设置），书籍信息到位后必须再同步一次，
                    // 否则书籍原排版会套用阅读器排版那套背景/边距/字号。
                    applyActiveThemeSettingsForCurrentLayout()

                    if (savedCharacter != null && storedReaderPosition != null) {
                        val displayOffset = withContext(Dispatchers.IO) {
                            displayCharacterOffset(
                                storedReaderPosition.chapterIndex, savedCharacter,
                                activeParser is TxtParser && storedReaderPosition.sourceByteOffset != null
                            )
                        }
                        _uiState.value = _uiState.value.copy(
                            pendingReaderPosition = storedReaderPosition.copy(characterOffset = displayOffset),
                            preparingSavedReaderPosition = false
                        )
                    }

                    restoreComicReaderOnOpen(preferences.epubComicReader)

                    if (!_uiState.value.epubComicReader && supportsBookLayout && renderMode == EpubRenderMode.BOOK_LAYOUT) {
                        withContext(Dispatchers.IO) { getRenderSession() }
                    }

                    if (isRasterPageFormat) {
                        // PDF/CBZ 使用独立的位图页阅读器，不生成 Base64 HTML。
                        _uiState.value = _uiState.value.copy(isLoading = false, pageReady = true)
                        ReaderOpenPerformance.updateState(
                            bookId = bookId,
                            phase = "raster_ready",
                            isLoading = false,
                            pageReady = true,
                            chapterIndex = startChapter,
                            event = "renderer_page_ready"
                        )
                    }
                    loadBookmarks()
                    loadNotes()
                    if (fastTxtOpen?.state == TxtIndexState.FAST_PARTIAL && activeParser is TxtParser) {
                        openWorkGate.schedule("txt-index") {
                            if (_uiState.value.txtIndexState != TxtIndexState.COMPLETE) {
                                startLargeTxtIndexBuild(book, activeParser)
                            }
                        }
                    }
                    observedCacheGeneration = generationAtLoadStart
                    if (isCacheRecovery) {
                        DiagnosticLoggerRegistry.logger?.log(
                            category = "reader",
                            event = "cache_session_recovered",
                            level = DiagnosticLevel.INFO,
                            attributes = mapOf("format" to book.format.name)
                        )
                    }
                } else {
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        error = context.getString(R.string.book_not_found)
                    )
                    ReaderOpenPerformance.recordDiagnosticEvent(
                        bookId = bookId,
                        event = "book_not_found",
                        level = DiagnosticLevel.ERROR,
                        result = "missing_record"
                    )
                    ReaderOpenPerformance.cancel(bookId, "book_not_found")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val missingSourceMessage = if (
                    book != null && (e is FileNotFoundException || e is SecurityException)
                ) {
                    appManagedBookSourceMissingMessage(book)
                } else {
                    null
                }
                if (missingSourceMessage != null && book != null) {
                    markBookSourceMissing(book)
                }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    preparingSavedReaderPosition = false,
                    error = missingSourceMessage ?: e.message
                )
                ReaderOpenPerformance.recordDiagnosticEvent(
                    bookId = bookId,
                    event = "book_load_failed",
                    level = DiagnosticLevel.ERROR,
                    attributes = mapOf("missingSource" to (missingSourceMessage != null)),
                    throwable = e,
                    result = "failed"
                )
                ReaderOpenPerformance.cancel(bookId, "load_failed")
            }
    }

    /**
     * 应用目录里的书籍副本（导入时复制进 books 目录的本地文件）如果已经不在磁盘上，就认为它被
     * 系统清理或用户误删了。[BookFileAccess] 的 content:// 书籍和用户自己选的其他路径不在这里判断。
     */
    private suspend fun appManagedBookSourceMissingMessage(book: Book): String? = withContext(Dispatchers.IO) {
        val location = book.filePath
        if (location.isBlank() || BookFileAccess.isContentUri(location)) return@withContext null
        if (!FileUtils.isAppManagedBookLocation(context, location)) return@withContext null
        if (File(location).isFile) return@withContext null
        context.getString(R.string.book_file_missing_local)
    }

    /** 标记书籍"文件不可用"，书架上会显示缺失提示，避免每次点开都重复失败一次。 */
    private suspend fun markBookSourceMissing(book: Book) {
        if (book.isMissing) return
        runCatching { bookRepository.updateBook(book.copy(isMissing = true)) }
    }

    /** Builds a semantic TOC after a large TXT has already become readable. */
    private fun startLargeTxtIndexBuild(
        book: Book,
        txtParser: TxtParser
    ) {
        largeTxtIndexJob?.cancel()
        largeTxtIndexJob = viewModelScope.launch(Dispatchers.IO) {
            val fastRanges = (0 until txtParser.getChapterCount()).map { index ->
                txtParser.getChapterByteRange(index)
            }
            largeTxtFastRanges = fastRanges
            try {
                val indexKey = txtParser.semanticIndexKey(book.filePath)
                val snapshot = TxtIndexCoordinator.getOrBuild(indexKey) {
                    txtParser.buildSemanticIndexSnapshot(book.filePath)
                }.await()
                if (parser !== txtParser || _uiState.value.book?.id != book.id) return@launch
                combine(ttsController.activeBookId, ttsController.playbackState) { activeBookId, state ->
                    state == TtsPlaybackState.IDLE ||
                        (activeBookId != null && activeBookId != book.id)
                }.first { installAllowed -> installAllowed }
                if (parser !== txtParser || _uiState.value.book?.id != book.id) return@launch
                val current = _uiState.value
                val oldFraction = if (current.totalPages > 0) {
                    (current.currentPageIndex.toFloat() / current.totalPages.toFloat())
                        .coerceIn(0f, 0.9999f)
                } else {
                    current.pendingPageFraction.coerceIn(0f, 0.9999f)
                }
                val oldRange = fastRanges.getOrNull(current.currentChapterIndex)
                val anchor = oldRange?.let { (start, end) ->
                    start + ((end - start).coerceAtLeast(0L) * oldFraction).toLong()
                }
                val isContinuous = current.readerWritingMode.usesContinuousScroll(
                    current.pageTransition,
                    current.eInkModeEnabled
                )
                val semantic = txtParser.installIndexSnapshot(snapshot)
                val mappedPosition = anchor?.let(txtParser::byteToCharacterPosition)
                val targetChapter = mappedPosition?.first
                    ?: current.currentChapterIndex.coerceIn(
                        0,
                        (semantic.chapters.size - 1).coerceAtLeast(0)
                    )
                val targetFraction = anchor?.let { byte ->
                    txtChapterFractionForByte(
                        txtParser.getChapterByteRange(targetChapter),
                        byte,
                        oldFraction
                    )
                } ?: oldFraction
                val pendingLocator = mappedPosition?.let { (_, offset) ->
                    ReaderPositionLocator(
                        chapterIndex = targetChapter,
                        chapterFraction = targetFraction,
                        flow = if (isContinuous) {
                            ReaderPositionFlow.CONTINUOUS
                        } else {
                            ReaderPositionFlow.PAGED
                        },
                        characterOffset = offset,
                        sourceByteOffset = anchor
                    )
                }
                withContext(Dispatchers.Main) {
                    pageLayoutEngine.invalidateAll()
                    _uiState.value = _uiState.value.copy(
                        chapterCount = semantic.chapters.size,
                        chapterTitles = semantic.chapters.map { it.title },
                        tocEntries = semantic.tocEntries.ifEmpty {
                            semantic.chapters.map { chapter ->
                                com.huangder.lumibooks.util.parser.TocEntry(chapter.title, 1, chapter.index)
                            }
                        },
                        currentChapterIndex = targetChapter,
                        currentPageIndex = 0,
                        totalPages = 0,
                        pendingPageFraction = targetFraction,
                        pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
                        pendingReaderPosition = pendingLocator,
                        txtIndexState = TxtIndexState.COMPLETE,
                        txtIndexProgress = 1f,
                        contentRevision = _uiState.value.contentRevision + 1
                    )
                }
            } catch (_: CancellationException) {
                throw CancellationException()
            } catch (error: Exception) {
                withContext(Dispatchers.Main) {
                    if (parser === txtParser && _uiState.value.book?.id == book.id) {
                        _uiState.value = _uiState.value.copy(
                            pendingPageFraction = 0f,
                            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
                            pendingReaderPosition = null,
                            txtIndexState = TxtIndexState.FAILED,
                            txtIndexProgress = null
                        )
                    }
                }
            }
        }
    }

    /**
     * 加载当前章节的HTML内容（分页由WebView JS处理）
     * @param startPage 加载完成后跳转到指定页（默认0）
     */
    private fun loadChapterContent(startPage: Int = 0) {
        if (textCallbacksBlocked) return
        val state = _uiState.value
        if (state.useNewEngine) return
        _uiState.value = _uiState.value.copy(chapterHtml = "", currentPageIndex = startPage, pageReady = false)
        viewModelScope.launch {
            val html = withContext(Dispatchers.IO) { getChapterHtml(state.currentChapterIndex) }
            android.util.Log.e("PG", "loadChapterContent: chapter=" + state.currentChapterIndex + " html.length=" + html.length)
            DiagnosticLoggerRegistry.logger?.log(
                category = "reader",
                event = "chapter_content_loaded",
                level = DiagnosticLevel.INFO,
                attributes = mapOf("chapter" to state.currentChapterIndex, "contentLength" to html.length)
            )
            if (textCallbacksBlocked || state.contentRevision != _uiState.value.contentRevision) return@launch
            _uiState.value = _uiState.value.copy(chapterHtml = html)
            // 🔥 激进预加载：进入章节后立即在后台拉取前后相邻章节到 preloadCache
            eagerPreloadAdjacent(state.currentChapterIndex)
        }
    }

    /**
     * 🔥 激进预加载：进入章节后立即在后台拉取前后相邻章节的HTML到 preloadCache。
     * 不阻塞当前章节渲染，fire-and-forget。
     */
    private fun eagerPreloadAdjacent(chapterIdx: Int) {
        if (!openWorkGate.released) {
            openWorkGate.schedule("eager-preload") { eagerPreloadAdjacent(_uiState.value.currentChapterIndex) }
            return
        }
        val state = _uiState.value
        if (state.book?.format?.isRasterPageFormat == true || state.epubComicReader) return
        preloadChapters((chapterIdx - 2..chapterIdx + 2).filter { it != chapterIdx })
    }

    private fun preloadChapters(indices: List<Int>) {
        val activeParser = parser ?: return
        val state = _uiState.value
        indices.filter { it in 0 until state.chapterCount && it !in preloadCache && it !in preloadJobs }
            .forEach { index ->
                preloadJobs[index] = openBackgroundScope.launch {
                    try {
                        val startedNanos = System.nanoTime()
                        val html = withContext(Dispatchers.IO) { activeParser.getChapterHtml(index, state.optimizeLayout) }
                        // Book layout renders through EpubRenderSession; measure what this legacy parse costs there.
                        if (state.renderMode == EpubRenderMode.BOOK_LAYOUT) {
                            com.huangder.lumibooks.util.performance.EpubTurnTrace.log("legacy_preload",
                                "chapter" to index, "ms" to (System.nanoTime() - startedNanos) / 1_000_000,
                                "chars" to html.length)
                        }
                        if (parser === activeParser && _uiState.value.contentRevision == state.contentRevision) {
                            preloadCache[index] = html
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (error: Exception) {
                        android.util.Log.d("Reader", "Chapter preload failed: $index", error)
                    } finally {
                        preloadJobs.remove(index)
                    }
                }
            }
    }

    /**
     * 翻到下一章（由JS在最后一页继续翻时触发）
     */
    fun nextChapter() {
        val state = _uiState.value
        if (state.currentChapterIndex >= state.chapterCount - 1) return
        _uiState.value = _uiState.value.copy(
            currentChapterIndex = state.currentChapterIndex + 1,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        if (!state.useNewEngine) loadChapterContent()
        saveProgress()
    }

    /**
     * 翻到上一章（由JS在第一页往前翻时触发）
     * @param targetPage 目标页码，默认0（第一页），翻到上一章末尾时传 totalPages
     */
    fun previousChapter(targetPage: Int = 0) {
        val state = _uiState.value
        if (state.currentChapterIndex <= 0) return
        _uiState.value = _uiState.value.copy(
            currentChapterIndex = state.currentChapterIndex - 1,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        if (!state.useNewEngine) loadChapterContent(startPage = targetPage)
        saveProgress()
    }

    /**
     * 跳转到指定章节（由Slider调用）
     */
    fun setChapter(chapterIndex: Int) {
        val state = _uiState.value
        if (chapterIndex == state.currentChapterIndex) return
        val format = state.book?.format?.name
        val isBookLayout = (readerFormatSupportsBookLayout(format)) &&
            state.renderMode == EpubRenderMode.BOOK_LAYOUT
        _uiState.value = state.copy(
            currentChapterIndex = chapterIndex,
            currentPageIndex = if (isBookLayout) 0 else state.currentPageIndex,
            totalPages = if (isBookLayout) 0 else state.totalPages,
            pageReady = if (isBookLayout) false else state.pageReady,
            isEpubChapterHandoffInProgress = false,
            isLoading = if (isBookLayout) true else state.isLoading,
            epubLocatorJson = if (isBookLayout) null else state.epubLocatorJson,
            pendingPageFraction = 0f,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        if (!state.useNewEngine) loadChapterContent()
        if (!isBookLayout) saveProgress()
    }

    /**
     * Updates the visible chapter/page without asking the parser to load HTML.
     */
    fun updatePosition(chapterIndex: Int, pageIndex: Int, totalPages: Int) {
        if (textCallbacksBlocked) return
        _uiState.value = _uiState.value.copy(
            currentChapterIndex = chapterIndex,
            currentPageIndex = pageIndex,
            totalPages = totalPages,
            pageReady = true
        )
    }

    fun ttsPageFractionForContinuousScroll(chapterIndex: Int, pageIndex: Int): Float? =
        continuousTtsPageFraction(
            pageIndex = pageIndex,
            totalPages = pageLayoutEngine.getChapterPageCount(chapterIndex)
        )

    /** Saves chapter-local scroll progress for continuous-scroll mode. */
    fun onContinuousScrollPosition(
        chapterIndex: Int,
        chapterFraction: Float,
        origin: com.huangder.lumibooks.tts.TtsPageChangeOrigin =
            com.huangder.lumibooks.tts.TtsPageChangeOrigin.USER,
        characterOffset: Int? = null
    ) {
        if (textCallbacksBlocked) return
        val currentState = _uiState.value
        // Ignore a final viewport callback from the outgoing continuous reader after switching back
        // to a paged mode. Otherwise it can overwrite the destination reader's restore counters.
        if (!currentState.readerWritingMode.usesContinuousScroll(
                currentState.pageTransition,
                currentState.eInkModeEnabled
            )
        ) return
        if (characterOffset != null) {
            continuousViewportCharacter = chapterIndex to characterOffset.coerceAtLeast(0)
        }
        val progressScale = CONTINUOUS_PROGRESS_SCALE
        _uiState.value = _uiState.value.copy(
            currentChapterIndex = chapterIndex,
            currentPageIndex = (chapterFraction.coerceIn(0f, 0.9999f) * progressScale).toInt(),
            totalPages = progressScale,
            pageReady = true,
            isLoading = false
        )
        val chapterPageCount = pageLayoutEngine.getChapterPageCount(chapterIndex)
        if (chapterPageCount > 0) {
            val visiblePage = characterOffset
                ?.let { pageLayoutEngine.bookPages.value.pageAtCharacter(chapterIndex, it) }
                ?: (chapterFraction.coerceIn(0f, 0.9999f) * chapterPageCount)
                    .toInt()
                    .coerceIn(0, chapterPageCount - 1)
            notifyTtsPageVisible(chapterIndex, visiblePage, origin)
        }
        continuousProgressJob?.cancel()
        val progressState = _uiState.value
        val writeVersion = ++progressWriteVersion
        continuousProgressJob = viewModelScope.launch {
            kotlinx.coroutines.delay(350L)
            progressWriteMutex.withLock {
                if (writeVersion == progressWriteVersion) saveProgressFor(progressState)
            }
        }
    }

    /** The viewport keeps moving during auto reading without producing user drag callbacks. */
    internal fun onContinuousViewportAnchor(anchor: ContinuousViewportAnchor?, position: ReaderPositionLocator?) {
        val state = _uiState.value
        if (!state.readerWritingMode.usesContinuousScroll(state.pageTransition, state.eInkModeEnabled)) return
        if (anchor != null) continuousViewportCharacter = anchor.chapter to anchor.character.coerceAtLeast(0)
        if (state.autoReadingActive && state.renderMode == EpubRenderMode.READER_LAYOUT && position != null) {
            autoReadingViewportPosition = position
        }
    }

    private fun ReaderUiState.withContinuousViewport(position: ReaderPositionLocator): ReaderUiState = copy(
        currentChapterIndex = position.chapterIndex,
        currentPageIndex = (position.chapterFraction * CONTINUOUS_PROGRESS_SCALE).toInt(),
        totalPages = CONTINUOUS_PROGRESS_SCALE,
        rightChapterIndex = null,
        rightPageIndex = null,
        rightChapterTotalPages = null
    )

    /**
     * JS回调：更新当前页码和总页数
     */
    fun onPageChanged(page: Int, total: Int) {
        if (textCallbacksBlocked) return
        _uiState.value = _uiState.value.copy(
            currentPageIndex = page,
            totalPages = total,
            pageReady = true
        )
        ReaderOpenPerformance.updateState(
            bookId = bookId,
            phase = "legacy_page_ready",
            pageReady = true,
            chapterIndex = _uiState.value.currentChapterIndex,
            pageIndex = page,
            totalPages = total,
            event = "renderer_page_ready"
        )
        saveProgress()
        android.util.Log.e("PG", "onPageChanged page=$page total=$total")
        DiagnosticLoggerRegistry.logger?.log(
            category = "interaction",
            event = "page_changed",
            level = DiagnosticLevel.INFO,
            attributes = mapOf("page" to page, "total" to total)
        )
        preloadAdjacentChapters()
    }

    /**
     * 新 Canvas 引擎页面切换回调。
     */
    internal fun onVisiblePagedTextChanged(chapterIndex: Int, offset: Int) {
        val state = _uiState.value
        if (state.currentChapterIndex != chapterIndex) return
        visiblePagedText = Triple(chapterIndex, state.currentPageIndex, offset)
        scheduleProgressSave()
    }

    fun onNewEnginePageChanged(
        globalPage: Int,
        chapterIndex: Int,
        pageInChapter: Int,
        chapterTotalPages: Int,
        origin: com.huangder.lumibooks.tts.TtsPageChangeOrigin =
            com.huangder.lumibooks.tts.TtsPageChangeOrigin.LAYOUT,
        visibleTextOffset: Int? = null
    ) {
        if (textCallbacksBlocked) return
        val currentState = _uiState.value
        // The old paged view may emit one last callback while Compose swaps in continuous scroll.
        // Do not let it mark the page ready or replace the pending normalized restore fraction.
        if (currentState.readerWritingMode.usesContinuousScroll(
                currentState.pageTransition,
                currentState.eInkModeEnabled
            )
        ) return
        val hasPendingRestore = hasPendingReaderRestore(
            currentState.pendingReaderPosition, currentState.pendingPageFraction
        )
        val hasRenderablePage = chapterTotalPages > 0 &&
            pageInChapter in 0 until chapterTotalPages
        if (hasRenderablePage) visiblePagedText = visibleTextOffset?.let { Triple(chapterIndex, pageInChapter, it) }
        val reachedPendingPosition = hasRenderablePage && hasPendingRestore &&
            pageLayoutEngine.getChapterLayout(chapterIndex)?.let { layout ->
                currentState.pendingPagedPageIndex(chapterIndex, layout.pages) == pageInChapter
            } == true
        val isTxtBook = currentState.book?.format?.name == "TXT"
        val canReleaseInitialLoading = shouldReleasePagedReaderOnFirstPage(
            isTxtBook = isTxtBook,
            isContinuous = false,
            chapterTotalPages = chapterTotalPages,
            hasPendingReaderPosition = hasPendingRestore,
            reachedPendingPosition = reachedPendingPosition
        )
        _uiState.value = currentState.copy(
            globalPageIndex = globalPage,
            currentChapterIndex = chapterIndex,
            currentPageIndex = pageInChapter,
            totalPages = chapterTotalPages,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null,
            pageReady = currentState.pageReady || hasRenderablePage,
            pendingPageFraction = if (reachedPendingPosition) 0f else currentState.pendingPageFraction,
            pendingPageFractionSemantics = if (reachedPendingPosition) {
                ReaderPageFractionSemantics.START
            } else {
                currentState.pendingPageFractionSemantics
            },
            pendingReaderPosition = if (reachedPendingPosition) null else currentState.pendingReaderPosition
        )
        ReaderOpenPerformance.updateState(
            bookId = bookId,
            phase = if (hasRenderablePage) "canvas_page_ready" else "canvas_layout_pending",
            isLoading = _uiState.value.isLoading,
            pageReady = _uiState.value.pageReady,
            chapterIndex = chapterIndex,
            pageIndex = pageInChapter,
            totalPages = chapterTotalPages,
            details = mapOf(
                "globalPage" to globalPage,
                "pendingRestore" to hasPendingRestore,
                "reachedPendingRestore" to reachedPendingPosition,
                "canReleaseLoading" to canReleaseInitialLoading
            ),
            event = if (hasRenderablePage) "renderer_page_ready" else "renderer_page_pending"
        )
        if (!hasRenderablePage) return
        notifyTtsPageVisible(chapterIndex, pageInChapter, origin)
        // A TXT opened through the fast index may not be able to resolve an old
        // character anchor until the semantic index replaces the virtual chunks.
        // The first renderable page can clear the loading state independently.
        val keepLoadingForPendingRestore = !canReleaseInitialLoading
        if (keepLoadingForPendingRestore) return
        if (_uiState.value.isLoading) {
            _uiState.value = _uiState.value.copy(isLoading = false)
            // 🔥 如果是恢复进度（pendingPageFraction > 0），不在此处 saveProgress
            // ReaderScreen 会在跳转到正确页面后再触发保存
            if (!hasPendingReaderRestore(
                    _uiState.value.pendingReaderPosition,
                    _uiState.value.pendingPageFraction
                )
            ) {
                saveProgress()
            }
            return
        }
        if (hasPendingRestore && !reachedPendingPosition) return
        scheduleProgressSave()
    }

    /**
     * 双页对开模式右半页切换回调。
     */
    fun onSpreadPageChanged(
        rightGlobalPage: Int,
        rightChapterIndex: Int,
        rightPageInChapter: Int,
        rightChapterTotalPages: Int
    ) {
        if (textCallbacksBlocked) return
        val currentState = _uiState.value
        if (currentState.readerWritingMode.usesContinuousScroll(
                currentState.pageTransition,
                currentState.eInkModeEnabled
            )
        ) return
        _uiState.value = currentState.copy(
            rightPageIndex = rightPageInChapter.takeIf { it >= 0 },
            rightChapterIndex = rightChapterIndex.takeIf { it >= 0 },
            rightChapterTotalPages = rightChapterTotalPages.takeIf { it > 0 }
        )
        scheduleProgressSave()
    }

    fun startTts(restoreSavedPosition: Boolean = true) {
        val state = _uiState.value
        val book = state.book ?: return
        if (!state.useNewEngine || state.isLoading) return
        val startChapter = state.currentChapterIndex
        val isMarkdown = book.format == BookFormat.MARKDOWN
        val isContinuousScroll = isMarkdown || state.readerWritingMode.usesContinuousScroll(
            state.pageTransition,
            state.eInkModeEnabled
        )
        // 连续滚动模式下 currentPageIndex 是 scaled 值（chapterFraction * CONTINUOUS_PROGRESS_SCALE），
        // 且分页引擎未按当前排版工作。改用“章节内滚动比例 × 章节文本长度”换算起始字符偏移，
        // 否则起始页会退化为 0，从本章第一句开始朗读。
        val continuousChapterFraction = state.currentPageIndex.toFloat() / CONTINUOUS_PROGRESS_SCALE
        val source = ReflowTtsPageSource(
            layoutEngine = pageLayoutEngine,
            chapterCount = state.chapterCount,
            chineseMode = state.chineseMode,
            chapterProvider = { chapterIndex ->
                withContext(Dispatchers.IO) { getChapterText(chapterIndex) }
            }
        )
        if (!isContinuousScroll) {
            startTtsSession(
                bookId = book.id,
                bookTitle = book.title,
                source = source,
                startChapter = startChapter,
                startPage = state.currentPageIndex,
                restoreSavedPosition = restoreSavedPosition
            )
            return
        }
        viewModelScope.launch {
            val viewportOffset = if (isMarkdown) readerLocatorCharacter(state.epubLocatorJson)
                else continuousViewportCharacter?.takeIf { it.first == startChapter }?.second
            val startOffset = viewportOffset ?: run {
                val chapterLength = withContext(Dispatchers.IO) { getChapterText(startChapter)?.length ?: 0 }
                continuousStartCharacterOffset(continuousChapterFraction, chapterLength)
            }
            startTtsSession(
                bookId = book.id,
                bookTitle = book.title,
                source = source,
                startChapter = startChapter,
                startPage = 0,
                startCharacterOffset = startOffset,
                restoreSavedPosition = restoreSavedPosition
            )
        }
    }

    internal fun startBookLayoutTts(
        webPageProvider: suspend (chapterIndex: Int, pageIndex: Int) -> EpubPageText?,
        restoreSavedPosition: Boolean = true,
        startCharacterOffset: Int? = null
    ) {
        val state = _uiState.value
        val book = state.book ?: return
        if (!state.useNewEngine || state.isLoading) return
        val source = OriginalLayoutEpubTtsPageSource(
            chapterCount = state.chapterCount,
            webPageProvider = webPageProvider,
            chapterTextProvider = { chapterIndex ->
                withContext(Dispatchers.IO) {
                    // Background-only chapters must use the same offsets as the rendered chapter.
                    runCatching { getRenderSession()?.searchText(chapterIndex) }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: getChapterText(chapterIndex)
                            ?.toString()
                            ?.replace('\uFFFC', ' ')
                }
            }
        )
        startTtsSession(
            book.id,
            book.title,
            source,
            state.currentChapterIndex,
            state.currentPageIndex,
            startCharacterOffset = startCharacterOffset,
            restoreSavedPosition = restoreSavedPosition
        )
    }

    fun startPdfTts(
        filePath: String,
        currentPage: Int,
        pageCount: Int,
        restoreSavedPosition: Boolean = true
    ) {
        val book = _uiState.value.book ?: return
        if (filePath.isBlank() || pageCount <= 0) return
        startTtsSession(
            book.id,
            book.title,
            source = PdfTtsPageSource(pageCount) { pdfPageIndex ->
                pdfTtsPageText(filePath, pdfPageIndex, pageCount)
            },
            startChapter = currentPage.coerceIn(0, pageCount - 1),
            startPage = 0,
            restoreSavedPosition = restoreSavedPosition
        )
    }

    private fun startTtsSession(
        bookId: String,
        bookTitle: String,
        source: TtsPageSource,
        startChapter: Int,
        startPage: Int,
        startCharacterOffset: Int? = null,
        restoreSavedPosition: Boolean = true
    ) {
        _ttsManualResumeSentence.value = _ttsSentencePosition.value
        listeningReaderSession.follow()
        ttsController.setReaderAttached(bookId, true)
        ContextCompat.startForegroundService(
            context,
            TtsForegroundService.startIntent(context, bookTitle)
        )
        viewModelScope.launch {
            val result = ttsController.start(
                bookId = bookId,
                source = ttsSourceLifetime.retain(source),
                startChapter = startChapter,
                startPage = startPage,
                startCharacterOffset = startCharacterOffset,
                restoreSavedPosition = restoreSavedPosition
            )
            if (result.isFailure) {
                _ttsState.value = _ttsState.value.copy(
                    errorMessage = ttsErrorMessage(result.exceptionOrNull())
                )
                context.stopService(android.content.Intent(context, TtsForegroundService::class.java))
            }
        }
    }

    private suspend fun pdfTtsPageText(
        filePath: String,
        pdfPageIndex: Int,
        pageCount: Int
    ): String = withContext(Dispatchers.IO) {
        if (pdfPageIndex !in 0 until pageCount) {
            throw IllegalStateException("No readable text found in this PDF page")
        }
        try {
            pdfTextExtractor.extractPages(File(filePath), setOf(pdfPageIndex))[pdfPageIndex]
        } catch (error: Exception) {
            throw IllegalStateException("Unable to extract PDF text", error)
        }?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("No readable text found in this PDF page")
    }

    fun onPdfTtsPageVisible(bookId: String, pdfPageIndex: Int) {
        notifyTtsPageVisible(pdfPageIndex, 0)
    }

    private fun ttsErrorMessage(error: Throwable?): String = when {
        error?.message == "No readable text found in this PDF page" ->
            context.getString(R.string.pdf_convert_error_no_text)
        error?.message == "Unable to extract PDF text" ->
            context.getString(R.string.pdf_convert_error_storage)
        error === ExternalTtsException.MissingApiKey ->
            context.getString(R.string.external_tts_error_missing_key)
        error === ExternalTtsException.InsecureEndpoint ->
            context.getString(R.string.external_tts_error_insecure_endpoint)
        error === ExternalTtsException.Unauthorized ->
            context.getString(R.string.external_tts_error_unauthorized)
        error === ExternalTtsException.RateLimited ->
            context.getString(R.string.external_tts_error_rate_limited)
        error === ExternalTtsException.InvalidAudio ->
            context.getString(R.string.external_tts_error_invalid_audio)
        error is ExternalTtsException.Network ->
            context.getString(R.string.external_tts_error_network)
        error is ExternalTtsException.Service ->
            context.getString(R.string.external_tts_error_service)
        error is ExternalTtsException.InvalidConfiguration ->
            context.getString(R.string.external_tts_error_configuration)
        error is SystemTtsException.EngineUnavailable ->
            context.getString(R.string.tts_engine_unavailable_error)
        error is SystemTtsException.Initialization ||
            error is SystemTtsException.LanguageUnavailable ->
            context.getString(R.string.tts_unavailable)
        error is SystemTtsException.Playback ->
            context.getString(R.string.tts_playback_error)
        error is SystemTtsException.ProsodyRejected ->
            context.getString(R.string.tts_prosody_rejected_error)
        error?.message == "No readable text found" ->
            context.getString(R.string.tts_no_readable_text)
        else -> context.getString(R.string.tts_playback_error)
    }

    fun stopTts() {
        ttsController.stop()
    }

    fun isListeningToThisBook(): Boolean = ttsController.activeBookId.value == bookId &&
        ttsController.playbackState.value != TtsPlaybackState.IDLE

    fun toggleTtsSession(onStart: () -> Unit) {
        if (isListeningToThisBook()) stopTts() else onStart()
    }

    fun playOrPauseTts(onStart: () -> Unit) {
        if (isListeningToThisBook()) toggleTtsPlayPause() else onStart()
    }

    private var ttsExitDecisionBusy = false

    fun requestTtsReaderExit(onAsk: () -> Unit, onExit: (Boolean) -> Unit) {
        if (ttsExitDecisionBusy) return
        ttsExitDecisionBusy = true
        viewModelScope.launch {
            try {
                val choice = dataStoreManager.ttsContinueOnReaderExit.first()
                when {
                    !isListeningToThisBook() -> onExit(false)
                    choice == null || (choice && dataStoreManager.ttsFloatingWindow.first() &&
                        !android.provider.Settings.canDrawOverlays(context)) -> onAsk()
                    else -> onExit(choice)
                }
            } finally { ttsExitDecisionBusy = false }
        }
    }

    fun chooseTtsReaderExit(keepListening: Boolean, remember: Boolean, onExit: (Boolean) -> Unit) {
        if (ttsExitDecisionBusy) return
        ttsExitDecisionBusy = true
        viewModelScope.launch {
            try {
                if (remember) dataStoreManager.saveTtsContinueOnReaderExit(keepListening)
                onExit(keepListening)
            } finally { ttsExitDecisionBusy = false }
        }
    }

    fun continueTtsOutsideReader(onReady: () -> Unit) {
        ttsController.leaveReader(bookId)
        onReady()
    }

    fun toggleTtsPlayPause() {
        if (ttsController.activeBookId.value != bookId) return
        when (ttsController.playbackState.value) {
            TtsPlaybackState.PLAYING -> ttsController.pause()
            TtsPlaybackState.PAUSED -> ttsController.resume()
            else -> Unit
        }
    }

    fun ttsSkipForward() {
        ttsController.skip(forward = true)
    }

    fun ttsSkipBackward() {
        ttsController.skip(forward = false)
    }

    /** 听书进行中双击某句：朗读从该句开始，阅读页保持不动。 */
    fun openFullScreenTts(activityContext: Context) {
        val bookId = ttsController.activeBookId.value ?: return
        FullScreenTtsActivity.launch(activityContext, bookId, ttsController.currentSessionId)
    }

    fun seekTtsToSentence(chapterIndex: Int, characterOffset: Int) {
        // 只允许调整当前这本书的朗读会话，避免影响其他书籍或已停止的会话。
        if (_ttsState.value.activeBookId != bookId) return
        enableListeningReaderFollow()
        ttsController.seekTo(
            chapterIndex = chapterIndex.coerceAtLeast(0),
            characterOffset = characterOffset.coerceAtLeast(0)
        )
    }

    fun setTtsPauseDuration(duration: TtsPauseDuration) = ttsController.setPauseDuration(duration)

    fun setTtsSpeechRate(rate: Float) {
        viewModelScope.launch { ttsController.setSpeechRate(rate) }
    }

    fun setTtsSpeechRateMode(mode: TtsProsodyMode) {
        viewModelScope.launch { ttsController.setSpeechRateMode(mode) }
    }

    fun setTtsPitch(pitch: Float) {
        viewModelScope.launch { ttsController.setPitch(pitch) }
    }

    fun setTtsPitchMode(mode: TtsProsodyMode) {
        viewModelScope.launch { ttsController.setPitchMode(mode) }
    }

    fun clearTtsError() {
        _ttsState.value = _ttsState.value.copy(errorMessage = null)
    }

    fun setSleepTimer(minutes: Int) = ttsController.setSleepTimer(minutes)

    fun cancelSleepTimer() = ttsController.cancelSleepTimer()

    /** WebView 分页完成后调用 */
    fun onPaginationDone() {
        if (_uiState.value.isLoading) {
            _uiState.value = _uiState.value.copy(isLoading = false)
        }
        ReaderOpenPerformance.updateState(
            bookId = bookId,
            phase = "pagination_done",
            isLoading = _uiState.value.isLoading,
            pageReady = _uiState.value.pageReady,
            chapterIndex = _uiState.value.currentChapterIndex,
            pageIndex = _uiState.value.currentPageIndex,
            totalPages = _uiState.value.totalPages,
            event = "pagination_done"
        )
    }

    fun clearPendingPageFraction() {
        _uiState.value = _uiState.value.copy(
            pendingPageFraction = 0f,
            pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
            pendingReaderPosition = null
        )
    }

    internal fun completeContinuousRestore(txtEditRevision: Long) {
        val state = _uiState.value
        if (state.txtEditRevision != txtEditRevision) return
        clearPendingPageFraction()
        if (state.pageReady && state.pendingReaderPosition != null &&
            txtEditRevision > 0 && txtEditRevision == state.contentRevision
        ) {
            scheduleProgressSave()
        }
        if (_uiState.value.pageReady) scheduleProgressSave()
    }

    /** 直接保存进度（PDF 竖向滚动用） */
    fun saveProgressDirect(bookId: String, progress: Float) {
        if (_uiState.value.book?.format?.supportsEpubFeatures == true) return
        val p = progress.coerceIn(0f, 1f)
        _uiState.value = _uiState.value.let { state ->
            val currentBook = state.book
            if (currentBook?.id == bookId) {
                state.copy(book = currentBook.copy(readingProgress = p))
            } else {
                state
            }
        }
        viewModelScope.launch {
            bookRepository.updateReadingProgress(bookId, p)
            bookRepository.updateLastReadTime(bookId, System.currentTimeMillis())
        }
    }

    /** 预加载缓存：key=章节索引，value=HTML，最大 24 条（激进预加载需要更大窗口） */
    private val preloadCache = java.util.Collections.synchronizedMap(object : LinkedHashMap<Int, String>(26, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, String>?): Boolean {
            return size > 24
        }
    })

    /** 预加载相邻章节（激进策略：进入章节即触发，大幅提前预加载窗口） */
    fun preloadAdjacentChapters() {
        if (textCallbacksBlocked) return
        if (!openWorkGate.released) {
            openWorkGate.schedule("preload") { preloadAdjacentChapters() }
            return
        }
        val state = _uiState.value
        if (state.totalPages <= 0 || state.book?.format?.isRasterPageFormat == true || state.epubComicReader) return
        val progress = state.currentPageIndex.toFloat() / state.totalPages
        preloadChapters(buildList {
            add(state.currentChapterIndex + 1)
            if (progress >= 0.3f) add(state.currentChapterIndex + 2)
            if (state.currentPageIndex <= 8) add(state.currentChapterIndex - 1)
            if (state.currentPageIndex <= 3) add(state.currentChapterIndex - 2)
        })
    }

    /** 获取章节 HTML（优先用缓存，缓存不再 one-shot 删除，由 LRU 自动淘汰） */
    fun getChapterHtml(index: Int): String {
        preloadCache[index]?.let { cached ->
            return cached
        }
        // 缓存 miss，从 parser 获取并写入缓存
        val optimize = _uiState.value.optimizeLayout
        val html = parser?.getChapterHtml(index, optimize) ?: ""
        if (html.isNotEmpty()) {
            preloadCache[index] = html
        }
        return html
    }

    /** 获取相邻章节 HTML（用于预渲染，不清除缓存） */
    fun getAdjacentChapterHtml(index: Int): String? {
        return preloadCache[index] ?: try {
            val html = parser?.getChapterHtml(index)
            if (html != null) preloadCache[index] = html
            html
        } catch (_: Exception) { null }
    }

    /** 获取章节纯文本（TXT/EPUB 格式用，用于 StaticLayout 排版）。
     *  返回 CharSequence 支持标题格式化（Spannable）。
     *
     *  contentWidthPx 非空表示调用方（连续滚动阅读器）已量出真实内容宽度；
     *  用它刷新解析器的图片基准宽度，插图尺寸才能跟随左右边距。
     *
     *  滚动与分页共用保留原字符的测量 span，由 ReaderTextPainter 按原字形绘制。
     */
    fun getChapterText(
        index: Int,
        contentWidthPx: Int? = null,
        contentHeightPx: Int? = null
    ): CharSequence? = buildChapterText(
        index,
        contentWidthPx,
        contentHeightPx,
        frameworkDrawsText = false
    )

    /** Keep only page counts and character boundaries; background work never fills the layout LRU. */
    /**
     * The reader screen asks for this on every recomposition (each page turn changes the state).
     * The rule and note part decodes every note's style JSON, so it is kept until one of the
     * immutable lists it was built from is replaced.
     */
    private class PaginationStyleIdentity(
        val rules: List<HighlightRule>,
        val notes: List<Note>,
        val fonts: Any?,
        val value: String
    )
    private var paginationStyleIdentity: PaginationStyleIdentity? = null

    internal fun paginationContentIdentity(): String {
        val state = _uiState.value
        val ruleList = highlightRules.value
        val noteList = _readerNotes.value
        val fonts = state.customFonts
        val styles = paginationStyleIdentity?.takeIf {
            it.rules === ruleList && it.notes === noteList && it.fonts === fonts
        }?.value ?: run {
            fun metricStyle(style: RuleStyle): String? = if (style.fontWeight >= 600 || style.italic || style.fontType.isNotBlank())
                listOf(style.fontWeight, style.italic, style.fontType,
                    readerPaginationFontKey(context, style.fontType,
                        fonts.firstOrNull { it.fontTypeKey == style.fontType }?.path,
                        style.fontWeight)).joinToString("|") else null
            val rules = ruleList.filter { it.enabled }.mapNotNull { rule ->
                metricStyle(RuleStyle(rule.textColor, rule.underlineMode, rule.underlineOffset,
                    rule.underlineWidth, rule.fontWeight, rule.isItalic, rule.fontType))?.let {
                    listOf(rule.pattern, rule.targetScope, rule.position, it).joinToString("|")
                }
            }
            val notes = noteList.mapNotNull { note ->
                note.styleSnapshotJson?.let(RuleStyleJson::decode)?.let { style -> metricStyle(style)?.let {
                    listOf(note.chapterIndex, note.startPosition, note.endPosition, it).joinToString("|")
                } }
            }
            val typographyVersion = if (rules.isEmpty() && notes.isEmpty()) "" else "rule-typeface-v2|"
            ("$typographyVersion$rules|$notes").also {
                paginationStyleIdentity = PaginationStyleIdentity(ruleList, noteList, fonts, it)
            }
        }
        val replacementKey = replacementProgram.cacheKey
        val spacingOverride = state.activeThemeSettingsForMode(activeReaderThemeDark).publisherParagraphSpacingOverride
        return paginationHash(state.paginationContentKey() + "|gap=$spacingOverride|" + styles +
            if (replacementKey.isEmpty()) "" else "|replacement-v2:$replacementKey")
    }

    internal suspend fun indexBookPages(generation: Long, countMissing: Boolean = true) = kotlinx.coroutines.coroutineScope {
        val book = _uiState.value.book ?: return@coroutineScope
        val signature = pageLayoutEngine.paginationSignature()
        val cache = ReaderPageIndexCache.open(context, book, signature, pageLayoutEngine.bookPages.value.chapterCounts.size)
        if (pageLayoutEngine.bookPages.value.generation != generation || pageLayoutEngine.paginationSignature() != signature) {
            cache.close()
            return@coroutineScope
        }
        cache.restored?.let { pageLayoutEngine.restoreBookPages(it, generation) }
        nativePageIndexCache = cache
        nativePageIndexGeneration = generation
        val writer = launch {
            pageLayoutEngine.bookPages.collect { pages -> if (pages.generation == generation) cache.submit(pages) }
        }
        try {
            if (countMissing && pageLayoutEngine.bookPages.value.totalPages == null) {
                val chapter = _uiState.value.currentChapterIndex
                if (pageLayoutEngine.bookPages.value.chapterCounts.getOrNull(chapter) == null) {
                    chapterTextForPageIndex(chapter)?.let { pageLayoutEngine.measurePageCount(chapter, it, generation) }
                }
                countMissingBookPages(generation)
            }
            // Also persist chapters confirmed later by foreground navigation when statistics
            // are disabled, incomplete, or a chapter failed to load in the background.
            kotlinx.coroutines.awaitCancellation()
        } finally {
            writer.cancel()
            if (pageLayoutEngine.bookPages.value.generation == generation) cache.submit(pageLayoutEngine.bookPages.value)
            cache.close()
            if (nativePageIndexCache === cache) {
                nativePageIndexCache = null
                nativePageIndexGeneration = null
            }
        }
    }

    private suspend fun countMissingBookPages(generation: Long) {
        pageLayoutEngine.indexMissingPages(generation) { chapter ->
            chapterTextForPageIndex(chapter)
        }
    }

    internal suspend fun chapterTextForViewport(chapter: Int, width: Int, height: Int): CharSequence? = withContext(Dispatchers.IO) {
        buildChapterText(chapter, width, height, frameworkDrawsText = false, backgroundPagination = true)
    }

    private suspend fun chapterTextForPageIndex(chapter: Int): CharSequence? = try {
        withContext(Dispatchers.IO) {
            com.huangder.lumibooks.util.performance.tracePerformance("Reader.pagination.chapterText") {
                buildChapterText(chapter, pageLayoutEngine.visibleWidth, pageLayoutEngine.visibleHeight,
                    frameworkDrawsText = false, backgroundPagination = true)
            }
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        android.util.Log.w("ReaderBookPages", "Cannot count chapter $chapter", error)
        null
    }

    /**
     * 供框架直接绘制正文的通道使用（上下滚动模式的原生 TextView）。
     *
     * 保留独立加载入口以维持连续模式的图片尺寸规则；标点测量与分页模式一致。
     */
    fun getFrameworkDrawnChapterText(index: Int, contentWidthPx: Int? = null): CharSequence? =
        buildChapterText(index, contentWidthPx, contentHeightPx = 0, frameworkDrawsText = true)

    /** Fast first-screen path for continuous EPUB reading. */
    internal fun getFrameworkDrawnChapterPreview(index: Int, contentWidthPx: Int? = null): ContinuousChapterPreview? {
        if (parser.epubParserOrNull == null) return null
        var isComplete = false
        val text = buildChapterText(
            index,
            contentWidthPx,
            contentHeightPx = 0,
            frameworkDrawsText = true,
            previewChars = 6_000,
            onPreviewCompleteness = { isComplete = it }
        ) ?: return null
        return ContinuousChapterPreview(text, isComplete)
    }

    private fun buildChapterText(
        index: Int,
        contentWidthPx: Int?,
        contentHeightPx: Int?,
        frameworkDrawsText: Boolean,
        previewChars: Int? = null,
        onPreviewCompleteness: ((Boolean) -> Unit)? = null,
        backgroundPagination: Boolean = false,
        trackReplacement: ((ReplacementResult) -> Unit)? = null
    ): CharSequence? {
        val activeParser = parser
        if (activeParser is com.huangder.lumibooks.util.parser.MarkdownParser) return if (index == 0) activeParser.searchText else null
        val state = _uiState.value
        val program = replacementProgram
        val epubTextSizePx = state.fontSize * context.resources.displayMetrics.density
        val spacingOverride = state.activeThemeSettingsForMode(activeReaderThemeDark).publisherParagraphSpacingOverride
        val continuousEpub = activeParser.epubParserOrNull?.takeIf {
            frameworkDrawsText && contentWidthPx != null
        }
        if (contentWidthPx != null && continuousEpub == null && !backgroundPagination && !frameworkDrawsText) {
            if (contentHeightPx != null) {
                updateReaderContentSize(contentWidthPx, contentHeightPx)
            } else {
                updateReaderContentWidth(contentWidthPx)
            }
        }
        fun decode(): CharSequence? = try {
            if (backgroundPagination && activeParser.epubParserOrNull != null) {
                val epub = activeParser.epubParserOrNull!!
                epub.getChapterContentForPagination(index,
                    contentWidthPx ?: epub.contentWidth, contentHeightPx ?: epub.contentHeight,
                    textSizePx = epubTextSizePx, spacingOverride = spacingOverride)
            } else if (continuousEpub != null) {
                if (previewChars != null && !program.active) {
                    continuousEpub.getChapterContentPreview(index, contentWidthPx!!, 0, previewChars,
                        textSizePx = epubTextSizePx, spacingOverride = spacingOverride).also {
                        onPreviewCompleteness?.invoke(it.isComplete)
                    }.text
                } else {
                    onPreviewCompleteness?.invoke(true)
                    continuousEpub.getChapterContent(index, contentWidthPx!!, 0, textSizePx = epubTextSizePx, spacingOverride = spacingOverride)
                }
            }
            else if (activeParser.epubParserOrNull != null) {
                val epub = activeParser.epubParserOrNull!!
                epub.getChapterContent(index, epub.contentWidth, epub.contentHeight, textSizePx = epubTextSizePx, spacingOverride = spacingOverride)
            }
            else activeParser?.getChapterContent(index)
        } catch (_: Exception) { null }
        val raw = if (firstChapterDecodeTraced.compareAndSet(false, true)) {
            ReaderOpenPerformance.traceStage(bookId, ReaderOpenStage.FIRST_CHAPTER_DECODE) {
                decode()
            }
        } else {
            decode()
        } ?: return null
        // Keep the open trace useful for cold versus warm EPUB launches. The parser owns the
        // persistent cache because it also knows whether the current request reused source HTML.
        if (firstChapterDecodeTraced.get() && activeParser.epubParserOrNull != null) {
            activeParser.epubParserOrNull!!.consumeLastPersistedChapterCacheHit()?.let { hit ->
                ReaderOpenPerformance.recordDiagnosticEvent(
                    bookId = bookId,
                    event = if (hit) "chapter_cache_hit" else "chapter_cache_miss",
                    attributes = mapOf(
                        "chapter" to index,
                        "persistent" to true,
                        "width" to (contentWidthPx ?: 0)
                    )
                )
            }
        }
        if (raw.isEmpty()) return raw

        val isTxt = raw !is Spanned
        val txtReplacement = if (isTxt) canvasReplacement(index, raw, program)?.takeIf { it.offsets.changed } else null
        val input = txtReplacement?.display ?: raw
        val formattingEdits = if (txtReplacement != null) ReplacementFormattingEdits() else null
        var skipFirstParagraphIndent = false
        fun chapterText(value: CharSequence, edits: ReplacementFormattingEdits?): CharSequence = if (isTxt) {
            // 只有解析器识别出的真实章节标题才加大加粗。无目录 TXT 的章节标题是
            // “第 N 章 + 正文摘要”的合成值，不能把原始首段整行误当成标题。
            val newlineIdx = value.indexOf('\n')
            if (newlineIdx > 0) {
                val title = value.substring(0, newlineIdx)
                val parsedChapterTitle = state.chapterTitles.getOrNull(index).orEmpty()
                if (shouldStyleTxtChapterTitle(title, parsedChapterTitle)) {
                    skipFirstParagraphIndent = true
                    val body = value.substring(newlineIdx + 1)
                    edits?.record(newlineIdx + 1, "", "\n")
                    val spannable = SpannableString("$title\n\n$body")
                    val titleEnd = title.length
                    spannable.setSpan(
                        AbsoluteSizeSpan(txtChapterTitleFontSize(state.fontSize), true),
                        0,
                        titleEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    spannable.setSpan(
                        StyleSpan(Typeface.BOLD),
                        0,
                        titleEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    spannable
                } else {
                    value
                }
            } else {
                value
            }
        } else {
            value
        }
        val chapterText = chapterText(input, formattingEdits)

        // EpubParser has already applied paragraph spacing and indentation while decoding HTML.
        // Rebuilding the same 400K+ Spanned here is both redundant and quadratic on Android's
        // SpannableStringBuilder, which can block the main thread when Compose asks for a preview.
        val formatted = if (isTxt) {
            val formattingKey = TxtFormattingKey(
                chapterIndex = index,
                contentWidthPx = contentWidthPx,
                fontSize = state.fontSize,
                firstLineIndent = state.firstLineIndent,
                paragraphSpacing = state.paragraphSpacing,
                chapterTitle = state.chapterTitles.getOrNull(index),
                skipFirstParagraphIndent = skipFirstParagraphIndent
            )
            fun format(text: CharSequence, edits: ReplacementFormattingEdits?) = ReaderParagraphFormatter.format(
                text = text,
                indentCharacters = state.firstLineIndent,
                textSizePx = state.fontSize * context.resources.displayMetrics.scaledDensity,
                paragraphSpacingPx = state.paragraphSpacing * context.resources.displayMetrics.density,
                skipFirstNonEmptyParagraph = skipFirstParagraphIndent,
                onEdit = edits?.let { it::record }
            )
            if (txtReplacement != null) {
                val display = format(chapterText, formattingEdits)
                if (trackReplacement != null) {
                    val sourceEdits = ReplacementFormattingEdits()
                    skipFirstParagraphIndent = false
                    val source = format(chapterText(raw, sourceEdits), sourceEdits)
                    trackReplacement(ReplacementResult(source.toString(), display.toString(),
                        sourceEdits.stages(reverse = true) + txtReplacement.stages + formattingEdits!!.stages()))
                }
                display
            } else txtFormattingCache[formattingKey] ?: format(chapterText, null).also { txtFormattingCache[formattingKey] = it }
        } else {
            chapterText
        }
        // 章首标题保留原书对齐，正文按阅读器设置排版。
        val titleParagraphEnd = chapterTitleParagraphEnd(
            formatted,
            state.chapterTitles.getOrNull(index)
        )
        val aligned = applyReaderTextAlignment(formatted, state.textAlignment, titleParagraphEnd)
        val replacement = if (isTxt) null else canvasReplacement(index, aligned, program)
        val display = if (replacement != null && replacement.offsets.changed) {
            trackReplacement?.invoke(replacement)
            replacement.styledDisplay(aligned)
        } else aligned
        if (trackReplacement != null) return display
        // Width-less text queries (search, notes, TTS) need the actual empty result.
        val text = if (frameworkDrawsText || contentWidthPx != null || backgroundPagination) {
            display.forReplacedChapterLayout(txtReplacement ?: replacement)
        } else display
        val styledDisplay = applyHighlightRuleStyles(index, text)
        val punctuated = formatReaderPunctuation(styledDisplay, state.punctuationWidth)
        // 竖排由独立排版器逐字度量，不识别横排标点挤压 span。
        if (state.readerWritingMode.isVertical) return punctuated
        val styled = prepareReaderEnglishHyphenation(punctuated)
        if (state.punctuationWidth == ReaderPunctuationWidth.FULL || usesReaderEnglishHyphenation(styled)) return styled
        return applyReaderPunctuationCompression(
            styled,
            frameworkDrawsText = frameworkDrawsText
        )
    }

    fun exportReaderThemeBundle(uri: Uri, suiteId: String, onResult: (Result<Unit>) -> Unit = {}) {
        val theme = _uiState.value.readerThemeSuites.firstOrNull { it.id == suiteId }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                requireNotNull(theme) { "Theme no longer exists" }
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                        writer.write(com.huangder.lumibooks.domain.model.LumiThemeBundleCodec.encode(listOf(theme)))
                    }
                } ?: error("Unable to open export file")
            }
            withContext(Dispatchers.Main.immediate) { onResult(result) }
        }
    }

    fun importReaderThemeBundle(
        uri: Uri,
        onResult: (Result<ReaderThemeImportReport>) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            var stagedDirectory: File? = null
            val previousBackgrounds = _uiState.value.customReaderBackgrounds
            val previousFonts = _uiState.value.customFonts
            val missingBackgroundImages = linkedSetOf<String>()
            val result: Result<Int> = try {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to open theme file")
                val imported = decodeReaderThemeInput(
                    bytes,
                    onStagedDirectory = { directory -> stagedDirectory = directory },
                    onMissingBackgroundImage = { imageName -> missingBackgroundImages += imageName }
                )
                require(imported.isNotEmpty()) { "Theme bundle is empty" }

                // External ZIP imports write assets before the suite is published. Wait until
                // the durable lists contain every referenced custom selection so the reader
                // does not briefly render a day fallback after a successful import.
                val requiredBackgroundKeys = imported
                    .flatMap { suite ->
                        buildList {
                            add(suite.settings)
                            suite.lightSettings?.let(::add)
                            suite.darkSettings?.let(::add)
                            add(suite.bookLayoutSettings)
                            suite.bookLayoutLightSettings?.let(::add)
                            suite.bookLayoutDarkSettings?.let(::add)
                        }
                    }
                    .flatMap { settings -> listOf(settings.backgroundSelection, settings.backgroundColorSelection) }
                    .filter { it.startsWith("custom:") }
                    .toSet()
                val persistedBackgrounds = if (stagedDirectory != null) {
                    dataStoreManager.customReaderBackgrounds.first { backgrounds ->
                        requiredBackgroundKeys.all { key -> backgrounds.any { it.selectionKey == key } }
                    }
                } else {
                    dataStoreManager.customReaderBackgrounds.first()
                }
                val persistedFonts = dataStoreManager.customFonts.first()
                val state = _uiState.value.copy(
                    customReaderBackgrounds = persistedBackgrounds,
                    customFonts = persistedFonts
                )
                val existingIds = state.readerThemeSuites.mapTo(mutableSetOf()) { it.id }
                val existingNames = state.readerThemeSuites.mapNotNull { it.customName }
                    .mapTo(mutableSetOf()) { it.lowercase() }
                val copies = imported.map { suite ->
                    val baseName = suite.customName?.takeIf(String::isNotBlank) ?: "LUMI Theme"
                    var name = baseName
                    var suffix = 1
                    while (name.lowercase() in existingNames) {
                        name = if (suffix == 1) {
                            context.getString(R.string.theme_bundle_copy_name, baseName)
                        } else {
                            context.getString(R.string.theme_bundle_copy_name_number, baseName, suffix)
                        }
                        suffix++
                    }
                    existingNames += name.lowercase()
                    var id = UUID.randomUUID().toString()
                    while (!existingIds.add(id)) id = UUID.randomUUID().toString()
                    suite.copy(id = id, customName = name)
                }
                val merged = ReaderThemeSuites.normalized(state.readerThemeSuites + copies)
                _uiState.value = state.copy(readerThemeSuites = merged)
                dataStoreManager.saveReaderThemeSuiteState(
                    merged,
                    state.globalActiveReaderThemeSuiteId,
                    applyActiveSuite = false,
                    activeBookLayoutSuiteId = state.globalActiveBookLayoutThemeSuiteId
                )
                Result.success(copies.size)
            } catch (error: Throwable) {
                // Do not leave fonts/backgrounds from a rejected file behind.
                runCatching { dataStoreManager.saveCustomReaderBackgrounds(previousBackgrounds) }
                runCatching { dataStoreManager.saveCustomFonts(previousFonts) }
                _uiState.update {
                    it.copy(customReaderBackgrounds = previousBackgrounds, customFonts = previousFonts)
                }
                Result.failure(error)
            }
            if (result.isFailure) stagedDirectory?.deleteRecursively()
            val report = result.map { ReaderThemeImportReport(it, missingBackgroundImages.toList()) }
            withContext(Dispatchers.Main.immediate) { onResult(report) }
        }
    }

    /** Accepts LUMI JSON/ZIP and common external `readConfig.json` theme ZIPs. */
    private suspend fun decodeReaderThemeInput(
        bytes: ByteArray,
        onStagedDirectory: (File) -> Unit,
        onMissingBackgroundImage: (String) -> Unit
    ): List<ReaderThemeSuite> {
        val text = bytes.toString(StandardCharsets.UTF_8)
        if (text.trimStart().startsWith("{") || text.trimStart().startsWith("[")) {
            return com.huangder.lumibooks.domain.model.LumiThemeBundleCodec.decode(text)
        }

        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream().buffered()).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                if (!entry!!.isDirectory) {
                    val name = entry!!.name.replace('\\', '/')
                    require(name.length <= 512) { "Invalid ZIP entry name" }
                    val content = zip.readBytes()
                    require(content.size <= MAX_THEME_ASSET_BYTES) { "Theme asset is too large" }
                    entries[name] = content
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        require(entries.isNotEmpty()) { "Theme ZIP is empty" }

        val lumiJson = entries.entries.firstOrNull { (name, content) ->
            name.substringAfterLast('/').equals("lumi-theme.json", ignoreCase = true) ||
                name.substringAfterLast('/').equals("lumi-theme-bundle.json", ignoreCase = true) ||
                (name.lowercase().endsWith(".json") &&
                    content.toString(StandardCharsets.UTF_8).contains("\"lumi-theme-bundle\""))
        }?.value
        if (lumiJson != null) {
            return com.huangder.lumibooks.domain.model.LumiThemeBundleCodec.decode(
                lumiJson.toString(StandardCharsets.UTF_8)
            )
        }

        val configEntry = entries.entries.firstOrNull {
            it.key.substringAfterLast('/').equals("readConfig.json", ignoreCase = true)
        } ?: error("ZIP 中未找到 LUMI 主题文件或 readConfig.json")
        val stage = File(context.filesDir, "theme_imports/${UUID.randomUUID()}").apply { mkdirs() }
        onStagedDirectory(stage)
        return importExternalReaderThemeZip(
            JSONObject(configEntry.value.toString(StandardCharsets.UTF_8)),
            entries,
            stage,
            onMissingBackgroundImage
        )
    }

    private suspend fun importExternalReaderThemeZip(
        config: JSONObject,
        entries: Map<String, ByteArray>,
        stage: File,
        onMissingBackgroundImage: (String) -> Unit
    ): List<ReaderThemeSuite> {
        val backgrounds = dataStoreManager.customReaderBackgrounds.first().toMutableList()
        val fonts = dataStoreManager.customFonts.first().toMutableList()
        val assetLookup = entries.entries.associateBy { it.key.substringAfterLast('/').lowercase() }
        val sharedFontType = config.optString("textFont").takeIf { it.isNotBlank() }?.let { fontName ->
            val asset = assetLookup[fontName.substringAfterLast('/').lowercase()]
                ?: error("ZIP 中未找到字体文件：$fontName")
            val id = UUID.randomUUID().toString().replace("-", "").take(12)
            val extension = fontName.substringAfterLast('.').lowercase().takeIf { it.length in 2..5 } ?: "ttf"
            val target = File(stage, "font_$id.$extension")
            target.writeBytes(asset.value)
            fonts += com.huangder.lumibooks.domain.model.CustomFontPreset(
                id = id,
                path = target.absolutePath,
                name = fontName.substringAfterLast('/')
            )
            "custom:$id"
        } ?: "system"

        fun settingsFor(dark: Boolean): ReaderThemeSettings {
            val imageName = config.optString(if (dark) "bgStrNight" else "bgStr")
            val bgType = config.optInt(
                if (dark) "bgTypeNight" else "bgType",
                config.optInt("bgType", 0)
            )
            val imageKey = imageName.substringAfterLast('/').lowercase()
            val isImage = bgType == 1 || bgType == 2 || assetLookup.containsKey(imageKey) ||
                imageKey.substringAfterLast('.', "").lowercase() in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
            val textColor = parseExternalReaderColor(
                config.optString(if (dark) "textColorNight" else "textColor")
            )
            val opacity = (config.optDouble("bgAlpha", 100.0) / 100.0).toFloat().coerceIn(0f, 1f)
            val base = if (isImage) {
                val asset = assetLookup[imageKey]
                if (asset == null) {
                    if (imageName.isNotBlank()) onMissingBackgroundImage(imageName)
                    ReaderThemeSuites.DAY_ID to ReaderThemeSuites.DAY_ID
                } else {
                    val imageId = UUID.randomUUID().toString()
                    val extension = imageName.substringAfterLast('.').lowercase().takeIf { it.length in 2..5 } ?: "jpg"
                    val target = File(stage, "background_$imageId.$extension")
                    target.writeBytes(asset.value)
                    val imagePreset = ReaderBackgroundPreset(
                        id = imageId,
                        type = ReaderBackgroundType.IMAGE,
                        value = target.absolutePath,
                        name = imageName.substringAfterLast('/')
                    )
                    backgrounds += imagePreset
                    val fallbackId = UUID.randomUUID().toString()
                    val fallbackColor = if (dark) {
                        parseExternalReaderColor(config.optString("bgStrEInk")) ?: 0xFF1A1A1A.toInt()
                    } else 0xFFFBFBFC.toInt()
                    backgrounds += ReaderBackgroundPreset(
                        id = fallbackId,
                        type = ReaderBackgroundType.COLOR,
                        value = String.format("#%08X", fallbackColor),
                        name = "${imageName.substringAfterLast('/')} fallback"
                    )
                    imagePreset.selectionKey to "custom:$fallbackId"
                }
            } else {
                val color = parseExternalReaderColor(imageName) ?: if (dark) 0xFF1A1A1A.toInt() else 0xFFFBFBFC.toInt()
                val colorId = UUID.randomUUID().toString()
                backgrounds += ReaderBackgroundPreset(
                    id = colorId,
                    type = ReaderBackgroundType.COLOR,
                    value = String.format("#%08X", color),
                    name = if (dark) "Imported dark" else "Imported light"
                )
                "custom:$colorId" to "custom:$colorId"
            }
            val (backgroundSelection, backgroundColorSelection) = base
            val textSize = config.optDouble("textSize", 16.0).toFloat().coerceAtLeast(1f)
            return ReaderThemeSettings(
                backgroundSelection = backgroundSelection,
                backgroundColorSelection = backgroundColorSelection,
                backgroundImageOpacity = opacity,
                textColor = textColor,
                fontSize = textSize,
                fontType = sharedFontType,
                bodyFontWeight = config.optDouble("textBold", 400.0).toFloat().coerceIn(100f, 900f),
                lineHeight = (1.35f + config.optDouble("lineSpacingExtra", 0.0).toFloat() / textSize).coerceIn(ReaderThemeSettings.LINE_HEIGHT_RANGE),
                letterSpacing = config.optDouble("letterSpacing", 0.0).toFloat(),
                paragraphSpacing = config.optDouble("paragraphSpacing", 2.0).toFloat(),
                firstLineIndent = if (config.optString("paragraphIndent").isNotBlank()) 2f else 0f,
                marginLeft = config.optDouble("paddingLeft", 38.0).toFloat(),
                marginRight = config.optDouble("paddingRight", 38.0).toFloat(),
                marginTop = config.optDouble("paddingTop", 64.0).toFloat(),
                marginBottom = config.optDouble("paddingBottom", 64.0).toFloat()
            )
        }

        val light = settingsFor(dark = false)
        val dark = settingsFor(dark = true)
        dataStoreManager.saveCustomReaderBackgrounds(backgrounds)
        dataStoreManager.saveCustomFonts(fonts)
        _uiState.update { it.copy(customReaderBackgrounds = backgrounds, customFonts = fonts) }
        return listOf(
            ReaderThemeSuite(
                id = UUID.randomUUID().toString(),
                customName = config.optString("name").trim().ifBlank { "Imported theme" },
                settings = light,
                lightSettings = light,
                darkSettings = dark
            )
        )
    }

    private fun parseExternalReaderColor(value: String): Int? = value.trim()
        .takeIf { it.isNotBlank() }
        ?.let { runCatching { android.graphics.Color.parseColor(it) }.getOrNull() }


    private var pendingImageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments? = null

    fun saveImageAdjustments(value: com.huangder.lumibooks.domain.model.ReaderImageAdjustments) {
        val settings = value.normalized()
        pendingImageAdjustments = settings
        _uiState.value = _uiState.value.copy(imageBrightness = settings.brightness,
            imageContrast = settings.contrast, imageSharpen = settings.sharpen)
        dataStoreManager.persistReaderImageAdjustments(bookId, settings)
    }
    fun saveImageBrightness(value: Float) = saveImageAdjustments(_uiState.value.imageAdjustments.copy(brightness = value))
    fun saveImageContrast(value: Float) = saveImageAdjustments(_uiState.value.imageAdjustments.copy(contrast = value))
    fun saveImageSharpen(value: Float) = saveImageAdjustments(_uiState.value.imageAdjustments.copy(sharpen = value))
    fun saveRasterHorizontalCropEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(rasterHorizontalCropEnabled = enabled,
            rasterManualCropEnabled = if (enabled) false else _uiState.value.rasterManualCropEnabled)
        viewModelScope.launch { dataStoreManager.saveRasterHorizontalCropEnabled(bookId, enabled) }
        if (enabled) viewModelScope.launch {
            dataStoreManager.saveRasterManualCrop(bookId, false, _uiState.value.rasterManualCrop)
        }
    }
    fun saveRasterManualCrop(enabled: Boolean, crop: RasterManualCrop = _uiState.value.rasterManualCrop) {
        val normalized = crop.normalized()
        _uiState.value = _uiState.value.copy(rasterManualCropEnabled = enabled,
            rasterManualCrop = normalized, rasterHorizontalCropEnabled = if (enabled) false else _uiState.value.rasterHorizontalCropEnabled)
        viewModelScope.launch { dataStoreManager.saveRasterManualCrop(bookId, enabled, normalized) }
        if (enabled) viewModelScope.launch { dataStoreManager.saveRasterHorizontalCropEnabled(bookId, false) }
    }

    fun previewRasterManualCrop(crop: RasterManualCrop) {
        _uiState.value = _uiState.value.copy(rasterManualCrop = crop.normalized())
    }

    private fun applyHighlightRuleStyles(chapterIndex: Int, text: CharSequence): CharSequence {
        val rules = highlightRules.value
        val knownRuleIds = rules.mapTo(mutableSetOf(), HighlightRule::id)
        val liveMatches = HighlightRuleMatcher.match(text, chapterIndex, rules)
        val detachedSnapshots = _readerNotes.value.asSequence()
            .filter { note ->
                note.chapterIndex == chapterIndex && note.styleSnapshotJson != null &&
                    (!note.isGeneratedByHighlightRule || note.sourceRuleId !in knownRuleIds)
            }
            .mapNotNull { note ->
                val decodedStyle = RuleStyleJson.decode(note.styleSnapshotJson) ?: return@mapNotNull null
                val style = annotationSnapshotStyleForRendering(note, decodedStyle)
                com.huangder.lumibooks.domain.model.RuleMatch(
                    ruleId = note.sourceRuleId.orEmpty(),
                    ruleName = "",
                    chapterIndex = chapterIndex,
                    start = note.startPosition,
                    end = note.endPosition,
                    text = note.selectedText,
                    matchKey = note.sourceMatchKey.orEmpty(),
                    // Saved manual underlines are painted by the annotation layer so
                    // changing a style never leaves a stale underline in cached text.
                    style = if (!note.isGeneratedByHighlightRule && note.type == "underline") {
                        style.copy(underlineMode = HighlightRule.UNDERLINE_NONE)
                    } else style,
                    position = Int.MAX_VALUE
                )
            }
            .toList()
        if (liveMatches.isEmpty() && detachedSnapshots.isEmpty()) return text
        val spannable = SpannableStringBuilder(text)
        (liveMatches + detachedSnapshots).sortedBy { it.position }.forEach { match ->
            val start = match.start.coerceIn(0, spannable.length)
            val end = match.end.coerceIn(start, spannable.length)
            if (start >= end) return@forEach
            match.style.textColor?.let { color ->
                spannable.setSpan(ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (match.style.highlightMode != HighlightRule.HIGHLIGHT_NONE) {
                val markRgb = match.style.highlightColor ?: 0xFFFFEB3B.toInt()
                val markColor = if (match.style.highlightMode == HighlightRule.HIGHLIGHT_FILLED) {
                    (0x55 shl 24) or (markRgb and 0x00FFFFFF)
                } else {
                    (0xFF shl 24) or (markRgb and 0x00FFFFFF)
                }
                spannable.setSpan(
                    com.huangder.lumibooks.ui.reader.engine.ReaderHighlightSpan(
                        color = markColor,
                        outline = match.style.highlightMode == HighlightRule.HIGHLIGHT_OUTLINE
                    ),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            val typefaceStyle = when {
                match.style.fontWeight >= 600 && match.style.italic -> Typeface.BOLD_ITALIC
                match.style.fontWeight >= 600 -> Typeface.BOLD
                match.style.italic -> Typeface.ITALIC
                else -> null
            }
            val ruleTypeface = resolveHighlightTypeface(match.style.fontType, match.style.fontWeight, typefaceStyle)
            if (ruleTypeface != null) {
                spannable.setSpan(
                    ReaderRuleTypefaceSpan(ruleTypeface, match.style.italic),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            } else if (typefaceStyle != null) {
                spannable.setSpan(StyleSpan(typefaceStyle), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            when (match.style.underlineMode) {
                HighlightRule.UNDERLINE_STRAIGHT,
                HighlightRule.UNDERLINE_DOUBLE,
                HighlightRule.UNDERLINE_WAVE,
                HighlightRule.UNDERLINE_DASHED -> spannable.setSpan(
                    WaveUnderlineSpan(
                        0xFF000000.toInt() or ((match.style.highlightColor ?: 0xFFFFEB3B.toInt()) and 0x00FFFFFF),
                        match.style.underlineMode
                    ),
                    start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
        return spannable
    }

    private fun resolveHighlightTypeface(fontType: String, weight: Int, style: Int?): ResolvedReaderTypeface? {
        val face = when {
            fontType == "serif" -> return ResolvedReaderTypeface(readerSerifTypeface(context, weight), false)
            fontType == "sans_serif" || fontType == "monospace" -> {
                val base = if (fontType == "monospace") Typeface.MONOSPACE else Typeface.SANS_SERIF
                return ResolvedReaderTypeface(Typeface.create(base, style ?: Typeface.NORMAL), false)
            }
            fontType == "fangsong" -> DownloadedFonts.typeface(context, "fangsong")
            fontType == "kaiti" -> runCatching {
                androidx.core.content.res.ResourcesCompat.getFont(context, R.font.lxgw_wenkai)
            }.getOrNull()
            fontType.startsWith("custom:") -> {
                val path = _uiState.value.customFonts.firstOrNull { it.fontTypeKey == fontType }?.path
                return path?.let { readerFileFont(File(it)).resolve(weight) }
            }
            else -> null
        } ?: return null
        return ResolvedReaderTypeface(face, weight >= 600)
    }

    internal fun resolveTxtEditorCharOffset(chapterIndex: Int, readerOffset: Int): Int {
        val sourceText = try {
            parser?.getChapterContent(chapterIndex)
        } catch (_: Exception) {
            null
        } ?: return readerOffset.coerceAtLeast(0)
        val replacement = canvasReplacement(chapterIndex)
        if (replacement != null) {
            return mapReaderTxtOffsetToSource(sourceText, replacement.source, replacement.offsets.source(readerOffset))
        }
        val readerText = getChapterText(chapterIndex) ?: sourceText
        return mapReaderTxtOffsetToSource(sourceText, readerText, readerOffset)
    }

    internal fun txtEditorSourceByteOffset(chapterIndex: Int, charOffset: Int): Long? =
        runCatching { (parser as? TxtParser)?.characterOffsetToByte(chapterIndex, charOffset) }.getOrNull()

    internal fun resolveTxtSourceRange(
        chapterIndex: Int,
        readerStart: Int,
        readerEndExclusive: Int
    ): TxtSourceRange? {
        val sourceText = try {
            parser?.getChapterContent(chapterIndex)
        } catch (_: Exception) {
            null
        } ?: return null
        val replacement = canvasReplacement(chapterIndex)
        if (replacement != null) {
            return mapReaderTxtRangeToSource(sourceText, replacement.source,
                replacement.offsets.source(readerStart), replacement.offsets.source(readerEndExclusive, end = true))
        }
        val readerText = getChapterText(chapterIndex) ?: sourceText
        return mapReaderTxtRangeToSource(sourceText, readerText, readerStart, readerEndExclusive)
    }

    /** 在 IO 线程解析 EPUB 相对路径/锚点，返回原生阅读引擎可跳转的位置。 */
    suspend fun resolveBookLink(sourceChapterIndex: Int, href: String): BookLinkTarget? {
        return withContext(Dispatchers.IO) {
            parser?.resolveLink(sourceChapterIndex, href)?.let { target ->
                target.copy(characterOffset = displayCharacterOffset(target.chapterIndex, target.characterOffset))
            }
        }
    }

    /** Canvas 引擎注释气泡：该 href 是否为注释引用链接。 */
    suspend fun isFootnoteHref(chapterIndex: Int, href: String): Boolean {
        return withContext(Dispatchers.IO) {
            parser?.isFootnoteHref(chapterIndex, href) == true
        }
    }

    /** Canvas 引擎注释气泡：提取注释正文，失败返回 null（调用方回退为普通跳转）。 */
    suspend fun resolveFootnoteText(sourceChapterIndex: Int, href: String): String? {
        return withContext(Dispatchers.IO) {
            parser?.resolveFootnoteText(sourceChapterIndex, href)
        }
    }

    /** Resolves a TOC anchor inside its target chapter before the reader performs the jump. */
    suspend fun resolveTocTarget(
        chapterIndex: Int,
        anchor: String?
    ): BookLinkTarget? {
        if (chapterIndex !in 0 until _uiState.value.chapterCount) return null
        if (anchor.isNullOrBlank()) return BookLinkTarget(chapterIndex)
        return resolveBookLink(chapterIndex, "#$anchor") ?: BookLinkTarget(chapterIndex)
    }

    /**
     * 预渲染命中时调用：仅更新章节索引和进度，不更新 chapterHtml（避免触发 loadDataWithBaseURL 破坏 DOM swap）
     */
    fun onChapterSwapped(direction: Int) {
        val state = _uiState.value
        val newIdx = (state.currentChapterIndex + direction).coerceIn(0, state.chapterCount - 1)
        _uiState.value = _uiState.value.copy(
            currentChapterIndex = newIdx,
            currentPageIndex = 0,
            rightPageIndex = null,
            rightChapterIndex = null,
            rightChapterTotalPages = null
        )
        saveProgress()
        preloadAdjacentChapters()
    }

    fun toggleMenu() {
        _uiState.value = _uiState.value.copy(
            isMenuVisible = !_uiState.value.isMenuVisible
        )
    }

    fun showMenu() {
        _uiState.value = _uiState.value.copy(isMenuVisible = true)
    }

    fun hideMenu() {
        if (_uiState.value.isMenuVisible) {
            _uiState.value = _uiState.value.copy(isMenuVisible = false)
        }
    }

    internal fun reloadAfterTxtEdit(readingByteOffset: Long?) {
        viewModelScope.launch {
            val previous = _uiState.value
            val book = previous.book ?: return@launch
            val p = parser as? TxtParser ?: return@launch
            ++progressWriteVersion
            largeTxtIndexJob?.cancelAndJoin()

            val (newContent, position) = withContext(Dispatchers.IO) {
                val content = p.parse(book.filePath)
                val anchor = readingByteOffset?.let { byte ->
                    runCatching { p.byteToCharacterPosition(byte) }.getOrNull()
                }?.let { (chapter, offset) ->
                    chapter to displayCharacterOffset(chapter, offset, txtDecodedOffset = true)
                }
                content to anchor
            }
            if (parser !== p) return@launch
            val newChapterTitles = newContent.chapters.map { it.title }
            val newChapterCount = newContent.chapters.size
            largeTxtFastRanges = emptyList()
            preloadJobs.values.forEach { it.cancel() }
            preloadJobs.clear()
            preloadCache.clear()
            pageLayoutEngine.invalidateAll()

            val oldChapter = previous.currentChapterIndex
            val oldTitle = previous.chapterTitles.getOrNull(oldChapter)
            val bestChapterIndex = position?.first
                ?: oldChapter.takeIf { it in newChapterTitles.indices && newChapterTitles[it] == oldTitle }
                ?: oldTitle?.let(newChapterTitles::indexOf)?.takeIf { it >= 0 }
                ?: oldChapter.coerceIn(0, (newChapterCount - 1).coerceAtLeast(0))
            val fraction = (previous.currentPageIndex.toFloat() / previous.totalPages.coerceAtLeast(1))
                .coerceIn(0f, 0.9999f)
            val flow = if (previous.readerWritingMode.usesContinuousScroll(
                    previous.pageTransition, previous.eInkModeEnabled
                )
            ) ReaderPositionFlow.CONTINUOUS else ReaderPositionFlow.PAGED

            val revision = _uiState.value.contentRevision + 1
            _uiState.value = _uiState.value.copy(
                chapterCount = newChapterCount,
                chapterTitles = newChapterTitles,
                tocEntries = newContent.tocEntries.ifEmpty {
                    newChapterTitles.mapIndexed { i, t ->
                        com.huangder.lumibooks.util.parser.TocEntry(t, 1, i)
                    }
                },
                currentChapterIndex = bestChapterIndex,
                currentPageIndex = 0,
                totalPages = 0,
                pageReady = false,
                pendingPageFraction = 0f,
                pendingPageFractionSemantics = ReaderPageFractionSemantics.START,
                pendingReaderPosition = ReaderPositionLocator(
                    bestChapterIndex, fraction, flow, characterOffset = position?.second
                ).takeIf { newChapterCount > 0 },
                txtIndexState = TxtIndexState.COMPLETE,
                txtIndexProgress = 1f,
                contentRevision = revision,
                txtEditRevision = revision
            )
            refreshReaderNotes(_notes.value)
            preloadAdjacentChapters()
        }
    }

    // -- 书签和笔记 --

    fun addBookmark(characterOffset: Int? = null, title: String? = null): String? {
        val state = _uiState.value
        val book = state.book ?: return null
        val syncId = java.util.UUID.randomUUID().toString()
        val bookmark = Bookmark(
            bookId = book.id,
            chapterIndex = state.currentChapterIndex,
            position = characterOffset?.let(::bookmarkPositionForCharacterOffset)
                ?: state.currentPageIndex.toFloat(),
            locatorJson = state.epubLocatorJson.takeIf { state.renderMode == EpubRenderMode.BOOK_LAYOUT },
            title = title?.takeIf { it.isNotBlank() }
                ?: context.getString(
                    R.string.bookmark_default_title,
                    state.currentChapterIndex + 1,
                    state.currentPageIndex + 1
                ),
            createdAt = System.currentTimeMillis(),
            syncId = syncId
        )
        viewModelScope.launch {
            val sourceBookmark = withContext(Dispatchers.IO) {
                if (state.renderMode == EpubRenderMode.BOOK_LAYOUT) {
                    bookmark.copy(locatorJson = epubReplacementLocator(bookmark.chapterIndex, bookmark.locatorJson, toSource = true))
                } else {
                    val replacement = canvasReplacement(bookmark.chapterIndex)
                    val visible = characterOffset ?: pageLayoutEngine.getPageLayout(
                        bookmark.chapterIndex, state.currentPageIndex
                    )?.startCharOffset
                    if (replacement != null && visible != null) bookmark.copy(
                        position = bookmarkPositionForCharacterOffset(replacement.offsets.source(visible))
                    ) else bookmark
                }
            }
            readingRepository.insertBookmark(sourceBookmark)
        }
        return syncId
    }

    /** PDF 专用书签：每页 = 一个 chapterIndex */
    fun addPdfBookmark(pageIndex: Int, bookTitle: String): String? {
        val state = _uiState.value
        val book = state.book ?: return null
        val syncId = java.util.UUID.randomUUID().toString()
        val comicPage = state.epubComicIndex?.pages?.getOrNull(pageIndex)
        val bookmark = Bookmark(
            bookId = book.id,
            chapterIndex = comicPage?.chapterIndex ?: pageIndex,
            locatorJson = comicPage?.let { EpubComicPosition.fromPage(it).encode() },
            position = 0f,
            title = context.getString(R.string.pdf_bookmark_default_title, pageIndex + 1, bookTitle),
            createdAt = System.currentTimeMillis(),
            syncId = syncId
        )
        viewModelScope.launch { readingRepository.insertBookmark(bookmark) }
        return syncId
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch { readingRepository.deleteBookmark(bookmark) }
    }

    fun updateBookmarkTitle(bookmark: Bookmark, newTitle: String) {
        val title = newTitle.trim()
        if (title.isEmpty() || title == bookmark.title) return
        viewModelScope.launch {
            readingRepository.updateBookmark((_bookmarks.value.firstOrNull { it.id == bookmark.id } ?: bookmark).copy(title = title))
        }
    }

    fun updateBookmarkRemark(syncId: String, remark: String) {
        updateBookmarkRemarkAndTags(syncId, remark, null)
    }

    fun updateBookmarkRemarkAndTags(syncId: String, remark: String, tags: List<String>?) {
        viewModelScope.launch {
            val bookmark = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                readingRepository.getBookmarksByBookId(bookId).first { list ->
                    list.any { it.syncId == syncId }
                }.first { it.syncId == syncId }
            } ?: return@launch
            readingRepository.updateBookmark(bookmark.copy(remark = remark.trim(), tags = tags ?: bookmark.tags))
        }
    }

    fun updateBookmarkTags(syncId: String, tags: List<String>) {
        viewModelScope.launch { saveBookmarkTags(syncId, tags) }
    }

    fun updateNoteTags(syncId: String, tags: List<String>) {
        viewModelScope.launch { saveNoteTags(syncId, tags) }
    }

    suspend fun saveBookmarkTags(syncId: String, tags: List<String>) {
        val bookmark = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
            readingRepository.getBookmarksByBookId(bookId).first { list ->
                list.any { it.syncId == syncId }
            }.first { it.syncId == syncId }
        } ?: error("Bookmark no longer available")
        readingRepository.updateBookmarkTags(bookmark, tags)
    }

    suspend fun saveNoteTags(syncId: String, tags: List<String>) {
        val note = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
            readingRepository.getNotesByBookId(bookId).first { list ->
                list.any { it.syncId == syncId }
            }.first { it.syncId == syncId }
        } ?: error("Note no longer available")
        readingRepository.updateNoteTags(note, tags)
    }

    fun renameAnnotationTag(old: String, new: String) {
        viewModelScope.launch { readingRepository.renameAnnotationTag(old, new) }
    }

    suspend fun createAnnotationTag(name: String) = readingRepository.createAnnotationTag(name)

    fun deleteAnnotationTag(name: String) {
        viewModelScope.launch { readingRepository.deleteAnnotationTag(name) }
    }

    fun addNote(
        selectedText: String,
        noteText: String,
        chapterIndex: Int = -1,
        startPosition: Int = 0,
        endPosition: Int = 0,
        color: String = DefaultReaderHighlightColor,
        startLocatorJson: String? = null,
        endLocatorJson: String? = null,
        type: String = "highlight",
        isNote: Boolean = noteText.isNotBlank(),
        tags: List<String> = emptyList()
    ): String? {
        val state = _uiState.value
        val book = state.book ?: return null
        val syncId = java.util.UUID.randomUUID().toString()
        val resolvedChapterIndex = if (chapterIndex >= 0) chapterIndex else state.currentChapterIndex
        val draft = Note(
            bookId = book.id,
            chapterIndex = resolvedChapterIndex,
            startPosition = if (startPosition > 0 || chapterIndex >= 0) startPosition else 0,
            endPosition = if (endPosition > 0 || chapterIndex >= 0) endPosition else selectedText.length,
            startLocatorJson = startLocatorJson,
            endLocatorJson = endLocatorJson,
            selectedText = selectedText,
            note = noteText,
            color = color,
            createdAt = System.currentTimeMillis(),
            type = type,
            isNote = isNote,
            syncId = syncId,
            tags = tags
        )
        if (replacementProgram.active) {
            viewModelScope.launch {
                val original = withContext(Dispatchers.IO) {
                    noteInOriginalText(draft, state.renderMode == EpubRenderMode.BOOK_LAYOUT)
                }
                readingRepository.insertNote(original)
            }
            return syncId
        }
        val note = draft
        // Render immediately instead of waiting for Room's Flow to emit the inserted record.
        // The database observer replaces this temporary id=0 record with the persisted one.
        _notes.value = _notes.value + note
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            try {
                val noteToSave = if (
                    book.format.supportsEpubFeatures &&
                    note.startLocatorJson == null && note.endLocatorJson == null
                ) {
                    withContext(Dispatchers.IO) {
                        val chapterText = runCatching {
                            getChapterText(resolvedChapterIndex)
                        }.getOrNull()
                        chapterText?.let { text ->
                            val locators = createHighlightLocatorPair(
                                chapterText = text,
                                startPosition = note.startPosition,
                                endPosition = note.endPosition,
                                selectedText = note.selectedText
                            )
                            note.copy(
                                startLocatorJson = locators.first,
                                endLocatorJson = locators.second
                            )
                        } ?: note
                    }
                } else {
                    note
                }
                if (noteToSave != note) {
                    _notes.value = _notes.value.map { existing ->
                        if (existing === note) noteToSave else existing
                    }
                    refreshReaderNotes(_notes.value)
                }
                readingRepository.insertNote(noteToSave)
            } catch (_: Exception) {
                _notes.value = _notes.value.filterNot { existing ->
                    existing === note || (
                        existing.id == 0L && existing.createdAt == note.createdAt &&
                            existing.chapterIndex == note.chapterIndex &&
                            existing.selectedText == note.selectedText
                        )
                }
                refreshReaderNotes(_notes.value)
            }
        }
        return syncId
    }

    fun updateNote(note: Note) {
        viewModelScope.launch { saveEditedNote(note, false) }
    }

    suspend fun saveEditedNote(note: Note, create: Boolean) {
        if (create) {
            val state = _uiState.value
            val book = checkNotNull(state.book)
            val draft = note.copy(bookId = book.id, syncId = java.util.UUID.randomUUID().toString())
            val stored = withContext(Dispatchers.IO) {
                when {
                    replacementProgram.active -> noteInOriginalText(draft, state.renderMode == EpubRenderMode.BOOK_LAYOUT)
                    book.format.supportsEpubFeatures && draft.startLocatorJson == null && draft.endLocatorJson == null -> {
                        getChapterText(draft.chapterIndex)?.let { text ->
                            val pair = createHighlightLocatorPair(text, draft.startPosition, draft.endPosition, draft.selectedText)
                            draft.copy(startLocatorJson = pair.first, endLocatorJson = pair.second)
                        } ?: draft
                    }
                    else -> draft
                }
            }
            readingRepository.insertNote(stored)
        } else {
            val stored = _notes.value.firstOrNull { it.id == note.id && it.syncId == note.syncId }
            val updated = if (stored != null && replacementProgram.active) note.copy(
                startPosition = stored.startPosition, endPosition = stored.endPosition,
                selectedText = stored.selectedText, startLocatorJson = stored.startLocatorJson,
                endLocatorJson = stored.endLocatorJson
            ) else note
            if (note.isGeneratedByHighlightRule) {
                highlightRuleRepository.addExclusion(
                    note.bookId,
                    requireNotNull(note.sourceRuleId),
                    requireNotNull(note.sourceMatchKey)
                )
                readingRepository.updateNote(updated.detachFromHighlightRule())
            } else {
                readingRepository.updateNote(updated)
            }
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch {
            if (note.isGeneratedByHighlightRule) {
                highlightRuleRepository.addExclusion(
                    note.bookId,
                    requireNotNull(note.sourceRuleId),
                    requireNotNull(note.sourceMatchKey)
                )
            }
            readingRepository.deleteNote(note)
        }
    }

    fun saveHighlightRule(rule: HighlightRule) {
        viewModelScope.launch {
            highlightRuleRepository.saveRule(rule.copy(updatedAt = System.currentTimeMillis()))
            _uiState.value = _uiState.value.copy(contentRevision = _uiState.value.contentRevision + 1)
        }
    }

    fun duplicateHighlightRule(rule: HighlightRule) {
        val nextPosition = (highlightRules.value.maxOfOrNull(HighlightRule::position) ?: -1) + 1
        saveHighlightRule(
            rule.copy(
                id = UUID.randomUUID().toString(),
                name = context.getString(R.string.highlight_rule_copy_name, rule.name),
                position = nextPosition,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    fun deleteHighlightRule(ruleId: String) {
        viewModelScope.launch { highlightRuleRepository.deleteRule(ruleId) }
    }

    fun setHighlightRuleEnabled(ruleId: String, enabled: Boolean) {
        viewModelScope.launch { highlightRuleRepository.setRuleEnabled(bookId, ruleId, enabled) }
    }

    fun moveHighlightRule(ruleId: String, delta: Int) {
        val ordered = highlightRules.value.map(HighlightRule::id).toMutableList()
        val oldIndex = ordered.indexOf(ruleId)
        val newIndex = (oldIndex + delta).coerceIn(0, ordered.lastIndex)
        if (oldIndex < 0 || oldIndex == newIndex) return
        ordered.removeAt(oldIndex)
        ordered.add(newIndex, ruleId)
        viewModelScope.launch { highlightRuleRepository.reorderRules(bookId, ordered) }
    }

    fun setHighlightRulesMaterialized(enabled: Boolean) {
        viewModelScope.launch {
            highlightRuleRepository.setMaterializeNotes(bookId, enabled)
            if (!enabled) {
                highlightRuleScanManager.cancel(bookId)
                return@launch
            }

            val state = _uiState.value
            val book = state.book
            val chapterIndex = state.currentChapterIndex
            if (book != null && (book.format == BookFormat.TXT || book.format.supportsEpubFeatures)) {
                try {
                    val text = withContext(Dispatchers.IO) {
                        parser?.getChapterContent(chapterIndex)?.toString()
                    }
                    if (text != null) {
                        highlightRuleMaterializer.materializeChapter(
                            bookId = bookId,
                            format = book.format,
                            chapterIndex = chapterIndex,
                            text = text
                        )
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // The full scan below recovers from a transient chapter read failure.
                }
            }
            highlightRuleScanManager.enqueue(bookId)
        }
    }

    fun rebuildHighlightRuleNotes() {
        viewModelScope.launch {
            highlightRuleRepository.clearExclusions(bookId)
            if (!highlightSettings.value.materializeNotes) {
                highlightRuleRepository.setMaterializeNotes(bookId, true)
            } else {
                highlightRuleScanManager.enqueue(bookId)
            }
        }
    }

    fun cancelHighlightRuleScan() = highlightRuleScanManager.cancel(bookId)

    suspend fun importHighlightRules(bytes: ByteArray, replaceConflicts: Boolean = false): HighlightRuleImportResult {
        val incoming = withContext(Dispatchers.Default) { HighlightRuleCodec.decode(bytes) }
        val plan = HighlightRuleImportPlanner.plan(
            current = highlightRules.value,
            incoming = incoming,
            replaceConflicts = replaceConflicts,
            importedName = { context.getString(R.string.highlight_rule_imported_name, it) }
        )
        highlightRuleRepository.saveRules(plan.rulesToSave)
        return HighlightRuleImportResult(plan.rulesToSave.size, plan.skipped, plan.conflicts)
    }

    fun exportHighlightRules(asZip: Boolean): ByteArray = if (asZip) {
        HighlightRuleCodec.encodeZip(highlightRules.value)
    } else {
        HighlightRuleCodec.encodeJson(highlightRules.value)
    }

    suspend fun highlightRulePreviewNotes(chapterIndex: Int, rules: List<HighlightRule>): List<Note> {
        if (rules.none { it.enabled }) return emptyList()
        val source = parser
        val text = withContext(Dispatchers.IO) {
            runCatching {
                if (source is com.huangder.lumibooks.util.parser.MarkdownParser &&
                    _uiState.value.renderMode == EpubRenderMode.BOOK_LAYOUT) source.searchText
                else if (replacementProgram.active) {
                    if (_uiState.value.renderMode == EpubRenderMode.BOOK_LAYOUT) getRenderSession()?.searchText(chapterIndex)
                    else getChapterText(chapterIndex)?.toString()
                } else source?.getChapterContent(chapterIndex)?.toString()
            }.getOrNull()
        }
            ?: return emptyList()
        val epub = readerFormatSupportsBookLayout(_uiState.value.book?.format?.name)
        return withContext(Dispatchers.Default) {
        val started = android.os.SystemClock.elapsedRealtime()
        val result = HighlightRuleMatcher.match(text, chapterIndex, rules).map { match ->
            val locators = if (epub) {
                createHighlightLocatorPair(text, match.start, match.end, match.text)
            } else null to null
            Note(
                bookId = bookId,
                chapterIndex = chapterIndex,
                startPosition = match.start,
                endPosition = match.end,
                startLocatorJson = locators.first,
                endLocatorJson = locators.second,
                selectedText = match.text,
                note = "",
                color = match.style.highlightColor?.let { String.format("#%08X", it) } ?: "#FFF2C94C",
                createdAt = 0L,
                type = if (match.style.underlineMode == HighlightRule.UNDERLINE_NONE) "highlight" else "underline",
                origin = Note.ORIGIN_HIGHLIGHT_RULE,
                sourceRuleId = match.ruleId,
                sourceMatchKey = match.matchKey,
                styleSnapshotJson = RuleStyleJson.encode(match.style)
            )
        }
        DiagnosticLoggerRegistry.logger?.log(category = "reader", event = "epub_rule_match",
            level = DiagnosticLevel.INFO, attributes = mapOf("chapterIndex" to chapterIndex,
                "ruleCount" to rules.size, "matchCount" to result.size),
            durationMs = android.os.SystemClock.elapsedRealtime() - started)
        result
        }
    }

    private val cancelledPdfInkLocators = mutableSetOf<String>()

    internal fun addPdfInkStroke(stroke: PdfInkStroke) {
        val book = _uiState.value.book ?: return
        val comicPage = _uiState.value.epubComicIndex?.pages?.getOrNull(stroke.page)
        val locator = comicPage?.let { encodeComicInk(stroke.copy(id = 0L), EpubComicPosition.fromPage(it)) }
            ?: PdfInkStrokeLocatorV1.encode(stroke.copy(id = 0L))
        val note = Note(
            bookId = book.id,
            chapterIndex = comicPage?.chapterIndex ?: stroke.page,
            startPosition = 0,
            endPosition = stroke.points.size,
            startLocatorJson = locator,
            endLocatorJson = locator,
            selectedText = "",
            note = "",
            color = stroke.color,
            createdAt = System.currentTimeMillis(),
            type = if (comicPage == null) stroke.noteType() else if (stroke.tool == PdfInkTool.HIGHLIGHTER) EpubComicInkHighlighterType else EpubComicInkPenType
        )
        _notes.value = _notes.value + note
        refreshReaderNotes(_notes.value)
        viewModelScope.launch {
            if (cancelledPdfInkLocators.remove(locator)) return@launch
            runCatching { readingRepository.insertNote(note) }.onFailure {
                _notes.value = _notes.value.filterNot { it.createdAt == note.createdAt }
                refreshReaderNotes(_notes.value)
            }
        }
    }

    internal fun deletePdfInkStroke(stroke: PdfInkStroke) {
        val comicPage = _uiState.value.epubComicIndex?.pages?.getOrNull(stroke.page)
        val locator = comicPage?.let { encodeComicInk(stroke.copy(id = 0L), EpubComicPosition.fromPage(it)) }
            ?: PdfInkStrokeLocatorV1.encode(stroke.copy(id = 0L))
        cancelledPdfInkLocators += locator
        val existing = _notes.value.firstOrNull { note ->
            (stroke.id > 0L && note.id == stroke.id) || note.startLocatorJson == locator
        } ?: return
        _notes.value = _notes.value.filterNot { note ->
            (existing.id > 0L && note.id == existing.id) || note.startLocatorJson == locator
        }
        refreshReaderNotes(_notes.value)
        if (existing.id > 0L) {
            viewModelScope.launch { readingRepository.deleteNote(existing) }
        }
    }

    /** PDF offsets refer to extracted page text, never PdfParser's page-description placeholder. */
    internal fun editPdfAnnotation(model: PdfTextPage, start: Int, end: Int, type: String, color: String, remove: Boolean = false) {
        val book = _uiState.value.book?.takeIf { it.format == BookFormat.PDF } ?: return
        viewModelScope.launch {
            val snapshot = _notes.value
            try {
                val plan = pdfAnnotationEditPlan(model, snapshot, book.id, start, end, type, color, remove)
                if (plan.isEmpty) return@launch
                _notes.value = applyAnnotationPlanToMemory(snapshot, plan)
                readingRepository.applyAnnotationEdit(plan)
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { _notes.value = snapshot }
        }
    }

    fun replaceAnnotationRange(
        chapterIndex: Int,
        startPosition: Int,
        endPosition: Int,
        type: String,
        color: String
    ) {
        applyAnnotationRangeEdit(chapterIndex) { chapterText, existing, book ->
            AnnotationNoteEditPlanner.replaceRange(
                existing = existing,
                chapterText = chapterText,
                bookId = book.id,
                chapterIndex = chapterIndex,
                start = startPosition,
                end = endPosition,
                type = type,
                color = color,
                createdAt = System.currentTimeMillis()
            )
        }
    }

    fun removeAnnotationRange(
        chapterIndex: Int,
        startPosition: Int,
        endPosition: Int,
        type: String
    ) {
        applyAnnotationRangeEdit(chapterIndex) { chapterText, existing, book ->
            AnnotationNoteEditPlanner.removeRange(
                existing = existing,
                chapterText = chapterText,
                bookId = book.id,
                chapterIndex = chapterIndex,
                start = startPosition,
                end = endPosition,
                type = type
            )
        }
    }

    private fun applyAnnotationRangeEdit(
        chapterIndex: Int,
        buildPlan: (chapterText: String, existing: List<Note>, book: Book) -> AnnotationEditPlan
    ) {
        val book = _uiState.value.book ?: return
        viewModelScope.launch {
            val snapshot = _notes.value
            try {
                val chapterText = withContext(Dispatchers.IO) {
                    getChapterText(chapterIndex)?.toString()
                } ?: return@launch
                val plan = buildPlan(
                    chapterText,
                    _readerNotes.value.filterNot(Note::isGeneratedByHighlightRule),
                    book
                )
                if (plan.isEmpty) return@launch
                val prepared = withContext(Dispatchers.IO) {
                    if (replacementProgram.active) {
                        plan.copy(
                            inserts = plan.inserts.map { noteInOriginalText(it, webSelection = false) },
                            updates = plan.updates.map { noteInOriginalText(it, webSelection = false) }
                        )
                    } else prepareAnnotationLocators(plan, chapterText, readerFormatSupportsBookLayout(book.format.name))
                }
                val optimistic = applyAnnotationPlanToMemory(snapshot, prepared)
                _notes.value = optimistic
                refreshReaderNotes(optimistic)
                readingRepository.applyAnnotationEdit(prepared)
            } catch (_: Exception) {
                _notes.value = snapshot
                refreshReaderNotes(snapshot)
            }
        }
    }

    private fun prepareAnnotationLocators(
        plan: AnnotationEditPlan,
        chapterText: String,
        needsLocators: Boolean
    ): AnnotationEditPlan {
        if (!needsLocators) return plan
        fun withLocators(note: Note): Note {
            val locators = createHighlightLocatorPair(
                chapterText = chapterText,
                startPosition = note.startPosition,
                endPosition = note.endPosition,
                selectedText = note.selectedText
            )
            return note.copy(startLocatorJson = locators.first, endLocatorJson = locators.second)
        }
        return plan.copy(
            updates = plan.updates.map(::withLocators),
            inserts = plan.inserts.map(::withLocators)
        )
    }

    private fun applyAnnotationPlanToMemory(
        current: List<Note>,
        plan: AnnotationEditPlan
    ): List<Note> {
        val deleteIds = plan.deletes.mapTo(mutableSetOf()) { it.id }
        val updatesById = plan.updates.associateBy { it.id }
        return current.mapNotNull { note ->
            when {
                note.id in deleteIds -> null
                note.id in updatesById -> updatesById.getValue(note.id)
                else -> note
            }
        } + plan.inserts
    }

    private fun loadBookmarks() {
        viewModelScope.launch {
            readingRepository.getBookmarksByBookId(bookId).collect { list ->
                if (list.any { !it.isStale && legacyMarkdownLocator(it.locatorJson) } && migrateRestoredMarkdownAnnotations()) return@collect
                _bookmarks.value = list
            }
        }
    }

    private fun loadNotes() {
        viewModelScope.launch {
            readingRepository.getNotesByBookId(bookId).collectLatest { list ->
                if (list.any { !it.isStale && legacyMarkdownLocator(it.startLocatorJson) } && migrateRestoredMarkdownAnnotations()) return@collectLatest
                _notes.value = list
                refreshReaderNotes(list)
            }
        }
    }
    private fun legacyMarkdownLocator(raw: String?): Boolean = parser is MarkdownParser && runCatching {
        val json = org.json.JSONObject(raw ?: "{}")
        json.optInt("version") != 3 || json.optString("href") != "document.md"
    }.getOrDefault(true)

    private suspend fun migrateRestoredMarkdownAnnotations(): Boolean {
        val active = parser as? MarkdownParser ?: return false
        val book = _uiState.value.book ?: return false
        withContext(Dispatchers.IO) { markdownUpdateManager.migrateNative(book, active.searchText) }
        return true
    }

    private fun resolvedReaderNote(note: Note): Note? = _readerNotes.value.firstOrNull { candidate ->
        if (note.id != 0L) {
            candidate.id == note.id
        } else {
            candidate.createdAt == note.createdAt &&
                candidate.chapterIndex == note.chapterIndex &&
                candidate.selectedText == note.selectedText
        }
    }

    suspend fun resolveReaderNoteForNavigation(note: Note): Note? {
        if (note.chapterIndex !in 0 until _uiState.value.chapterCount) return null
        resolvedReaderNote(note)?.let { return it }
        return withContext(Dispatchers.IO) {
            val replacement = canvasReplacement(note.chapterIndex)
            if (replacement != null && replacement.offsets.changed) {
                return@withContext replacement.projectNote(note, web = false)
            }
            val text = getChapterText(note.chapterIndex)
            resolveReaderNoteNavigation(note, text)
        }
    }

    internal suspend fun displayedEpubNote(note: Note): Note? = withContext(Dispatchers.IO) {
        if (!replacementProgram.active) return@withContext note
        val replacement = getRenderSession().chapterReplacement(note.chapterIndex) ?: return@withContext note
        if (replacement.offsets.changed) replacement.projectNote(note, web = true) else note
    }

    private class SelectionChapterText(
        val chapterIndex: Int,
        val parser: BookParser?,
        val program: Any,
        val contentRevision: Long,
        val text: CharSequence
    )
    @Volatile private var selectionChapterTextCache: SelectionChapterText? = null

    /**
     * Chapter text used only to map a tapped/selected range onto saved notes.
     * Rebuilding it costs a full chapter decode; book layout (WebView) never
     * keeps that text warm, so every tap or long press used to stall the UI
     * thread. Character offsets do not depend on font or page geometry.
     */
    private fun selectionChapterText(chapterIndex: Int): CharSequence? {
        val activeParser = parser
        val program = replacementProgram
        val revision = _uiState.value.contentRevision
        selectionChapterTextCache?.takeIf {
            it.chapterIndex == chapterIndex && it.parser === activeParser &&
                it.program === program && it.contentRevision == revision
        }?.let { return it.text }
        val text = runCatching { getChapterText(chapterIndex) }.getOrNull() ?: return null
        selectionChapterTextCache = SelectionChapterText(chapterIndex, activeParser, program, revision, text)
        return text
    }

    /** Warm [selectionChapterText] off the main thread when a book-layout chapter opens. */
    fun prewarmSelectionChapterText(chapterIndex: Int) {
        if (chapterIndex < 0) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { selectionChapterText(chapterIndex) }
        }
    }

    internal fun resolveAnnotationSelection(
        chapterIndex: Int,
        startPosition: Int,
        endPosition: Int,
        selectedText: String,
        startLocatorJson: String?,
        endLocatorJson: String?
    ): ResolvedHighlightRange? {
        val chapterText = selectionChapterText(chapterIndex) ?: return null
        return HighlightAnchorResolver.resolve(
            chapterText = chapterText,
            storedStart = startPosition,
            storedEnd = endPosition,
            selectedText = selectedText,
            reference = parseHighlightTextReference(startLocatorJson, endLocatorJson, selectedText)
        )
    }

    fun findOverlappingReaderNotes(
        chapterIndex: Int,
        startPosition: Int,
        endPosition: Int,
        selectedText: String,
        startLocatorJson: String?,
        endLocatorJson: String?
    ): List<Note> {
        val chapterText = selectionChapterText(chapterIndex) ?: return emptyList()
        return findOverlappingResolvedNotes(
            chapterText = chapterText,
            notes = _readerNotes.value,
            chapterIndex = chapterIndex,
            storedStart = startPosition,
            storedEnd = endPosition,
            selectedText = selectedText,
            startLocatorJson = startLocatorJson,
            endLocatorJson = endLocatorJson
        )
    }

    fun findOverlappingReaderNote(
        chapterIndex: Int,
        startPosition: Int,
        endPosition: Int,
        selectedText: String,
        startLocatorJson: String?,
        endLocatorJson: String?
    ): Note? = findOverlappingReaderNotes(
        chapterIndex,
        startPosition,
        endPosition,
        selectedText,
        startLocatorJson,
        endLocatorJson
    ).firstOrNull()

    private fun refreshReaderNotes(notes: List<Note>) {
        readerNotesJob?.cancel()
        readerNotesJob = viewModelScope.launch {
            val resolved = withContext(Dispatchers.IO) { resolveReaderNotes(notes) }
            val bookLayoutNotes = if (replacementProgram.active && _uiState.value.book?.format != BookFormat.TXT) {
                withContext(Dispatchers.IO) { resolveReplacementBookLayoutNotes(notes) }
            } else notes
            if (_notes.value == notes) {
                _readerNotes.value = resolved
                _replacementBookLayoutNotes.value = bookLayoutNotes
            }
        }
    }

    private fun resolveReaderNotes(notes: List<Note>): List<Note> {
        if (notes.isEmpty()) return emptyList()
        if (_uiState.value.book?.format == BookFormat.PDF) return notes.filterNot { it.isStale || it.isInkStroke }
        val chapterCache = mutableMapOf<Int, CharSequence?>()
        val replacementCache = mutableMapOf<Int, ReplacementResult?>()
        return notes.filterNot { it.isStale || isEpubComicInk(it.type) }.mapNotNull { note ->
            val result = replacementCache.getOrPut(note.chapterIndex) { canvasReplacement(note.chapterIndex) }
            if (result != null && result.offsets.changed) return@mapNotNull result.projectNote(note, web = false)
            val readerChapterText = chapterCache.getOrPut(note.chapterIndex) {
                runCatching { getChapterText(note.chapterIndex) }.getOrNull()
            } ?: return@mapNotNull null
            resolveReaderNote(note, readerChapterText)
        }
    }

    private fun saveProgress() {
        if (externalPositionReloading) return
        val state = _uiState.value
        val livePosition = autoReadingViewportPosition.takeIf { state.autoReadingActive }
        val writeVersion = ++progressWriteVersion
        viewModelScope.launch {
            progressWriteMutex.withLock {
                if (writeVersion == progressWriteVersion) saveProgressFor(state, livePosition)
            }
        }
    }

    /**
     * 分页引擎回调驱动的进度保存：短暂防抖后写入。
     * 小窗/旋转等窗口 resize 会触发连续多次重排回调，中间可能夹带瞬态位置；
     * 防抖 + 版本号保证最终只写入最后一次（锚点修正后）的真实位置，
     * 避免瞬态 0 进度覆盖用户真实进度。退后台/离开阅读页走 saveProgress() 即时落库。
     */
    private fun scheduleProgressSave() {
        if (externalPositionReloading) return
        val state = _uiState.value
        val writeVersion = ++progressWriteVersion
        continuousProgressJob?.cancel()
        continuousProgressJob = viewModelScope.launch {
            kotlinx.coroutines.delay(PROGRESS_SAVE_DEBOUNCE_MS)
            progressWriteMutex.withLock {
                if (writeVersion == progressWriteVersion) saveProgressFor(state)
            }
        }
    }

    private suspend fun saveProgressFor(
        state: ReaderUiState,
        livePosition: ReaderPositionLocator? = autoReadingViewportPosition.takeIf { state.autoReadingActive }
    ) {
        if (externalPositionReloading) return
        if (state.replacementRevision != _uiState.value.replacementRevision) return
        val book = state.book ?: return
        val position = captureRecoveryPosition(state, livePosition) ?: return
        persistRecoveryPosition(book, position)
    }

    private suspend fun captureRecoveryPosition(
        source: ReaderUiState,
        livePosition: ReaderPositionLocator? = autoReadingViewportPosition.takeIf { source.autoReadingActive }
    ): ReaderCacheRecoveryPosition? {
        val state = livePosition?.let { source.withContinuousViewport(it) } ?: source
        val book = state.book ?: return null
        if (state.chapterCount == 0) return null
        if (book.format == BookFormat.MARKDOWN && state.epubLocatorJson != null) {
            val json = runCatching { org.json.JSONObject(state.epubLocatorJson) }.getOrNull()
            if (json != null && json.optInt("version") == 3) return ReaderCacheRecoveryPosition(
                json.optDouble("progression", book.readingProgress.toDouble()).toFloat().coerceIn(0f, 1f), state.epubLocatorJson)
        }
        if (state.epubComicReader || book.format.isRasterPageFormat ||
            hasPendingReaderRestore(state.pendingReaderPosition, state.pendingPageFraction)
        ) {
            return ReaderCacheRecoveryPosition(
                readingProgress = book.readingProgress,
                locatorJson = book.locatorJson
            )
        }

        val isContinuousScroll = state.useNewEngine &&
            state.readerWritingMode.usesContinuousScroll(
                state.pageTransition,
                state.eInkModeEnabled
            )
        fun readingProgress(excludeLeadingCover: Boolean) = calculateSavedReadingProgress(
            currentChapterIndex = state.currentChapterIndex,
            chapterCount = state.chapterCount,
            currentPageIndex = state.currentPageIndex,
            totalPages = state.totalPages,
            isContinuousScroll = isContinuousScroll,
            rightChapterIndex = state.rightChapterIndex,
            rightPageIndex = state.rightPageIndex,
            rightChapterTotalPages = state.rightChapterTotalPages,
            excludeLeadingCover = excludeLeadingCover
        )
        val chapterBasedProgress = readingProgress(excludeLeadingCover = false)
        val characterOffset = if (livePosition != null) {
            livePosition.characterOffset
        } else if (isContinuousScroll) {
            continuousViewportCharacter
                ?.takeIf { it.first == state.currentChapterIndex }
                ?.second
        } else {
            visiblePagedText?.takeIf { it.first == state.currentChapterIndex && it.second == state.currentPageIndex }?.third
                ?: pageLayoutEngine.getPageLayout(
                state.currentChapterIndex,
                state.currentPageIndex
            )?.startCharOffset
        }
        val chapterFraction = if (state.totalPages > 0) {
            state.currentPageIndex.toFloat().div(state.totalPages)
        } else {
            0f
        }.coerceIn(0f, 0.9999f)
        val sourceOffset = if (characterOffset != null && replacementProgram.active) {
            withContext(Dispatchers.IO) {
                canvasReplacement(state.currentChapterIndex)?.offsets?.source(characterOffset) ?: characterOffset
            }
        } else characterOffset
        val sourceByteOffset = (parser as? TxtParser)?.let { txtParser ->
            if (state.txtIndexState == TxtIndexState.FAST_PARTIAL) {
                largeTxtFastRanges.getOrNull(state.currentChapterIndex)?.let { (start, end) ->
                    start + ((end - start).coerceAtLeast(0L) * chapterFraction).toLong()
                }
            } else {
                withContext(Dispatchers.IO) {
                    sourceOffset?.let {
                        val chapter = state.currentChapterIndex
                        val source = canvasReplacement(chapter)?.source
                        val decoded = txtParser.getChapterContent(chapter)
                        val offset = if (source != null && replacementProgram.active) {
                            mapReaderTxtOffsetToSource(decoded, source, it)
                        } else it
                        txtParser.characterOffsetToByte(chapter, offset)
                    } ?: txtParser.getChapterByteRange(state.currentChapterIndex)?.let { (start, end) ->
                        start + ((end - start).coerceAtLeast(0L) * chapterFraction).toLong()
                    }
                }
            }
        }
        val readerPosition = if (
            state.renderMode == EpubRenderMode.READER_LAYOUT &&
            state.useNewEngine &&
            shouldPersistReaderLocator(book.format.name, state.txtIndexState, sourceByteOffset)
        ) {
            ReaderPositionLocator(
                chapterIndex = state.currentChapterIndex,
                chapterFraction = chapterFraction,
                flow = if (isContinuousScroll) {
                    ReaderPositionFlow.CONTINUOUS
                } else {
                    ReaderPositionFlow.PAGED
                },
                characterOffset = sourceOffset,
                sourceByteOffset = sourceByteOffset
            ).toJson()
        } else {
            if (state.renderMode == EpubRenderMode.BOOK_LAYOUT) withContext(Dispatchers.IO) {
                epubReplacementLocator(state.currentChapterIndex, state.epubLocatorJson, toSource = true)
            } else null
        }
        return ReaderCacheRecoveryPosition(
            readingProgress = if (state.excludeLeadingCoverFromProgress) {
                readingProgress(excludeLeadingCover = true)
            } else chapterBasedProgress,
            locatorJson = if (state.excludeLeadingCoverFromProgress) {
                locatorWithChapterBasedProgress(readerPosition, chapterBasedProgress, isContinuousScroll)
            } else readerPosition
        )
    }

    private suspend fun persistRecoveryPosition(
        book: Book,
        position: ReaderCacheRecoveryPosition
    ) {
        if (externalPositionReloading) return
        bookRepository.updateReadingPosition(book.id, position.readingProgress, position.locatorJson)
        bookRepository.updateLastReadTime(book.id, System.currentTimeMillis())
        // Trigger debounced WebDAV sync for reading progress
        webdavSyncManager.scheduleReadingProgressSync(book.id)
    }

    /**
     * Stores the page the reader is leaving for the next opening. The settled position is
     * written first, so the key compares against exactly what the next opening reads back.
     */
    internal fun openingPosition(): ReaderOpeningPosition = _uiState.value.openingPosition()

    internal suspend fun saveOpeningSnapshot(
        page: android.graphics.Bitmap,
        display: ReaderOpeningDisplay,
        capturedPosition: ReaderOpeningPosition,
        recycleIfNotStored: Boolean = true
    ) {
        val state = _uiState.value
        if (state.book == null || state.openingPosition() != capturedPosition) {
            traceOpeningSnapshot("save_skipped_reader_position_changed")
            if (recycleIfNotStored) page.recycle()
            return
        }
        var stored = false
        try {
            val book = progressWriteMutex.withLock {
                if (externalPositionReloading) return@withLock null
                progressWriteVersion++
                val position = captureRecoveryPosition(state) ?: return@withLock null
                val latest = bookRepository.getBookById(bookId) ?: return@withLock null
                if (latest.readingProgress != position.readingProgress ||
                    latest.locatorJson != position.locatorJson
                ) {
                    persistRecoveryPosition(latest, position)
                }
                latest.copy(readingProgress = position.readingProgress, locatorJson = position.locatorJson)
            }
            if (book != null && !book.isHidden && !book.isArchived) {
                val preferences = dataStoreManager.readerPreferences(bookId).first()
                val key = withContext(Dispatchers.IO) {
                    openingSnapshotStore.keyFor(book, preferences, display)
                } ?: return
                if (openingPosition() != capturedPosition) {
                    traceOpeningSnapshot("save_skipped_position_changed_during_key")
                    return
                }
                openingSnapshotStore.save(bookId, key, page)
                stored = true
            } else {
                traceOpeningSnapshot("save_skipped_book_unavailable")
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            traceOpeningSnapshot("save_failed_${error.javaClass.simpleName}")
            android.util.Log.w("Reader", "Opening page was not kept", error)
        } finally {
            if (!stored && recycleIfNotStored) page.recycle()
        }
    }

    internal suspend fun keepOpeningWebChapter(chapterIndex: Int, contentRevision: Long) = withContext(Dispatchers.IO) {
        val state = _uiState.value
        if (state.currentChapterIndex != chapterIndex || state.contentRevision != contentRevision || !state.pageReady) {
            return@withContext
        }
        runCatching { (renderSession as? EpubRenderSession)?.keepOpeningWebChapter(chapterIndex) }
        Unit
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    // ── 全文搜索 ──

    data class SearchResult(
        val chapterIndex: Int,
        val chapterTitle: String,
        val charOffset: Int,
        val context: String,       // 匹配位置前后文本片段
        val matchLength: Int,      // 匹配文本长度
        val epubLocator: EpubLocator? = null
    )

    /**
     * 全书搜索关键词，返回匹配列表（章节索引 + 字符偏移 + 上下文）。
     * CSS 原排版 EPUB 使用按次流式扫描和 locator；所有模式最多返回 [maxResults] 条。
     */
    suspend fun searchAllChapters(query: String, maxResults: Int = 200): List<SearchResult> =
        withContext(Dispatchers.IO) {
            if (query.isEmpty() || maxResults <= 0) return@withContext emptyList()
            val resultLimit = maxResults.coerceAtMost(200)

            val activeParser = parser ?: return@withContext emptyList()
            val state = _uiState.value
            val titles = state.chapterTitles
            val formatName = state.book?.format?.name
            if (state.renderMode == EpubRenderMode.BOOK_LAYOUT && replacementProgram.active) {
                val session = getRenderSession()
                if (session != null) {
                    return@withContext BookTextSearch.collect(
                        chapterCount = session.chapterCount,
                        query = query,
                        maxResults = resultLimit,
                        chapterText = session::searchText,
                        chapterHref = session::chapterHref
                    ).map { match ->
                        SearchResult(match.chapterIndex, titles.getOrNull(match.chapterIndex).orEmpty(),
                            match.charOffset, match.context, match.matchLength, match.locator)
                    }
                }
            }
            if ((readerFormatSupportsBookLayout(formatName)) &&
                state.renderMode == EpubRenderMode.BOOK_LAYOUT &&
                activeParser is BookSearchSource
            ) {
                return@withContext activeParser.searchBook(query, resultLimit).map { match ->
                    SearchResult(
                        chapterIndex = match.chapterIndex,
                        chapterTitle = titles.getOrElse(match.chapterIndex) {
                            context.getString(R.string.chapter_number, match.chapterIndex + 1)
                        }.ifBlank { context.getString(R.string.chapter_number, match.chapterIndex + 1) },
                        charOffset = match.charOffset,
                        context = match.context,
                        matchLength = match.matchLength,
                        epubLocator = match.locator
                    )
                }
            }

            val results = mutableListOf<SearchResult>()
            for (chIdx in 0 until state.chapterCount) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                // Search the exact CharSequence the reader lays out. Searching parser output directly
                // makes offsets drift when the reader adds a title break or paragraph formatting.
                val text = getChapterText(chIdx)?.toString() ?: continue

                var searchStart = 0
                while (true) {
                    val foundIdx = text.indexOf(query, searchStart, ignoreCase = true)
                    if (foundIdx == -1) break

                    val ctxStart = (foundIdx - 12).coerceAtLeast(0)
                    val ctxEnd = (foundIdx + query.length + 20).coerceAtMost(text.length)
                    val contextSnippet = text.substring(ctxStart, ctxEnd)
                        .replace('\n', ' ')
                        .replace('\r', ' ')

                    val title = titles.getOrElse(chIdx) {
                        context.getString(R.string.chapter_number, chIdx + 1)
                    }.ifBlank { context.getString(R.string.chapter_number, chIdx + 1) }
                    results.add(
                        SearchResult(
                            chapterIndex = chIdx,
                            chapterTitle = title,
                            charOffset = foundIdx,
                            context = contextSnippet,
                            matchLength = query.length
                        )
                    )
                    searchStart = foundIdx + query.length
                    if (results.size >= resultLimit) break
                }
                if (results.size >= resultLimit) break
            }
            results
        }

    /**
     * 获取章节文本长度（用于估算搜索结果的页码位置）。
     */
    fun getChapterTextLength(chapterIndex: Int): Int {
        val markdown = parser as? com.huangder.lumibooks.util.parser.MarkdownParser
        if (markdown != null && chapterIndex == 0 && _uiState.value.renderMode == EpubRenderMode.BOOK_LAYOUT) {
            return markdown.searchText.length
        }
        return try {
            parser?.getChapterContent(chapterIndex)?.length ?: 0
        } catch (_: Exception) { 0 }
    }

    /**
     * 根据章内字符偏移估算页码（与搜索结果跳转相同的算法）。
     */
    fun estimatePageFromCharOffset(chapterIndex: Int, charOffset: Int): Int {
        val chapterLen = getChapterTextLength(chapterIndex)
        val totalPages = _uiState.value.totalPages
        return if (chapterLen > 0 && totalPages > 0) {
            (charOffset.toFloat() / chapterLen * totalPages).toInt().coerceIn(0, totalPages - 1)
        } else 0
    }

    private val ttsSourceLifetime = TtsSourceLifetime {
        parser?.close()
        runCatching { renderSession?.close() }
        renderSession = null
    }

    override fun onCleared() {
        com.huangder.lumibooks.data.sync.WebdavOpenBooks.setOpen(bookId, false)
        activityTracker.setReaderVisible(this, bookId, false)
        flushNativePageIndex()
        nativePageIndexCache?.close()
        cancelOpenDeferredWork()
        cacheRecoveryJob?.cancel()
        largeTxtIndexJob?.cancel()
        ttsSourceLifetime.releaseReader()
        preloadCache.clear()
        super.onCleared()
    }

    private fun flushNativePageIndex() {
        nativePageIndexCache?.let { cache ->
            val pages = pageLayoutEngine.bookPages.value
            if (pages.generation == nativePageIndexGeneration) cache.submit(pages)
            cache.flush()
        }
    }
}
