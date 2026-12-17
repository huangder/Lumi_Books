package com.huangder.lumibooks.ui.bookshelf

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import androidx.core.content.res.ResourcesCompat
import com.huangder.lumibooks.R
import com.huangder.lumibooks.data.local.DataStoreManager
import com.huangder.lumibooks.domain.model.Book
import com.huangder.lumibooks.domain.model.BookFormat
import com.huangder.lumibooks.domain.model.Bookmark
import com.huangder.lumibooks.domain.model.Note
import com.huangder.lumibooks.domain.model.ReaderCornerContent
import com.huangder.lumibooks.domain.model.ReaderPageCorner
import com.huangder.lumibooks.pdfconversion.PdfTextExtractor
import com.huangder.lumibooks.util.DownloadedFonts
import com.huangder.lumibooks.ui.reader.engine.PageLayoutEngine
import com.huangder.lumibooks.ui.reader.engine.ReaderParagraphFormatter
import com.huangder.lumibooks.ui.reader.engine.calculateReaderVerticalBalanceOffset
import com.huangder.lumibooks.ui.reader.shouldStyleTxtChapterTitle
import com.huangder.lumibooks.ui.reader.txtChapterTitleFontSize
import com.huangder.lumibooks.util.parser.BookParser
import com.huangder.lumibooks.util.parser.BookParserFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class BookNotesExportDocument(
    val fileName: String,
    val text: String
)

class BookNotesExportBuilder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStoreManager: DataStoreManager,
    private val pdfTextExtractor: PdfTextExtractor
) {

    suspend fun build(
        book: Book,
        bookmarks: List<Bookmark>,
        notes: List<Note>
    ): BookNotesExportDocument = withContext(Dispatchers.IO) {
        prepare(NotesExportBook(book, notes, bookmarks)).asTxt()
    }

    internal suspend fun prepare(source: NotesExportBook): NotesExportContent = withContext(Dispatchers.IO) {
        require(!source.book.isHidden) { "Hidden books cannot be exported" }
        val book = source.book
        val notes = source.notes.filterNot { it.isInkStroke }
        val bookmarks = source.bookmarks
        val filteredSource = source.copy(notes = notes)
        currentCoroutineContext().ensureActive()
        val labels = BookNotesExportLabels(
            highlightSection = context.getString(R.string.export_highlight_section),
            highlightContent = context.getString(R.string.export_highlight_content),
            chapter = context.getString(R.string.export_chapter),
            book = context.getString(R.string.export_book),
            noteSection = context.getString(R.string.export_note_section),
            noteSource = context.getString(R.string.export_note_source),
            userNote = context.getString(R.string.export_user_note),
            bookmarkSection = context.getString(R.string.export_bookmark_section),
            bookmarkPage = context.getString(R.string.export_bookmark_page),
            pageUnavailable = context.getString(R.string.export_page_unavailable),
            bookmarkRemark = context.getString(R.string.bookmark_remark_export),
            tags = context.getString(R.string.annotation_tags),
            fileSuffix = context.getString(R.string.export_file_suffix),
            photoCount = { context.getString(R.string.note_tool_count, it) },
            chapterNumber = { context.getString(R.string.chapter_number, it) },
            underlineSection = context.getString(R.string.tab_underline)
        )
        var parserToClose: BookParser? = null
        // Raster page formats (PDF/CBZ) carry no reflowable text; page labels come from the
        // page index instead of a parser pass.
        try {
            val parsed = if (book.format.isRasterPageFormat) {
                null
            } else {
                exportOrNull {
                    val parser = BookParserFactory.createParser(book.format, context).also { created ->
                        parserToClose = created
                        if (created is com.huangder.lumibooks.util.parser.TxtParser) {
                            created.selectedEncoding = com.huangder.lumibooks.util.parser.TxtEncoding.fromStorage(
                                dataStoreManager.txtEncoding(book.id).first()
                            )
                            created.selectedTocRule = dataStoreManager.resolveTxtTocRule(book.id)
                        }
                    }
                    parserToClose = parser
                    currentCoroutineContext().ensureActive()
                    parser to parser.parse(book.filePath)
                }
            }
            currentCoroutineContext().ensureActive()
            val chapterTitles = parsed?.second?.chapters
                ?.associate { it.index to it.title }
                .orEmpty()
            val exportChapterTitles = buildMap {
                putAll(chapterTitles)
                if (book.format.isRasterPageFormat) {
                    (bookmarks.map { it.chapterIndex } + notes.map { it.chapterIndex })
                        .distinct()
                        .forEach { pageIndex ->
                            put(pageIndex, context.getString(R.string.pdf_page_number, pageIndex + 1))
                        }
                }
            }
            val pageTexts = when (book.format) {
                BookFormat.PDF -> extractPdfBookmarkPages(book, bookmarks)
                BookFormat.CBZ -> emptyMap()
                BookFormat.EPUB, BookFormat.TXT, BookFormat.MOBI, BookFormat.AZW, BookFormat.AZW3,
                BookFormat.MARKDOWN, BookFormat.DOCX, BookFormat.DOC -> parsed?.first?.let { parser ->
                    layoutBookmarkPages(parser, book.format, chapterTitles, bookmarks)
                }.orEmpty()
            }
            val exportBookmarks = bookmarks.map { bookmark ->
                BookmarkExportItem(
                    bookmark = bookmark,
                    chapterTitle = exportChapterTitles[bookmark.chapterIndex]
                        ?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?: if (book.format.isRasterPageFormat) {
                            context.getString(R.string.pdf_page_number, bookmark.chapterIndex + 1)
                        } else {
                            context.getString(R.string.chapter_number, bookmark.chapterIndex + 1)
                        },
                    pageText = pageTexts[bookmark.id]
                )
            }

            currentCoroutineContext().ensureActive()
            NotesExportContent(filteredSource, exportChapterTitles, exportBookmarks, labels)
        } finally {
            runCatching { parserToClose?.close() }
        }
    }

    private suspend fun extractPdfBookmarkPages(
        book: Book,
        bookmarks: List<Bookmark>
    ): Map<Long, String> {
        val pageIndices = bookmarks.map { it.chapterIndex }.toSet()
        val pageTexts = exportOrNull {
            pdfTextExtractor.extractPages(File(book.filePath), pageIndices)
        }.orEmpty()
        return bookmarks.associate { bookmark ->
            bookmark.id to pageTexts[bookmark.chapterIndex].orEmpty()
        }
    }

    private suspend fun layoutBookmarkPages(
        parser: BookParser,
        format: BookFormat,
        chapterTitles: Map<Int, String>,
        bookmarks: List<Bookmark>
    ): Map<Long, String> {
        if (bookmarks.isEmpty()) return emptyMap()

        val metrics = context.resources.displayMetrics
        val fontSizeSp = dataStoreManager.fontSize.first()
        val lineHeight = dataStoreManager.lineHeight.first()
        val letterSpacingDp = dataStoreManager.letterSpacing.first()
        val fontType = dataStoreManager.fontType.first()
        val customFontPath = dataStoreManager.customFontPath.first()
        val marginLeftDp = dataStoreManager.marginLeft.first()
        val marginRightDp = dataStoreManager.marginRight.first()
        val marginTopDp = dataStoreManager.marginTop.first()
        val marginBottomDp = dataStoreManager.marginBottom.first()
        val paragraphSpacingDp = dataStoreManager.paragraphSpacing().first()
        val firstLineIndent = dataStoreManager.firstLineIndent().first()
        val topLeft = dataStoreManager.readerCornerContent(ReaderPageCorner.TOP_LEFT).first()
        val topRight = dataStoreManager.readerCornerContent(ReaderPageCorner.TOP_RIGHT).first()
        val hasTopStatus = topLeft != ReaderCornerContent.NONE || topRight != ReaderCornerContent.NONE

        val density = metrics.density
        val fontSizePx = fontSizeSp * density
        val lineSpacingPx = 2.5f * density
        val typeface = resolveTypeface(fontType, customFontPath)
        val baseMarginTop = (marginTopDp + if (hasTopStatus) 38f else 0f) * density
        val baseMarginBottom = marginBottomDp * density
        val fontSpacing = Paint(Paint.ANTI_ALIAS_FLAG).run {
            textSize = fontSizePx
            this.typeface = typeface
            fontSpacing
        }
        val balanceOffset = calculateReaderVerticalBalanceOffset(
            availableHeightPx = metrics.heightPixels - baseMarginTop - baseMarginBottom,
            lineHeightPx = fontSpacing * lineHeight + lineSpacingPx,
            maxShiftPx = baseMarginBottom
        )
        val engine = PageLayoutEngine().apply {
            configure(
                width = metrics.widthPixels,
                height = metrics.heightPixels,
                fontSizePx = fontSizePx,
                lineSpacingPx = lineSpacingPx,
                lineSpacingMult = lineHeight,
                letterSpacingPx = letterSpacingDp * density,
                fontType = fontType,
                customTypeface = typeface,
                typeface = typeface,
                marginLeftPx = marginLeftDp * density,
                marginRightPx = marginRightDp * density,
                marginTopPx = baseMarginTop + balanceOffset,
                marginBottomPx = baseMarginBottom - balanceOffset,
                chapterCount = parser.getChapterCount()
            )
        }

        val result = mutableMapOf<Long, String>()
        bookmarks.groupBy { it.chapterIndex }.forEach { (chapterIndex, chapterBookmarks) ->
            currentCoroutineContext().ensureActive()
            val chapterText = exportOrNull {
                formatChapterText(
                    raw = parser.getChapterContent(chapterIndex),
                    format = format,
                    chapterTitle = chapterTitles[chapterIndex].orEmpty(),
                    fontSizeSp = fontSizeSp,
                    paragraphSpacingDp = paragraphSpacingDp,
                    firstLineIndent = firstLineIndent
                )
            } ?: return@forEach
            if (chapterText.isEmpty()) return@forEach

            val layout = exportOrNull { engine.layout(chapterIndex, chapterText) }
                ?: return@forEach
            chapterBookmarks.forEach { bookmark ->
                currentCoroutineContext().ensureActive()
                val page = layout.pages.getOrNull(bookmark.position.toInt())
                    ?: layout.pages.lastOrNull()
                    ?: return@forEach
                result[bookmark.id] = chapterText
                    .subSequence(page.startCharOffset, page.endCharOffset)
                    .toString()
            }
        }
        return result
    }

    private fun formatChapterText(
        raw: CharSequence,
        format: BookFormat,
        chapterTitle: String,
        fontSizeSp: Float,
        paragraphSpacingDp: Float,
        firstLineIndent: Float
    ): CharSequence {
        if (raw.isEmpty()) return raw
        var skipFirstParagraphIndent = false
        val chapterText = if (format == BookFormat.TXT && raw !is Spanned) {
            val newlineIndex = raw.indexOf('\n')
            if (newlineIndex > 0) {
                val title = raw.substring(0, newlineIndex)
                if (shouldStyleTxtChapterTitle(title, chapterTitle)) {
                    skipFirstParagraphIndent = true
                    val body = raw.substring(newlineIndex + 1)
                    SpannableString("$title\n\n$body").apply {
                        setSpan(
                            AbsoluteSizeSpan(txtChapterTitleFontSize(fontSizeSp), true),
                            0,
                            title.length,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                        setSpan(
                            StyleSpan(Typeface.BOLD),
                            0,
                            title.length,
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                } else {
                    raw
                }
            } else {
                raw
            }
        } else {
            raw
        }
        val metrics = context.resources.displayMetrics
        return ReaderParagraphFormatter.applyFirstLineIndent(
            text = chapterText,
            indentCharacters = firstLineIndent,
            textSizePx = fontSizeSp * metrics.scaledDensity,
            paragraphSpacingPx = paragraphSpacingDp * metrics.density,
            skipFirstNonEmptyParagraph = skipFirstParagraphIndent
        )
    }

    private fun resolveTypeface(fontType: String, customFontPath: String?): Typeface {
        return when (fontType) {
            "serif" -> com.huangder.lumibooks.ui.reader.engine.readerSerifTypeface(context)
            "fangsong" -> DownloadedFonts.typeface(context, "fangsong")
                ?: Typeface.DEFAULT
            "kaiti" -> runCatching { ResourcesCompat.getFont(context, R.font.lxgw_wenkai) }
                .getOrNull()
                ?: Typeface.DEFAULT
            "custom" -> customFontPath
                ?.let { path -> runCatching { Typeface.createFromFile(File(path)) }.getOrNull() }
                ?: Typeface.DEFAULT
            else -> Typeface.DEFAULT
        }
    }
    private inline fun <T> exportOrNull(block: () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

}
