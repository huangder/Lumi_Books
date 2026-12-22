package com.huangder.lumibooks.data.local

import com.huangder.lumibooks.replacement.BookReplacementRules
import com.huangder.lumibooks.replacement.ReplacementRule
import com.huangder.lumibooks.replacement.SharedReplacementRules

import com.huangder.lumibooks.domain.model.AppFontSize
import com.huangder.lumibooks.util.ExternalImportDestination
import com.huangder.lumibooks.domain.model.LongPressSelectionRange
import com.huangder.lumibooks.domain.model.ReaderControlSettings
import com.huangder.lumibooks.domain.model.SelectionMenuSettings
import com.huangder.lumibooks.domain.model.ReaderVolumeKeyAction
import com.huangder.lumibooks.domain.model.CatalogProgressScope
import com.huangder.lumibooks.domain.model.moveRule
import kotlinx.coroutines.launch

import android.content.Context
import com.huangder.lumibooks.domain.model.MenuAnimationStyle
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.huangder.lumibooks.R
import com.huangder.lumibooks.domain.model.ReceivedNotice
import com.huangder.lumibooks.domain.model.CustomFontPreset
import com.huangder.lumibooks.domain.model.CustomFontPresetCodec
import com.huangder.lumibooks.domain.model.HighlightPalette
import com.huangder.lumibooks.domain.model.HighlightPaletteCodec
import com.huangder.lumibooks.domain.model.AppIconStyle
import com.huangder.lumibooks.domain.model.AppUiIconStyle
import com.huangder.lumibooks.domain.model.LumiEasterEgg
import com.huangder.lumibooks.domain.model.BookOpenTransition
import com.huangder.lumibooks.domain.model.WebdavConfig
import com.huangder.lumibooks.domain.model.WebdavSyncContent
import com.huangder.lumibooks.domain.model.ReaderBackgroundPreset
import com.huangder.lumibooks.domain.model.ReaderBackgroundPresetCodec
import com.huangder.lumibooks.domain.model.ReaderBackgroundType
import com.huangder.lumibooks.domain.model.ReaderCornerContent
import com.huangder.lumibooks.domain.model.ReaderCornerMargins
import com.huangder.lumibooks.domain.model.ReaderEdgeTapMode
import com.huangder.lumibooks.domain.model.ReaderPageCorner
import com.huangder.lumibooks.domain.model.ReaderTextAlignment
import com.huangder.lumibooks.domain.model.normalizeAppAccentHex
import com.huangder.lumibooks.domain.model.ReaderWritingMode
import com.huangder.lumibooks.domain.model.ReaderThemeSettings
import com.huangder.lumibooks.domain.model.ReaderThemeSuite
import com.huangder.lumibooks.domain.model.ReaderThemeSuiteCodec
import com.huangder.lumibooks.domain.model.ReaderThemeSuiteState
import com.huangder.lumibooks.domain.model.ReaderThemeSuites
import com.huangder.lumibooks.domain.model.ReaderThemeSuites.withPublisherFontForLegacySepia
import com.huangder.lumibooks.domain.model.usesReaderBackground
import com.huangder.lumibooks.domain.model.ReaderPunctuationWidth
import com.huangder.lumibooks.domain.model.ReaderLayoutTarget
import com.huangder.lumibooks.domain.model.PdfPageMode
import com.huangder.lumibooks.domain.model.PageRenderMode
import com.huangder.lumibooks.domain.model.ReaderPageAnimationSettings
import com.huangder.lumibooks.domain.model.ReaderPageTransition
import com.huangder.lumibooks.domain.model.ReaderFirstOpenHintPolicy
import com.huangder.lumibooks.domain.model.defaultReaderCornerContent
import com.huangder.lumibooks.domain.model.LiquidGlassStyle
import com.huangder.lumibooks.domain.model.LiquidGlassSamplingQuality
import com.huangder.lumibooks.util.LaunchThemeController
import com.huangder.lumibooks.util.LaunchThemeSnapshot
import com.huangder.lumibooks.util.WelcomeLaunchSnapshot
import com.huangder.lumibooks.util.UpdateChecker
import kotlin.math.roundToInt
import com.huangder.lumibooks.util.epub.EpubRenderMode
import com.huangder.lumibooks.util.parser.TxtTocRule
import com.huangder.lumibooks.util.parser.TxtTocRuleBuiltIns
import com.huangder.lumibooks.util.parser.TxtTocRuleCodec
import com.huangder.lumibooks.util.parser.TxtTocRuleCompiler
import com.huangder.lumibooks.util.parser.TxtTocRuleOrigin
import com.huangder.lumibooks.util.parser.TxtTocRuleKey
import com.huangder.lumibooks.util.parser.TxtTocDialect
import com.huangder.lumibooks.util.parser.TxtTocRuleImport
import com.huangder.lumibooks.util.parser.TxtTocRuleImportException
import com.huangder.lumibooks.util.parser.TxtTocRuleImportResult
import com.huangder.lumibooks.util.parser.LegadoTxtTocRuleCodec
import com.huangder.lumibooks.tts.ExternalTtsProtocol
import com.huangder.lumibooks.tts.ExternalTtsResumePosition
import com.huangder.lumibooks.tts.TtsListeningPosition
import com.huangder.lumibooks.tts.TtsStartChoice
import com.huangder.lumibooks.tts.ListeningDisplayStyle
import com.huangder.lumibooks.tts.ListeningPageSettings
import com.huangder.lumibooks.tts.SubtitleSeekGesture
import com.huangder.lumibooks.tts.TtsReaderResumeChoice
import com.huangder.lumibooks.tts.ExternalTtsSettings
import com.huangder.lumibooks.tts.ExternalTtsConfig
import com.huangder.lumibooks.tts.FloatingSubtitleSettings
import com.huangder.lumibooks.tts.FloatingSubtitleStyle
import com.huangder.lumibooks.tts.TtsPauseDuration
import com.huangder.lumibooks.tts.TtsHighlightStyle
import com.huangder.lumibooks.tts.TtsSettingsStore
import com.huangder.lumibooks.domain.model.BookPositionUse
import com.huangder.lumibooks.domain.model.BookPositionSource
import com.huangder.lumibooks.tts.TtsProviderSelection
import com.huangder.lumibooks.tts.TtsProsodyMode
import com.huangder.lumibooks.tts.TtsProsodySettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import com.huangder.lumibooks.data.backup.PortablePreference
import com.huangder.lumibooks.data.backup.isReaderThemePreference
import com.huangder.lumibooks.data.backup.withoutProcessedBackgrounds
import com.huangder.lumibooks.data.backup.shouldApplyIncomingPortablePreference
import java.security.MessageDigest
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

internal data class BookshelfSortPreferences(
    val mode: String,
    val order: List<String>,
    val spineRowsByScene: Map<String, Map<String, Int>>,
    /** Per spine scene: items lying on top of the flat book before them in the order. */
    val spineStackedByScene: Map<String, Set<String>> = emptyMap()
)

/** Where the bookshelf was last left: encoded filter and folder (null is the root). */
internal data class BookshelfLocation(val filter: String, val folderId: String?)

data class StoredNotesExportTemplate(
    val header: String,
    val entry: String,
    val extension: String
)

data class StoredExcerptPreferences(
    val styleName: String,
    val aspectRatioName: String,
    val signature: String
)

internal data class StartupNavigationSnapshot(val screen: String, val bookshelfLayoutMode: Int)

data class ReaderPreferencesSnapshot(
    val fontSize: Float,
    val lineHeight: Float,
    val letterSpacing: Float,
    val textAlignment: ReaderTextAlignment,
    val fontType: String,
    val marginLeft: Float,
    val marginRight: Float,
    val marginTop: Float,
    val marginBottom: Float,
    val readerTheme: String,
    val brightness: Float,
    val customFontPath: String?,
    val customFonts: List<CustomFontPreset>,
    val readerBackgroundSelection: String,
    val readerBackgroundColorSelection: String,
    val readerBackgroundImageOpacity: Float,
    val readerBackgroundImageBlurDp: Float,
    val customReaderBackgrounds: List<ReaderBackgroundPreset>,
    val preserveEpubBackground: Boolean,
    /** 书籍原排版下整页图片按屏幕比例裁切铺满（默认等比留白）。 */
    val pageImageCrop: Boolean,
    val readerTextColor: Int?,
    val pageAnimationSettings: ReaderPageAnimationSettings,
    val pageTransition: String,
    val readerThemeSuiteState: ReaderThemeSuiteState,
    val readerThemeSuiteBookScoped: Boolean,
    val readerButtonContrastEnabled: Boolean = false,
    val readerThemeSuiteBookActiveId: String?,
    val readerThemeSuiteBookActiveBookLayoutId: String?,
    val pdfPageMode: String,
    /** CBZ 漫画翻页方向："ltr" | "rtl"；null 表示尚未选择，交给 ComicInfo.xml 决定。 */
    val cbzReadingDirection: String?,
    val showReaderChapterProgress: Boolean,
    val showReaderPageNumber: Boolean,
    val showReaderBattery: Boolean,
    val volumeKeyUpAction: ReaderVolumeKeyAction,
    val volumeKeyDownAction: ReaderVolumeKeyAction,
    val bookmarkRemarkPromptEnabled: Boolean,
    val bionicReadingEnabled: Boolean,
    val punctuationWidth: ReaderPunctuationWidth,
    val pageBottomAligned: Boolean,
    val comicModeEnabled: Boolean,
    val lineGuideEnabled: Boolean,
    val lineGuideDimLevel: Int,
    /** Per-book foreign-language mode (interlinear glosses under looked-up words). */
    val foreignLanguageMode: Boolean = false,
    val autoReadingSpeed: Float,
    val bodyFontWeight: Float,
    val eInkModeEnabled: Boolean,
    val twoPageSpreadEnabled: Boolean,
    /** 栅格页面（PDF / CBZ）解码清晰度："normal" | "high" | "native"。 */
    val pageRenderMode: String,
    val screenSleepTimeoutSeconds: Int,
    val readerEdgeTapMode: ReaderEdgeTapMode,
    val readerTopLeftContent: ReaderCornerContent,
    val readerTopRightContent: ReaderCornerContent,
    val readerBottomLeftContent: ReaderCornerContent,
    val readerBottomRightContent: ReaderCornerContent,
    /** 四角信息区（页眉/页脚）边距；空字段表示跟随正文 / 沿用旧版默认位置。 */
    val readerCornerMargins: ReaderCornerMargins,
    val readerDisplayMode: String,
    val paragraphSpacing: Float,
    val firstLineIndent: Float,
    val chineseMode: String,
    val selectionMenuItems: SelectionMenuSettings,
    val readerControlSettings: ReaderControlSettings = ReaderControlSettings(),
    val longPressSelectionRange: LongPressSelectionRange = LongPressSelectionRange.DEFAULT,
    val customHighlightPalettes: List<HighlightPalette>,
    val activeHighlightPaletteId: String?,
    val renderMode: EpubRenderMode,
    val txtEncoding: String,
    val txtTocRuleId: String,
    val txtEncodingHintShown: Boolean,
    val epubLayoutHintShown: Boolean,
    val mobiLayoutHintShown: Boolean,
    val readerFirstOpenHintAcknowledgementCount: Int,
    val readerFirstOpenHintsDisabled: Boolean,
    val optimizeLayout: Boolean,
    val useEpubCss: Boolean,
    val readerWritingMode: ReaderWritingMode,
    val imageAdjustments: com.huangder.lumibooks.domain.model.ReaderImageAdjustments =
        com.huangder.lumibooks.domain.model.ReaderImageAdjustments(),
    val rasterHorizontalCropEnabled: Boolean = false,
    val rasterManualCropEnabled: Boolean = false,
    val rasterManualCrop: com.huangder.lumibooks.ui.reader.RasterManualCrop = com.huangder.lumibooks.ui.reader.RasterManualCrop(),
    /** PDF / CBZ 的按书锁定缩放比例。 */
    val rasterZoomLocked: Boolean = false,
    val rasterZoomScale: Float = 1f,
    val epubComicReader: Boolean = false,
)

@Singleton
class DataStoreManager @Inject constructor(
    @ApplicationContext private val context: Context
) : TtsSettingsStore {
    // Application-owned writer finishes final slider commits even when the reader closes.
    private val imageAdjustmentWrites = kotlinx.coroutines.channels.Channel<Pair<String,
        com.huangder.lumibooks.domain.model.ReaderImageAdjustments>>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private val imageAdjustmentScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )
    init {
        imageAdjustmentScope.launch {
            for ((bookId, settings) in imageAdjustmentWrites) {
                try {
                    saveReaderImageAdjustments(bookId, settings)
                } catch (error: java.io.IOException) {
                    android.util.Log.e("DataStoreManager", "Could not save image adjustments", error)
                }
            }
        }
    }

    fun persistReaderImageAdjustments(bookId: String, settings: com.huangder.lumibooks.domain.model.ReaderImageAdjustments) {
        imageAdjustmentWrites.trySend(bookId to settings.normalized())
    }

    suspend fun saveReaderImageAdjustments(bookId: String, settings: com.huangder.lumibooks.domain.model.ReaderImageAdjustments) {
        context.dataStore.edit { it[stringPreferencesKey("reader_image_adjustments_$bookId")] = settings.encode() }
    }
    suspend fun saveRasterHorizontalCropEnabled(bookId: String, enabled: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey("raster_horizontal_crop_$bookId")] = enabled }
    }
    suspend fun saveRasterManualCrop(bookId: String, enabled: Boolean,
        crop: com.huangder.lumibooks.ui.reader.RasterManualCrop) {
        context.dataStore.edit {
            it[booleanPreferencesKey("raster_manual_crop_enabled_$bookId")] = enabled
            it[stringPreferencesKey("raster_manual_crop_$bookId")] = crop.normalized().encode()
        }
    }

    internal fun replacementRules(bookId: String): Flow<BookReplacementRules> =
        context.dataStore.data
            .onStart { context.dataStore.edit { SharedReplacementRules.migrate(it) } }
            .map { SharedReplacementRules.read(it, bookId) }
            .distinctUntilChanged()

    internal suspend fun updateReplacementRules(
        bookId: String,
        transform: (BookReplacementRules) -> BookReplacementRules
    ) {
        context.dataStore.edit { preferences ->
            SharedReplacementRules.update(preferences, bookId, transform)
        }
    }

    /** The shared purification library, for the management page. */
    internal fun replacementDefaults() = context.dataStore.data
        .onStart { context.dataStore.edit { SharedReplacementRules.migrate(it) } }
        .map { SharedReplacementRules.defaults(it) }

    internal suspend fun changeReplacementDefaults(change: (BookReplacementRules) -> BookReplacementRules) {
        context.dataStore.edit { SharedReplacementRules.changeDefaults(it, change) }
    }

    internal fun replacementLibrary(): Flow<List<com.huangder.lumibooks.replacement.ReplacementRule>> =
        context.dataStore.data
            .onStart { context.dataStore.edit { SharedReplacementRules.migrate(it) } }
            .map { SharedReplacementRules.library(it) }
            .distinctUntilChanged()

    internal suspend fun deleteReplacementDefinitions(ids: Set<String>) {
        context.dataStore.edit { SharedReplacementRules.deleteDefinitions(it, ids) }
    }

    internal suspend fun updateReplacementDefinition(rule: ReplacementRule) {
        context.dataStore.edit { SharedReplacementRules.updateDefinition(it, rule) }
    }

    internal suspend fun moveReplacementDefinition(id: String, delta: Int) {
        context.dataStore.edit { SharedReplacementRules.moveDefinition(it, id, delta) }
    }

    internal suspend fun importReplacementRules(payload: String): com.huangder.lumibooks.replacement.ReplacementImportCounts {
        val rules = com.huangder.lumibooks.replacement.ReplacementRuleTransfer.decode(payload)
        var counts = com.huangder.lumibooks.replacement.ReplacementImportCounts(0, 0)
        context.dataStore.edit { counts = SharedReplacementRules.importDefinitions(it, rules) }
        return counts
    }

    internal suspend fun exportReplacementRules(ids: Set<String>?): String {
        val library = replacementLibrary().first()
        return com.huangder.lumibooks.replacement.ReplacementRuleTransfer.encode(
            if (ids == null) library else library.filter { it.id in ids }
        )
    }

    fun bookReview(bookId: String): Flow<String> = context.dataStore.data.map { preferences ->
        preferences[stringPreferencesKey("book_review_$bookId")].orEmpty()
    }.distinctUntilChanged()

    fun bookReviewRating(bookId: String): Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[floatPreferencesKey("book_review_rating_$bookId")] ?: 0f).coerceIn(0f, 5f)
    }.distinctUntilChanged()

    /** True once the finish-page fireworks have played for this book (synced with other preferences). */
    fun bookFinishCelebrated(bookId: String): Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[booleanPreferencesKey("book_finish_celebrated_$bookId")] == true
    }.distinctUntilChanged()

    suspend fun setBookFinishCelebrated(bookId: String) {
        context.dataStore.edit { it[booleanPreferencesKey("book_finish_celebrated_$bookId")] = true }
    }

    suspend fun saveBookReviewRating(bookId: String, rating: Float) {
        context.dataStore.edit { it[floatPreferencesKey("book_review_rating_$bookId")] = rating.coerceIn(0f, 5f) }
    }

    suspend fun saveBookReview(bookId: String, review: String, rating: Float) {
        val reviewKey = stringPreferencesKey("book_review_$bookId")
        val ratingKey = floatPreferencesKey("book_review_rating_$bookId")
        context.dataStore.edit { preferences ->
            if (review.isBlank()) preferences.remove(reviewKey) else preferences[reviewKey] = review
            preferences[ratingKey] = rating.coerceIn(0f, 5f)
        }
    }

    val excerptPreferences: Flow<StoredExcerptPreferences?> = context.dataStore.data.map { preferences ->
        if (preferences[EXCERPT_STYLE] == null && preferences[EXCERPT_ASPECT_RATIO] == null &&
            preferences[EXCERPT_SIGNATURE] == null) {
            null
        } else {
            StoredExcerptPreferences(
                styleName = preferences[EXCERPT_STYLE].orEmpty(),
                aspectRatioName = preferences[EXCERPT_ASPECT_RATIO].orEmpty(),
                signature = preferences[EXCERPT_SIGNATURE].orEmpty()
            )
        }
    }.distinctUntilChanged()

    suspend fun saveExcerptPreferences(value: StoredExcerptPreferences) {
        context.dataStore.edit { preferences ->
            preferences[EXCERPT_STYLE] = value.styleName
            preferences[EXCERPT_ASPECT_RATIO] = value.aspectRatioName
            preferences[EXCERPT_SIGNATURE] = value.signature
        }
    }

    val notesExportTemplate: Flow<StoredNotesExportTemplate?> = context.dataStore.data.map { preferences ->
        if (preferences[NOTES_EXPORT_HEADER] == null && preferences[NOTES_EXPORT_ENTRY] == null) null
        else StoredNotesExportTemplate(
            header = preferences[NOTES_EXPORT_HEADER].orEmpty(),
            entry = preferences[NOTES_EXPORT_ENTRY].orEmpty(),
            extension = preferences[NOTES_EXPORT_EXTENSION] ?: "md"
        )
    }.distinctUntilChanged()

    suspend fun saveNotesExportTemplate(value: StoredNotesExportTemplate) {
        context.dataStore.edit { preferences ->
            preferences[NOTES_EXPORT_HEADER] = value.header
            preferences[NOTES_EXPORT_ENTRY] = value.entry
            preferences[NOTES_EXPORT_EXTENSION] = value.extension
        }
    }

    private val readerMigrationMutex = Mutex()
    @Volatile private var readerMigrationsComplete = false
    private val deviceSupportsHdr: Boolean by lazy {
        context.getSystemService(DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
            ?.isHdr == true
    }

    companion object {
        private val NOTES_EXPORT_HEADER = stringPreferencesKey("notes_export_header")
        private val NOTES_EXPORT_ENTRY = stringPreferencesKey("notes_export_entry")
        private val NOTES_EXPORT_EXTENSION = stringPreferencesKey("notes_export_extension")

        private val EXCERPT_STYLE = stringPreferencesKey("excerpt_style")
        private val EXCERPT_ASPECT_RATIO = stringPreferencesKey("excerpt_aspect_ratio")
        private val EXCERPT_SIGNATURE = stringPreferencesKey("excerpt_signature")

        const val SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM = 0
        val SCREEN_SLEEP_TIMEOUT_SECONDS_OPTIONS = listOf(SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM, 30, 60, 300, 600, 1200, 1800, 2400, 3000, 3600, 5400, 7200)
        const val DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS = SCREEN_SLEEP_TIMEOUT_FOLLOW_SYSTEM

        const val STARTUP_SCREEN_HOME = "home"
        const val STARTUP_SCREEN_BOOKSHELF = "bookshelf"
        const val STARTUP_SCREEN_STATISTICS = "statistics"
        const val DEFAULT_STARTUP_SCREEN = STARTUP_SCREEN_HOME
        const val DEFAULT_SHOW_BOTTOM_BAR_LABELS = false
        const val DEFAULT_ANIMATE_BOTTOM_BAR_ICONS = true

        fun normalizeStartupScreen(value: String?): String = when (value) {
            STARTUP_SCREEN_BOOKSHELF -> STARTUP_SCREEN_BOOKSHELF
            STARTUP_SCREEN_STATISTICS -> STARTUP_SCREEN_STATISTICS
            else -> STARTUP_SCREEN_HOME
        }

        // 阅读设置
        private val FONT_SIZE = floatPreferencesKey("font_size")
        private val LINE_HEIGHT = floatPreferencesKey("line_height")
        private val LETTER_SPACING = floatPreferencesKey("letter_spacing")
        private val TEXT_ALIGNMENT = stringPreferencesKey("text_alignment")
        private val FONT_TYPE = stringPreferencesKey("font_type")
        private val READER_THEME = stringPreferencesKey("reader_theme")
        private val DEFAULT_RENDER_MODE = stringPreferencesKey("default_render_mode")
        private val MARGIN_HORIZ = floatPreferencesKey("margin_horiz")
        private val MARGIN_VERT = floatPreferencesKey("margin_vert")
        private val MARGIN_LEFT = floatPreferencesKey("margin_left")
        private val MARGIN_RIGHT = floatPreferencesKey("margin_right")
        private val MARGIN_TOP = floatPreferencesKey("margin_top")
        private val MARGIN_BOTTOM = floatPreferencesKey("margin_bottom")
        private val BRIGHTNESS = floatPreferencesKey("brightness")
        private val CUSTOM_FONT_PATH = stringPreferencesKey("custom_font_path")
        private val CUSTOM_FONTS = stringPreferencesKey("custom_fonts")
        private val REMOTE_FONT_VERSIONS = stringPreferencesKey("remote_font_versions")
        private val READER_BACKGROUND_SELECTION = stringPreferencesKey("reader_background_selection")
        private val READER_BACKGROUND_COLOR_SELECTION = stringPreferencesKey("reader_background_color_selection")
        private val READER_BACKGROUND_IMAGE_OPACITY = floatPreferencesKey("reader_background_image_opacity")
        private val READER_BACKGROUND_IMAGE_BLUR_DP = floatPreferencesKey("reader_background_image_blur_dp")
        private val CUSTOM_READER_BACKGROUNDS = stringPreferencesKey("custom_reader_backgrounds")
        private val PRESERVE_EPUB_BACKGROUND = booleanPreferencesKey("preserve_epub_background")
        private val PAGE_IMAGE_CROP = booleanPreferencesKey("page_image_crop")
        private val READER_TEXT_COLOR = intPreferencesKey("reader_text_color")
        private val READER_THEME_SUITES = stringPreferencesKey("reader_theme_suites")
        private val READER_BUTTON_CONTRAST_ENABLED = booleanPreferencesKey("reader_button_contrast_enabled")
        private val ACTIVE_READER_THEME_SUITE_ID = stringPreferencesKey("active_reader_theme_suite_id")
        private val ACTIVE_BOOK_LAYOUT_THEME_SUITE_ID =
            stringPreferencesKey("active_book_layout_theme_suite_id")
        private val TXT_TOC_CUSTOM_RULES = stringPreferencesKey("txt_toc_custom_rules_v1")
        private val TXT_TOC_LEGADO_RULES = stringPreferencesKey("txt_toc_legado_rules_v1")
        private val TXT_TOC_COMPAT_NOTICE = booleanPreferencesKey("txt_toc_compat_notice_ack_v1")
        private val READER_THEME_SUITES_VERSION = intPreferencesKey("reader_theme_suites_version")
        /** 主题套装数据版本：6 = 原排版护眼套装恢复原书字体。 */
        private const val READER_THEME_SUITES_VERSION_VALUE = 6
        private val PAGE_TRANSITION = stringPreferencesKey("page_transition")
        private val PAGE_TRANSITION_SLIDE_DURATION_MS = intPreferencesKey("page_transition_slide_duration_ms")
        private val PAGE_TRANSITION_SCROLL_DURATION_MS = intPreferencesKey("page_transition_scroll_duration_ms")
        private val PAGE_TRANSITION_FADE_DURATION_MS = intPreferencesKey("page_transition_fade_duration_ms")
        private val PAGE_TRANSITION_CURL_DURATION_MS = intPreferencesKey("page_transition_curl_duration_ms")
        private val PAGE_TRANSITION_WAVE_DURATION_MS = intPreferencesKey("page_transition_wave_duration_ms")
        private val CUSTOM_HIGHLIGHT_COLORS = stringPreferencesKey("custom_highlight_colors")
        private val CUSTOM_HIGHLIGHT_PALETTES = stringPreferencesKey("custom_highlight_palettes")
        private val ACTIVE_HIGHLIGHT_PALETTE_ID = stringPreferencesKey("active_highlight_palette_id")
        private val SELECTION_MENU_ITEMS = stringPreferencesKey("selection_menu_items")
        private val READER_CONTROL_SETTINGS = stringPreferencesKey("reader_control_settings")
        private val LONG_PRESS_SELECTION_RANGE = stringPreferencesKey("long_press_selection_range")
        private val TTS_FLOATING_WINDOW = booleanPreferencesKey("tts_floating_window")
        private val TTS_READER_X = floatPreferencesKey("tts_reader_capsule_x")
        private val TTS_READER_Y = floatPreferencesKey("tts_reader_capsule_y")
        private val TTS_READER_DOCK = stringPreferencesKey("tts_reader_capsule_dock")
        private val TTS_FLOATING_X_FRACTION = floatPreferencesKey("tts_floating_x_fraction")
        private val TTS_FLOATING_Y_FRACTION = floatPreferencesKey("tts_floating_y_fraction")
        private val TTS_FLOATING_BACKGROUND_COLOR = stringPreferencesKey("tts_floating_background_color")
        private val TTS_FLOATING_BACKGROUND_OPACITY = floatPreferencesKey("tts_floating_background_opacity")
        private val TTS_FLOATING_CORNER_RADIUS_DP = floatPreferencesKey("tts_floating_corner_radius_dp")
        private val TTS_FLOATING_WIDTH_DP = floatPreferencesKey("tts_floating_width_dp")
        private val TTS_FLOATING_HEIGHT_DP = floatPreferencesKey("tts_floating_height_dp")
        private val TTS_FLOATING_STYLE = stringPreferencesKey("tts_floating_style")
        private val TTS_FLOATING_FONT_SIZE_SP = floatPreferencesKey("tts_floating_font_size_sp")
        private val TTS_FLOATING_HIGHLIGHT_COLOR = stringPreferencesKey("tts_floating_highlight_color")
        private val TTS_FLOATING_SHOW_NEXT_LINE = booleanPreferencesKey("tts_floating_show_next_line")
        private val TTS_FLOATING_LOCKED = booleanPreferencesKey("tts_floating_locked")
        private val PREFERRED_TTS_ENGINE = stringPreferencesKey("preferred_tts_engine")
        private val TTS_PROVIDER_SELECTION = stringPreferencesKey("tts_provider_selection")
        private val TTS_START_CHOICE = stringPreferencesKey("tts_start_choice")
        private val TTS_PAGE_DEFAULT_STYLE = stringPreferencesKey("tts_page_default_style")
        private val TTS_SUBTITLE_SEEK_GESTURE = stringPreferencesKey("tts_subtitle_seek_gesture")
        private val TTS_ALLOW_CONCURRENT_PLAYBACK = booleanPreferencesKey("tts_allow_concurrent_playback")
        private val TTS_READER_HIGHLIGHT_STYLE = stringPreferencesKey("tts_reader_highlight_style")
        private val TTS_CONTINUE_ON_READER_EXIT = booleanPreferencesKey("tts_continue_on_reader_exit")
        private val TTS_READER_RESUME_CHOICE = stringPreferencesKey("tts_reader_resume_choice")
        private val TTS_READER_RESUME_HINT_MIGRATED = booleanPreferencesKey("tts_reader_resume_hint_migrated_v1")
        private val BODY_FONT_WEIGHT = intPreferencesKey("body_font_weight")
        private val BODY_FONT_WEIGHT_PRECISE = floatPreferencesKey("body_font_weight_precise")
        private val APPLY_TO_BODY_ONLY = booleanPreferencesKey("apply_to_body_only")
        private val PARAGRAPH_SPACING = floatPreferencesKey("paragraph_spacing")
        private val FIRST_LINE_INDENT = floatPreferencesKey("first_line_indent")
        private val ADVANCED_DEFAULTS_VERSION = intPreferencesKey("advanced_defaults_version")
        private val PDF_PAGE_MODE = stringPreferencesKey("pdf_page_mode")
        private val SHOW_READER_CHAPTER_PROGRESS = booleanPreferencesKey("show_reader_chapter_progress")
        private val SHOW_READER_PAGE_NUMBER = booleanPreferencesKey("show_reader_page_number")
        private val SHOW_READER_BATTERY = booleanPreferencesKey("show_reader_battery")
        private val VOLUME_KEY_PAGE_TURN = booleanPreferencesKey("volume_key_page_turn")
        private val VOLUME_KEY_UP_ACTION = stringPreferencesKey("volume_key_up_action")
        private val VOLUME_KEY_DOWN_ACTION = stringPreferencesKey("volume_key_down_action")
        private val CATALOG_PROGRESS_SCOPE = stringPreferencesKey("reader_catalog_progress_scope")
        private val BOOKMARK_REMARK_PROMPT_ENABLED = booleanPreferencesKey("bookmark_remark_prompt_enabled")
        private val READER_PUNCTUATION_WIDTH = stringPreferencesKey("reader_punctuation_width")
        private val SHOW_READER_STATUS_BAR = booleanPreferencesKey("show_reader_status_bar")
        private val BIONIC_READING_ENABLED = booleanPreferencesKey("bionic_reading_enabled")
        private val READER_PAGE_BOTTOM_ALIGNED = booleanPreferencesKey("reader_page_bottom_aligned")
        private val COMIC_MODE = booleanPreferencesKey("comic_mode")
        private val SCREEN_SLEEP_TIMEOUT_SECONDS = intPreferencesKey("screen_sleep_timeout_seconds")
        private val READER_EDGE_TAP_MODE = stringPreferencesKey("reader_edge_tap_mode")
        private val READER_TOP_LEFT_CONTENT = stringPreferencesKey("reader_top_left_content")
        private val READER_TOP_RIGHT_CONTENT = stringPreferencesKey("reader_top_right_content")
        private val READER_BOTTOM_LEFT_CONTENT = stringPreferencesKey("reader_bottom_left_content")
        private val READER_BOTTOM_RIGHT_CONTENT = stringPreferencesKey("reader_bottom_right_content")
        // 四角信息区（页眉/页脚）边距；缺省表示跟随正文 / 沿用旧版默认位置
        private val READER_CORNER_MARGIN_LEFT = floatPreferencesKey("reader_corner_margin_left")
        private val READER_CORNER_MARGIN_RIGHT = floatPreferencesKey("reader_corner_margin_right")
        private val READER_CORNER_MARGIN_TOP = floatPreferencesKey("reader_corner_margin_top")
        private val READER_CORNER_MARGIN_BOTTOM = floatPreferencesKey("reader_corner_margin_bottom")
        private val TTS_PAUSE_DURATION = stringPreferencesKey("tts_pause_duration")
        private val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        private val TTS_SPEECH_RATE_MODE = stringPreferencesKey("tts_speech_rate_mode")
        private val TTS_PITCH = floatPreferencesKey("tts_pitch")
        private val TTS_PITCH_MODE = stringPreferencesKey("tts_pitch_mode")

        // 统计设置
        private val DAILY_GOAL = intPreferencesKey("daily_goal")

        // 应用设置
        private val APP_ICON_STYLE = stringPreferencesKey("app_icon_style")
        private val SHOW_BOTTOM_BAR_LABELS = booleanPreferencesKey("show_bottom_bar_labels")
        private val ANIMATE_BOTTOM_BAR_ICONS = booleanPreferencesKey("animate_bottom_bar_icons")
        private val APP_UI_ICON_STYLE = stringPreferencesKey("app_ui_icon_style")
        private val APP_THEME = stringPreferencesKey("app_theme")
        private val LUMI_EASTER_EGG_UNLOCKED = booleanPreferencesKey("lumi_easter_egg_unlocked")
        private val STARTUP_SCREEN = stringPreferencesKey("startup_screen")
        private val APP_ACCENT_COLOR = stringPreferencesKey("app_accent_color")
        private val APP_FONT_SIZE = stringPreferencesKey("app_font_size")
        private val GLOBAL_FONT_MODE = stringPreferencesKey("global_font_mode")
        private val REDUCE_TRANSPARENCY_ENABLED = booleanPreferencesKey("reduce_transparency_enabled")
        private val LIQUID_GLASS_SAMPLING_QUALITY = stringPreferencesKey("liquid_glass_sampling_quality")
        private val LIQUID_GLASS_STYLE = stringPreferencesKey("liquid_glass_style")
        private val LIQUID_GLASS_TRANSPARENCY = floatPreferencesKey("liquid_glass_transparency")
        private val LIQUID_GLASS_HDR_HIGHLIGHT_ENABLED = booleanPreferencesKey("liquid_glass_hdr_highlight_enabled")
        private val CARD_OUTLINES_ENABLED = booleanPreferencesKey("card_outlines_enabled")

        internal fun observeCardOutlinesEnabled(context: Context): Flow<Boolean> = context.dataStore.data
            .map { it[CARD_OUTLINES_ENABLED] ?: false }
            .distinctUntilChanged()
        private val DARK_MODE = stringPreferencesKey("dark_mode")
        private val ENTRANCE_ANIMATIONS_ENABLED = booleanPreferencesKey("entrance_animations_enabled")
        private val MOTION_PREFERENCE = stringPreferencesKey("motion_preference")
        private val MENU_ANIMATION_STYLE = stringPreferencesKey("menu_animation_style")
        private val BOOK_OPEN_TRANSITION = stringPreferencesKey("book_open_transition")
        private val COVER_READING_PROGRESS_ENABLED = booleanPreferencesKey("cover_reading_progress_enabled")
        private val SPACE_HAPTICS_ENABLED = booleanPreferencesKey("space_haptics_enabled")
        private val SPACE_HOME_ENABLED = booleanPreferencesKey("space_home_enabled")
        private val E_INK_MODE_ENABLED = booleanPreferencesKey("e_ink_mode_enabled")
        private val TWO_PAGE_SPREAD_ENABLED = booleanPreferencesKey("two_page_spread_enabled")
        private val PAGE_RENDER_MODE = stringPreferencesKey("page_render_mode")
        private val PREDICTIVE_BACK_ENABLED = booleanPreferencesKey("predictive_back_enabled")
        private val SPLASH_ENABLED = booleanPreferencesKey("splash_enabled")
        private val LAST_READ_BOOK = stringPreferencesKey("last_read_book")
        private val BOOKSHELF_LAYOUT_MODE = intPreferencesKey("bookshelf_layout_mode")
        private val SPINE_SHARP_COVERS = booleanPreferencesKey("spine_sharp_covers")
        private val BOOKSHELF_SORT_MODE = stringPreferencesKey("bookshelf_sort_mode")
        private val BOOKSHELF_CUSTOM_ORDER = stringPreferencesKey("bookshelf_custom_order")
        private val SPINE_ITEM_ROWS = stringPreferencesKey("spine_item_rows")
        private val SPINE_ITEM_STACKED = stringPreferencesKey("spine_item_stacked")
        private val SPINE_ITEM_POSES = stringPreferencesKey("spine_item_poses")
        private val BOOKSHELF_TILE_SIZES = stringPreferencesKey("bookshelf_tile_sizes")
        private val BOOKSHELF_LIVE_TILES = booleanPreferencesKey("bookshelf_live_tiles")
        private val BOOKSHELF_TILE_COLOR = stringPreferencesKey("bookshelf_tile_color")
        private val BOOKSHELF_LAST_FILTER = stringPreferencesKey("bookshelf_last_filter")
        private val BOOKSHELF_LAST_FOLDER_ID = stringPreferencesKey("bookshelf_last_folder_id")
        private val IMPORT_BOOKS_LAYOUT_MODE = intPreferencesKey("import_books_layout_mode")
        private val FOLDER_BOOKS_LAYOUT_MODE = intPreferencesKey("folder_books_layout_mode")
        private val FOLDER_BOOKS_SORT_MODE = stringPreferencesKey("folder_books_sort_mode")
        private val FOLDER_BOOKS_SORT_ASCENDING =
            booleanPreferencesKey("folder_books_sort_ascending")
        private val HAS_SEEN_WELCOME = booleanPreferencesKey("has_seen_welcome")
        private val COMPLETED_WELCOME_INSTALL_TIME = longPreferencesKey("completed_welcome_install_time")
        private val HAS_COMPLETED_WELCOME_LANGUAGE_SETUP = booleanPreferencesKey("has_completed_welcome_language_setup")
        private val BUILTIN_GUIDES_SEEDED_VERSION = intPreferencesKey("builtin_guides_seeded_version")
        private val BUILTIN_GUIDES_FOLDER_COVER_VERSION =
            intPreferencesKey("builtin_guides_folder_cover_version")
        private val READER_FIRST_OPEN_HINT_ACKNOWLEDGEMENT_COUNT =
            intPreferencesKey("reader_first_open_hint_acknowledgement_count")
        private val READER_FIRST_OPEN_HINTS_DISABLED =
            booleanPreferencesKey("reader_first_open_hints_disabled")

        // MinerU 第三方云解析设置
        private val MINERU_MODE = stringPreferencesKey("mineru_mode")
        private val MINERU_CONSENT_VERSION = intPreferencesKey("mineru_consent_version")
        private val MINERU_CONSENT_ACCEPTED_AT = longPreferencesKey("mineru_consent_accepted_at")

        // 外部 TTS 听书设置
        private val AI_TRANSLATION_SETTINGS = stringPreferencesKey("ai_translation_settings")
        private val EXTERNAL_TTS_ENABLED = booleanPreferencesKey("external_tts_enabled")
        private val EXTERNAL_TTS_PROTOCOL = stringPreferencesKey("external_tts_protocol")
        private val EXTERNAL_TTS_BASE_URL = stringPreferencesKey("external_tts_base_url")
        private val EXTERNAL_TTS_MODEL = stringPreferencesKey("external_tts_model")
        private val EXTERNAL_TTS_VOICE = stringPreferencesKey("external_tts_voice")
        private val EXTERNAL_TTS_STYLE = stringPreferencesKey("external_tts_style")
        private val EXTERNAL_TTS_ALLOW_HTTP = booleanPreferencesKey("external_tts_allow_http")
        private val EXTERNAL_TTS_CONSENT_VERSION = intPreferencesKey("external_tts_consent_version")
        private val EXTERNAL_TTS_CONSENT_ACCEPTED_AT = longPreferencesKey("external_tts_consent_accepted_at")
        private val EXTERNAL_TTS_CACHE_LIMIT_MB = intPreferencesKey("external_tts_cache_limit_mb")
        // WebDAV 同步设置
        private val WEBDAV_ENABLED = booleanPreferencesKey("webdav_enabled")
        private val WEBDAV_SERVER_URL = stringPreferencesKey("webdav_server_url")
        private val WEBDAV_USERNAME = stringPreferencesKey("webdav_username")
        private val WEBDAV_SYNC_PATH = stringPreferencesKey("webdav_sync_path")
        private val WEBDAV_LAST_SYNC_TIME = longPreferencesKey("webdav_last_sync_time")
        private val WEBDAV_SYNC_MODE = stringPreferencesKey("webdav_sync_mode")
        private val WEBDAV_SYNCED_BOOK_IDS = stringPreferencesKey("webdav_synced_book_ids")
        private val WEBDAV_SYNC_BOOK_FILES = booleanPreferencesKey("webdav_sync_book_files")
        private val WEBDAV_SYNC_BOOK_COVERS = booleanPreferencesKey("webdav_sync_book_covers")
        private val WEBDAV_SYNC_READING_RECORDS = booleanPreferencesKey("webdav_sync_reading_records")
        private val WEBDAV_SYNC_BOOKMARKS = booleanPreferencesKey("webdav_sync_bookmarks")
        private val WEBDAV_SYNC_NOTES = booleanPreferencesKey("webdav_sync_notes")
        private val WEBDAV_SYNC_PROFILE_SETTINGS = booleanPreferencesKey("webdav_sync_profile_settings")
        private val WEBDAV_SYNC_LIBRARY_ORGANIZATION = booleanPreferencesKey("webdav_sync_library_organization")
        private val WEBDAV_SYNC_READING_DATA = booleanPreferencesKey("webdav_sync_reading_data")
        private val WEBDAV_SYNC_READING_PROGRESS_ONLY = booleanPreferencesKey("webdav_sync_reading_progress_only")
        // 应用语言
        private val APP_LANGUAGE = stringPreferencesKey("app_language")

        // 个人信息
        private val AVATAR_URI = stringPreferencesKey("avatar_uri")
        private val EXTERNAL_IMPORT_DESTINATION = stringPreferencesKey("external_import_destination")
        private val AUTHORIZED_BOOK_DIRECTORIES = stringPreferencesKey("authorized_book_directories")
        private val NICKNAME = stringPreferencesKey("nickname")

        // 已接受的条款/政策版本（用于检查更新）
        private val ACCEPTED_TERMS_VERSION = intPreferencesKey("accepted_terms_version")
        private val ACCEPTED_PRIVACY_VERSION = intPreferencesKey("accepted_privacy_version")

        // 是否已完成首次启动的更新检查
        private val HAS_CHECKED_UPDATE_ON_START = booleanPreferencesKey("has_checked_update_on_start")
        private val ACKNOWLEDGED_NOTICE_IDS = stringSetPreferencesKey("acknowledged_notice_ids")
        private val RECEIVED_NOTICES = stringPreferencesKey("received_notices_v1")
        private val IGNORED_APP_UPDATE_VERSION_CODE = longPreferencesKey("ignored_app_update_version_code")
        private val APP_UPDATE_CHANNEL = stringPreferencesKey("app_update_channel")
        private val PORTABLE_PREFERENCE_METADATA = stringPreferencesKey("portable_preference_metadata_v1")
    }

    // 阅读设置
    fun readerPreferences(bookId: String): Flow<ReaderPreferencesSnapshot> =
        context.dataStore.data.map { preferences ->
            val horizontal = preferences[MARGIN_HORIZ] ?: 38f
            val vertical = preferences[MARGIN_VERT] ?: 64f
            val suites = readThemeSuites(preferences)
            val suiteState = ReaderThemeSuiteState(
                suites = suites,
                activeSuiteId = ReaderThemeSuites.resolveActiveId(
                    suites,
                    preferences[ACTIVE_READER_THEME_SUITE_ID],
                    ReaderLayoutTarget.READER_LAYOUT
                ),
                activeBookLayoutSuiteId = ReaderThemeSuites.resolveActiveId(
                    suites,
                    preferences[ACTIVE_BOOK_LAYOUT_THEME_SUITE_ID],
                    ReaderLayoutTarget.BOOK_LAYOUT
                )
            )
            val selectionItems = preferences.selectionMenuSettings()
            val themeSuiteBookScopedKey = booleanPreferencesKey("reader_theme_suite_book_scoped_$bookId")
            val themeSuiteBookActiveKey = stringPreferencesKey("reader_theme_suite_book_active_$bookId")
            val themeSuiteBookActiveBookLayoutKey =
                stringPreferencesKey("reader_theme_suite_book_active_book_layout_$bookId")
            val optimizeKey = booleanPreferencesKey("optimize_layout_$bookId")
            val cssKey = booleanPreferencesKey("use_epub_css_$bookId")
            val resolvedRenderMode = resolveRenderMode(preferences, bookId)
            fun cornerContent(corner: ReaderPageCorner): ReaderCornerContent {
                val stored = preferences[readerCornerKey(corner)]
                return if (stored == null) defaultReaderCornerContent(corner)
                else ReaderCornerContent.fromKey(stored)
            }
            ReaderPreferencesSnapshot(
                fontSize = preferences[FONT_SIZE] ?: 16f,
                lineHeight = preferences[LINE_HEIGHT] ?: 1.5f,
                letterSpacing = preferences[LETTER_SPACING] ?: 0f,
                textAlignment = ReaderTextAlignment.fromKey(preferences[TEXT_ALIGNMENT]),
                fontType = preferences[FONT_TYPE] ?: "system",
                marginLeft = preferences[MARGIN_LEFT] ?: horizontal,
                marginRight = preferences[MARGIN_RIGHT] ?: horizontal,
                marginTop = preferences[MARGIN_TOP] ?: vertical,
                marginBottom = preferences[MARGIN_BOTTOM] ?: vertical,
                readerTheme = preferences[READER_THEME] ?: "day",
                brightness = preferences[BRIGHTNESS] ?: -1f,
                customFontPath = preferences[CUSTOM_FONT_PATH],
                customFonts = CustomFontPresetCodec.decode(preferences[CUSTOM_FONTS]),
                readerBackgroundSelection = preferences[READER_BACKGROUND_SELECTION]
                    ?: preferences[READER_THEME]
                    ?: "day",
                readerBackgroundColorSelection = preferences[READER_BACKGROUND_COLOR_SELECTION]
                    ?: preferences.resolveLegacyBackgroundColorSelection(
                        preferences[READER_BACKGROUND_SELECTION] ?: ReaderThemeSuites.DAY_ID
                    ),
                readerBackgroundImageOpacity = (preferences[READER_BACKGROUND_IMAGE_OPACITY] ?: 1f)
                    .coerceIn(0f, 1f),
                readerBackgroundImageBlurDp = (preferences[READER_BACKGROUND_IMAGE_BLUR_DP] ?: 0f)
                    .coerceIn(0f, 40f),
                customReaderBackgrounds = ReaderBackgroundPresetCodec.decode(
                    preferences[CUSTOM_READER_BACKGROUNDS]
                ),
                preserveEpubBackground = preferences[PRESERVE_EPUB_BACKGROUND] ?: true,
                pageImageCrop = preferences[PAGE_IMAGE_CROP] ?: false,
                readerTextColor = preferences[READER_TEXT_COLOR],
                pageAnimationSettings = ReaderPageAnimationSettings(
                    slideDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                        ReaderPageAnimationSettings.MODE_SLIDE,
                        preferences[PAGE_TRANSITION_SLIDE_DURATION_MS]
                            ?: ReaderPageAnimationSettings.SLIDE_DEFAULT_MS
                    ),
                    scrollDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                        ReaderPageAnimationSettings.MODE_SCROLL,
                        preferences[PAGE_TRANSITION_SCROLL_DURATION_MS]
                            ?: ReaderPageAnimationSettings.SCROLL_DEFAULT_MS
                    ),
                    fadeDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                        ReaderPageAnimationSettings.MODE_FADE,
                        preferences[PAGE_TRANSITION_FADE_DURATION_MS]
                            ?: ReaderPageAnimationSettings.FADE_DEFAULT_MS
                    ),
                    curlDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                        ReaderPageAnimationSettings.MODE_CURL,
                        preferences[PAGE_TRANSITION_CURL_DURATION_MS]
                            ?: ReaderPageAnimationSettings.CURL_DEFAULT_MS
                    ),
                    waveDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                        ReaderPageAnimationSettings.MODE_WAVE,
                        preferences[PAGE_TRANSITION_WAVE_DURATION_MS]
                            ?: ReaderPageAnimationSettings.WAVE_DEFAULT_MS
                    )
                ),
                pageTransition = ReaderPageTransition.normalizeKey(preferences[PAGE_TRANSITION]),
                readerThemeSuiteState = suiteState,
                readerThemeSuiteBookScoped = preferences[themeSuiteBookScopedKey] ?: false,
                readerButtonContrastEnabled = preferences[READER_BUTTON_CONTRAST_ENABLED] ?: false,
                readerThemeSuiteBookActiveId = preferences[themeSuiteBookActiveKey],
                readerThemeSuiteBookActiveBookLayoutId =
                    preferences[themeSuiteBookActiveBookLayoutKey],
                pdfPageMode = PdfPageMode.normalizeKey(preferences[PDF_PAGE_MODE]),
                cbzReadingDirection = preferences[stringPreferencesKey("cbz_reading_direction_$bookId")],
                epubComicReader = preferences[booleanPreferencesKey("epub_comic_reader_$bookId")] ?: false,
                showReaderChapterProgress = preferences[SHOW_READER_CHAPTER_PROGRESS] ?: true,
                showReaderPageNumber = preferences[SHOW_READER_PAGE_NUMBER] ?: true,
                showReaderBattery = preferences[SHOW_READER_BATTERY] ?: true,
                volumeKeyUpAction = preferences[VOLUME_KEY_UP_ACTION]?.let(ReaderVolumeKeyAction::fromStorage)
                    ?: if (preferences[VOLUME_KEY_PAGE_TURN] == true) ReaderVolumeKeyAction.PREVIOUS_PAGE
                    else ReaderVolumeKeyAction.SYSTEM_VOLUME,
                volumeKeyDownAction = preferences[VOLUME_KEY_DOWN_ACTION]?.let(ReaderVolumeKeyAction::fromStorage)
                    ?: if (preferences[VOLUME_KEY_PAGE_TURN] == true) ReaderVolumeKeyAction.NEXT_PAGE
                    else ReaderVolumeKeyAction.SYSTEM_VOLUME,
                bookmarkRemarkPromptEnabled = preferences[BOOKMARK_REMARK_PROMPT_ENABLED] ?: true,
                bionicReadingEnabled = preferences[BIONIC_READING_ENABLED] ?: false,
                punctuationWidth = ReaderPunctuationWidth.fromKey(preferences[READER_PUNCTUATION_WIDTH]),
                pageBottomAligned = preferences[READER_PAGE_BOTTOM_ALIGNED] ?: false,
                comicModeEnabled = preferences[COMIC_MODE] ?: false,
                lineGuideEnabled = preferences[booleanPreferencesKey("line_guide_enabled_$bookId")] ?: false,
                lineGuideDimLevel = (preferences[intPreferencesKey("line_guide_dim_$bookId")] ?: 2).coerceIn(0, 4),
                foreignLanguageMode = preferences[booleanPreferencesKey("foreign_language_mode_$bookId")] ?: false,
                autoReadingSpeed = (preferences[floatPreferencesKey("auto_reading_speed_$bookId")] ?: 1f)
                    .coerceIn(0.25f, 12f),
                imageAdjustments = com.huangder.lumibooks.domain.model.ReaderImageAdjustments.decode(
                    preferences[stringPreferencesKey("reader_image_adjustments_$bookId")]
                ),
                rasterHorizontalCropEnabled = preferences[booleanPreferencesKey("raster_horizontal_crop_$bookId")] ?: false,
                rasterManualCropEnabled = preferences[booleanPreferencesKey("raster_manual_crop_enabled_$bookId")] ?: false,
                rasterManualCrop = com.huangder.lumibooks.ui.reader.RasterManualCrop.decode(
                    preferences[stringPreferencesKey("raster_manual_crop_$bookId")]),
                bodyFontWeight = preferences[BODY_FONT_WEIGHT_PRECISE]
                    ?: (preferences[BODY_FONT_WEIGHT] ?: 400).toFloat(),
                eInkModeEnabled = preferences[E_INK_MODE_ENABLED] ?: false,
                twoPageSpreadEnabled = preferences[TWO_PAGE_SPREAD_ENABLED] ?: true,
                pageRenderMode = PageRenderMode.normalizeKey(preferences[PAGE_RENDER_MODE]),
                rasterZoomLocked = preferences[booleanPreferencesKey("raster_zoom_locked_$bookId")] ?: false,
                rasterZoomScale = (preferences[floatPreferencesKey("raster_zoom_scale_$bookId")] ?: 1f)
                    .coerceIn(1f, 5f),
                screenSleepTimeoutSeconds = preferences[SCREEN_SLEEP_TIMEOUT_SECONDS]
                    ?.takeIf { it in SCREEN_SLEEP_TIMEOUT_SECONDS_OPTIONS }
                    ?: DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS,
                readerEdgeTapMode = ReaderEdgeTapMode.fromKey(preferences[READER_EDGE_TAP_MODE]),
                readerTopLeftContent = cornerContent(ReaderPageCorner.TOP_LEFT),
                readerTopRightContent = cornerContent(ReaderPageCorner.TOP_RIGHT),
                readerBottomLeftContent = cornerContent(ReaderPageCorner.BOTTOM_LEFT),
                readerBottomRightContent = cornerContent(ReaderPageCorner.BOTTOM_RIGHT),
                readerCornerMargins = preferences.readerCornerMargins(),
                readerDisplayMode = preferences[stringPreferencesKey("reader_display_mode")] ?: "auto",
                paragraphSpacing = preferences[PARAGRAPH_SPACING] ?: 2f,
                firstLineIndent = preferences[FIRST_LINE_INDENT] ?: 2f,
                chineseMode = preferences[stringPreferencesKey("chinese_mode")] ?: "original",
                selectionMenuItems = selectionItems,
                readerControlSettings = decodeReaderControlSettings(preferences[READER_CONTROL_SETTINGS]),
                longPressSelectionRange = LongPressSelectionRange.fromKey(preferences[LONG_PRESS_SELECTION_RANGE]),
                customHighlightPalettes = decodeHighlightPalettes(preferences),
                activeHighlightPaletteId = preferences[ACTIVE_HIGHLIGHT_PALETTE_ID],
                renderMode = resolvedRenderMode,
                txtEncoding = preferences[stringPreferencesKey("txt_encoding_$bookId")] ?: "auto",
                txtTocRuleId = preferences[stringPreferencesKey("txt_toc_rule_$bookId")] ?: "auto",
                txtEncodingHintShown = preferences[booleanPreferencesKey("txt_encoding_hint_shown_$bookId")]
                    ?: false,
                epubLayoutHintShown = preferences[booleanPreferencesKey("epub_layout_hint_shown_$bookId")]
                    ?: false,
                mobiLayoutHintShown = preferences[booleanPreferencesKey("mobi_layout_hint_shown_$bookId")]
                    ?: false,
                readerFirstOpenHintAcknowledgementCount =
                    preferences.readerFirstOpenHintAcknowledgementCount(),
                readerFirstOpenHintsDisabled = preferences[READER_FIRST_OPEN_HINTS_DISABLED] ?: false,
                optimizeLayout = preferences[optimizeKey] ?: true,
                useEpubCss = preferences[cssKey] ?: false,
                readerWritingMode = ReaderWritingMode.fromKey(
                    preferences[stringPreferencesKey("reader_writing_mode_$bookId")]
                )
            )
        }.distinctUntilChanged()

    val fontSize: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[FONT_SIZE] ?: 16f
    }

    val lineHeight: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[LINE_HEIGHT] ?: 1.5f
    }

    val letterSpacing: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[LETTER_SPACING] ?: 0f
    }

    val textAlignment: Flow<ReaderTextAlignment> = context.dataStore.data.map { preferences ->
        ReaderTextAlignment.fromKey(preferences[TEXT_ALIGNMENT])
    }

    val fontType: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[FONT_TYPE] ?: "system"
    }

    val marginHoriz: Flow<Float> = context.dataStore.data.map { preferences ->
        val fallback = preferences[MARGIN_HORIZ] ?: 38f
        ((preferences[MARGIN_LEFT] ?: fallback) + (preferences[MARGIN_RIGHT] ?: fallback)) / 2f
    }

    val marginVert: Flow<Float> = context.dataStore.data.map { preferences ->
        val fallback = preferences[MARGIN_VERT] ?: 64f
        ((preferences[MARGIN_TOP] ?: fallback) + (preferences[MARGIN_BOTTOM] ?: fallback)) / 2f
    }

    val marginLeft: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[MARGIN_LEFT] ?: preferences[MARGIN_HORIZ] ?: 38f
    }

    val marginRight: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[MARGIN_RIGHT] ?: preferences[MARGIN_HORIZ] ?: 38f
    }

    val marginTop: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[MARGIN_TOP] ?: preferences[MARGIN_VERT] ?: 64f
    }

    val marginBottom: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[MARGIN_BOTTOM] ?: preferences[MARGIN_VERT] ?: 64f
    }

    val readerTheme: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[READER_THEME] ?: "day"
    }

    /** 亮度值 0f~1f，-1f 表示跟随系统 */
    val brightness: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[BRIGHTNESS] ?: -1f
    }

    /** 用户导入的所有自定义字体列表 */
    val customFonts: Flow<List<CustomFontPreset>> = context.dataStore.data.map { preferences ->
        CustomFontPresetCodec.decode(preferences[CUSTOM_FONTS])
    }

    /** 自定义导入字体文件路径（旧版单字体，保留向后兼容） */
    val customFontPath: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[CUSTOM_FONT_PATH]
    }

    val readerBackgroundSelection: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[READER_BACKGROUND_SELECTION] ?: preferences[READER_THEME] ?: "day"
    }

    val readerBackgroundColorSelection: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[READER_BACKGROUND_COLOR_SELECTION]
            ?: preferences.resolveLegacyBackgroundColorSelection(
                preferences[READER_BACKGROUND_SELECTION] ?: ReaderThemeSuites.DAY_ID
            )
    }

    val customReaderBackgrounds: Flow<List<ReaderBackgroundPreset>> =
        context.dataStore.data.map { preferences ->
            ReaderBackgroundPresetCodec.decode(preferences[CUSTOM_READER_BACKGROUNDS])
        }

    /** Named custom palettes. The old flat color list is exposed as one legacy palette. */
    val customHighlightPalettes: Flow<List<HighlightPalette>> = context.dataStore.data.map { preferences ->
        decodeHighlightPalettes(preferences)
    }

    /** Null means the built-in default palette is active. */
    val activeHighlightPaletteId: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[ACTIVE_HIGHLIGHT_PALETTE_ID]
    }

    val selectedHighlightPalette: Flow<HighlightPalette?> = context.dataStore.data.map { preferences ->
        val palettes = decodeHighlightPalettes(preferences)
        if (palettes.isEmpty()) {
            null
        } else {
            val activeId = preferences[ACTIVE_HIGHLIGHT_PALETTE_ID]
            palettes.firstOrNull { it.id == activeId }
                ?: if (activeId == null && palettes.firstOrNull()?.id == "legacy") {
                    palettes.firstOrNull()
                } else if (activeId == "legacy") {
                    palettes.firstOrNull()
                } else {
                    null
                }
        }
    }

    /** Backward-compatible flattened view for callers that only need set colors. */
    val customHighlightColors: Flow<List<String>> = selectedHighlightPalette.map { palette ->
        palette?.normalizedColors?.filterNotNull() ?: emptyList()
    }

    private fun decodeHighlightPalettes(preferences: Preferences): List<HighlightPalette> {
        val decoded = HighlightPaletteCodec.decode(preferences[CUSTOM_HIGHLIGHT_PALETTES])
        if (decoded.isNotEmpty()) return decoded
        val oldRaw = preferences[CUSTOM_HIGHLIGHT_COLORS] ?: return emptyList()
        return runCatching {
            val arr = JSONArray(oldRaw)
            val colors = (0 until arr.length()).map { arr.optString(it).takeIf(String::isNotBlank) }.take(6)
            if (colors.isEmpty()) emptyList()
            else listOf(HighlightPalette(id = "legacy", name = context.getString(R.string.background_custom), colors = colors))
        }.getOrDefault(emptyList())
    }

    /** Selection menu order and visibility; older visibility-only values are read as well. */
    val selectionMenuItems: Flow<SelectionMenuSettings> =
        context.dataStore.data.map { it.selectionMenuSettings() }

    private fun Preferences.selectionMenuSettings(): SelectionMenuSettings =
        decodeSelectionMenuSettings(this[SELECTION_MENU_ITEMS])

    /** Reader top bar, bottom bar and tap-zone customization. */
    val readerControlSettings: Flow<ReaderControlSettings> =
        context.dataStore.data
            .map { decodeReaderControlSettings(it[READER_CONTROL_SETTINGS]) }
            .distinctUntilChanged()

    val longPressSelectionRange: Flow<LongPressSelectionRange> = context.dataStore.data.map { preferences ->
        LongPressSelectionRange.fromKey(preferences[LONG_PRESS_SELECTION_RANGE])
    }

    val readerTtsPosition: Flow<com.huangder.lumibooks.tts.ReaderTtsPosition> = context.dataStore.data.map { preferences ->
        com.huangder.lumibooks.tts.ReaderTtsPosition(
            xFraction = preferences[TTS_READER_X] ?: 0f,
            yFraction = preferences[TTS_READER_Y] ?: 1f,
            dock = com.huangder.lumibooks.tts.ReaderTtsDock.entries.firstOrNull {
                it.name == preferences[TTS_READER_DOCK]
            } ?: com.huangder.lumibooks.tts.ReaderTtsDock.NONE,
            saved = preferences[TTS_READER_X] != null && preferences[TTS_READER_Y] != null
        ).normalized()
    }

    suspend fun saveReaderTtsPosition(position: com.huangder.lumibooks.tts.ReaderTtsPosition) {
        val value = position.normalized()
        context.dataStore.edit { preferences ->
            preferences[TTS_READER_X] = value.xFraction
            preferences[TTS_READER_Y] = value.yFraction
            preferences[TTS_READER_DOCK] = value.dock.name
        }
    }

    val floatingSubtitleSettings: Flow<FloatingSubtitleSettings> = context.dataStore.data.map { preferences ->
        FloatingSubtitleSettings(
            enabled = preferences[TTS_FLOATING_WINDOW] ?: true,
            xFraction = preferences[TTS_FLOATING_X_FRACTION]
                ?: FloatingSubtitleSettings.DEFAULT_X_FRACTION,
            yFraction = preferences[TTS_FLOATING_Y_FRACTION]
                ?: FloatingSubtitleSettings.DEFAULT_Y_FRACTION,
            backgroundColorHex = preferences[TTS_FLOATING_BACKGROUND_COLOR]
                ?: FloatingSubtitleSettings.DEFAULT_BACKGROUND_COLOR,
            backgroundOpacity = preferences[TTS_FLOATING_BACKGROUND_OPACITY]
                ?: FloatingSubtitleSettings.DEFAULT_BACKGROUND_OPACITY,
            cornerRadiusDp = preferences[TTS_FLOATING_CORNER_RADIUS_DP]
                ?: FloatingSubtitleSettings.DEFAULT_CORNER_RADIUS_DP,
            widthDp = preferences[TTS_FLOATING_WIDTH_DP]
                ?: FloatingSubtitleSettings.DEFAULT_WIDTH_DP,
            heightDp = preferences[TTS_FLOATING_HEIGHT_DP]
                ?: FloatingSubtitleSettings.DEFAULT_HEIGHT_DP,
            style = FloatingSubtitleStyle.fromName(preferences[TTS_FLOATING_STYLE]),
            fontSizeSp = preferences[TTS_FLOATING_FONT_SIZE_SP]
                ?: FloatingSubtitleSettings.DEFAULT_FONT_SIZE_SP,
            highlightColorHex = preferences[TTS_FLOATING_HIGHLIGHT_COLOR]
                ?: FloatingSubtitleSettings.DEFAULT_HIGHLIGHT_COLOR,
            showNextLine = preferences[TTS_FLOATING_SHOW_NEXT_LINE] ?: true,
            locked = preferences[TTS_FLOATING_LOCKED] ?: false
        ).normalized()
    }

    /** Backward-compatible view used by older call sites. */
    val ttsFloatingWindow: Flow<Boolean> = floatingSubtitleSettings.map { it.enabled }

    val preferredTtsEngine: Flow<String?> = context.dataStore.data.map { it[PREFERRED_TTS_ENGINE] }
    override val ttsProviderSelection: Flow<TtsProviderSelection> = context.dataStore.data.map { preferences ->
        TtsProviderSelection.resolve(
            storedValue = preferences[TTS_PROVIDER_SELECTION],
            legacyEnginePackage = preferences[PREFERRED_TTS_ENGINE],
            externalTtsConfigured = (preferences[EXTERNAL_TTS_ENABLED] ?: false) &&
                (preferences[EXTERNAL_TTS_CONSENT_VERSION] ?: 0) >= ExternalTtsConfig.CONSENT_VERSION
        )
    }
    val bodyFontWeight: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[BODY_FONT_WEIGHT_PRECISE] ?: (preferences[BODY_FONT_WEIGHT] ?: 400).toFloat()
    }
    val applyToBodyOnly: Flow<Boolean> = context.dataStore.data.map { it[APPLY_TO_BODY_ONLY] ?: false }

    val preserveEpubBackground: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PRESERVE_EPUB_BACKGROUND] ?: true
    }

    val pageImageCrop: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PAGE_IMAGE_CROP] ?: false
    }

    val readerTextColor: Flow<Int?> = context.dataStore.data.map { preferences ->
        preferences[READER_TEXT_COLOR]
    }

    val readerBackgroundImageOpacity: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[READER_BACKGROUND_IMAGE_OPACITY] ?: 1f).coerceIn(0f, 1f)
    }

    val readerBackgroundImageBlurDp: Flow<Float> = context.dataStore.data.map { preferences ->
        (preferences[READER_BACKGROUND_IMAGE_BLUR_DP] ?: 0f).coerceIn(0f, 40f)
    }

    val readerPageAnimationSettings: Flow<ReaderPageAnimationSettings> =
        context.dataStore.data.map { preferences ->
            ReaderPageAnimationSettings(
                slideDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                    ReaderPageAnimationSettings.MODE_SLIDE,
                    preferences[PAGE_TRANSITION_SLIDE_DURATION_MS]
                        ?: ReaderPageAnimationSettings.SLIDE_DEFAULT_MS
                ),
                scrollDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                    ReaderPageAnimationSettings.MODE_SCROLL,
                    preferences[PAGE_TRANSITION_SCROLL_DURATION_MS]
                        ?: ReaderPageAnimationSettings.SCROLL_DEFAULT_MS
                ),
                fadeDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                    ReaderPageAnimationSettings.MODE_FADE,
                    preferences[PAGE_TRANSITION_FADE_DURATION_MS]
                        ?: ReaderPageAnimationSettings.FADE_DEFAULT_MS
                ),
                curlDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                    ReaderPageAnimationSettings.MODE_CURL,
                    preferences[PAGE_TRANSITION_CURL_DURATION_MS]
                        ?: ReaderPageAnimationSettings.CURL_DEFAULT_MS
                ),
                waveDurationMs = ReaderPageAnimationSettings.sanitizeDuration(
                    ReaderPageAnimationSettings.MODE_WAVE,
                    preferences[PAGE_TRANSITION_WAVE_DURATION_MS]
                        ?: ReaderPageAnimationSettings.WAVE_DEFAULT_MS
                )
            )
        }

    val readerThemeSuiteState: Flow<ReaderThemeSuiteState> = context.dataStore.data.map { preferences ->
        val suites = readThemeSuites(preferences)
        ReaderThemeSuiteState(
            suites = suites,
            activeSuiteId = ReaderThemeSuites.resolveActiveId(
                suites,
                preferences[ACTIVE_READER_THEME_SUITE_ID],
                ReaderLayoutTarget.READER_LAYOUT
            ),
            activeBookLayoutSuiteId = ReaderThemeSuites.resolveActiveId(
                suites,
                preferences[ACTIVE_BOOK_LAYOUT_THEME_SUITE_ID],
                ReaderLayoutTarget.BOOK_LAYOUT
            )
        )
    }

    /** PDF 阅读模式："vertical" | "vertical_paging" | "horizontal"，所有 PDF 共用。 */
    val pdfPageMode: Flow<String> = context.dataStore.data.map { preferences ->
        PdfPageMode.normalizeKey(preferences[PDF_PAGE_MODE])
    }

    val showReaderChapterProgress: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SHOW_READER_CHAPTER_PROGRESS] ?: true
    }

    val showReaderPageNumber: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SHOW_READER_PAGE_NUMBER] ?: true
    }

    val showReaderBattery: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SHOW_READER_BATTERY] ?: true
    }

    val catalogProgressScope: Flow<CatalogProgressScope> = context.dataStore.data.map { preferences ->
        CatalogProgressScope.fromKey(preferences[CATALOG_PROGRESS_SCOPE])
    }.distinctUntilChanged()

    suspend fun saveCatalogProgressScope(scope: CatalogProgressScope) {
        context.dataStore.edit { it[CATALOG_PROGRESS_SCOPE] = scope.storageKey }
    }

    val volumeKeyActions: Flow<Pair<ReaderVolumeKeyAction, ReaderVolumeKeyAction>> = context.dataStore.data.map { preferences ->
        val legacyPageTurnEnabled = preferences[VOLUME_KEY_PAGE_TURN] == true
        val upAction = preferences[VOLUME_KEY_UP_ACTION]?.let(ReaderVolumeKeyAction::fromStorage)
            ?: if (legacyPageTurnEnabled) ReaderVolumeKeyAction.PREVIOUS_PAGE else ReaderVolumeKeyAction.SYSTEM_VOLUME
        val downAction = preferences[VOLUME_KEY_DOWN_ACTION]?.let(ReaderVolumeKeyAction::fromStorage)
            ?: if (legacyPageTurnEnabled) ReaderVolumeKeyAction.NEXT_PAGE else ReaderVolumeKeyAction.SYSTEM_VOLUME
        upAction to downAction
    }

    val bookmarkRemarkPromptEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[BOOKMARK_REMARK_PROMPT_ENABLED] ?: true
    }

    val readerPunctuationWidth: Flow<ReaderPunctuationWidth> = context.dataStore.data.map { preferences ->
        ReaderPunctuationWidth.fromKey(preferences[READER_PUNCTUATION_WIDTH])
    }.distinctUntilChanged()

    val showReaderStatusBar: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SHOW_READER_STATUS_BAR] ?: false
    }.distinctUntilChanged()

    suspend fun saveReaderPunctuationWidth(width: ReaderPunctuationWidth) {
        context.dataStore.edit { it[READER_PUNCTUATION_WIDTH] = width.key }
    }

    suspend fun saveShowReaderStatusBar(show: Boolean) {
        context.dataStore.edit { it[SHOW_READER_STATUS_BAR] = show }
    }

    val bionicReadingEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[BIONIC_READING_ENABLED] ?: false
    }

    /** 翻页模式下整页正文是否对齐到同一条下边线（会微调行距）。 */
    val pageBottomAligned: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[READER_PAGE_BOTTOM_ALIGNED] ?: false
    }

    /** 漫画模式：图片按屏宽等比缩放、整页无缝上下拼接滚动 */
    val comicMode: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[COMIC_MODE] ?: false
    }

    val screenSleepTimeoutSeconds: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[SCREEN_SLEEP_TIMEOUT_SECONDS]
            ?.takeIf { it in SCREEN_SLEEP_TIMEOUT_SECONDS_OPTIONS }
            ?: DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS
    }

    val readerEdgeTapMode: Flow<ReaderEdgeTapMode> = context.dataStore.data.map { preferences ->
        ReaderEdgeTapMode.fromKey(preferences[READER_EDGE_TAP_MODE])
    }

    fun readerCornerContent(corner: ReaderPageCorner): Flow<ReaderCornerContent> =
        context.dataStore.data.map { preferences ->
            val stored = preferences[readerCornerKey(corner)]
            if (stored == null) defaultReaderCornerContent(corner)
            else ReaderCornerContent.fromKey(stored)
        }


    override val ttsPauseDuration: Flow<TtsPauseDuration> = context.dataStore.data.map { preferences ->
        TtsPauseDuration.fromStoredValue(preferences[TTS_PAUSE_DURATION])
    }.distinctUntilChanged()

    override val ttsProsodySettings: Flow<TtsProsodySettings> = context.dataStore.data.map { preferences ->
        TtsProsodySettings(
            speechRate = preferences[TTS_SPEECH_RATE] ?: 1f,
            speechRateMode = TtsProsodyMode.resolve(
                storedMode = preferences[TTS_SPEECH_RATE_MODE],
                hasLegacyValue = preferences[TTS_SPEECH_RATE] != null
            ),
            pitch = preferences[TTS_PITCH] ?: 1f,
            pitchMode = TtsProsodyMode.resolve(
                storedMode = preferences[TTS_PITCH_MODE],
                hasLegacyValue = preferences[TTS_PITCH] != null
            )
        ).normalized()
    }

    // 统计设置
    val dailyGoal: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[DAILY_GOAL] ?: 30
    }

    // 应用设置
    val appIconStyle: Flow<String> = context.dataStore.data.map { preferences ->
        AppIconStyle.normalize(
            preferences[APP_ICON_STYLE],
            preferences[LUMI_EASTER_EGG_UNLOCKED] ?: false
        )
    }

    val showBottomBarLabels: Flow<Boolean> = context.dataStore.data.map {
        it[SHOW_BOTTOM_BAR_LABELS] ?: DEFAULT_SHOW_BOTTOM_BAR_LABELS
    }
    val animateBottomBarIcons: Flow<Boolean> = context.dataStore.data.map {
        it[ANIMATE_BOTTOM_BAR_ICONS] ?: DEFAULT_ANIMATE_BOTTOM_BAR_ICONS
    }.distinctUntilChanged()

    val appUiIconStyle: Flow<String> = context.dataStore.data.map { preferences ->
        AppUiIconStyle.normalize(preferences[APP_UI_ICON_STYLE])
    }

    val lumiEasterEggUnlocked: Flow<Boolean> = context.dataStore.data.map {
        it[LUMI_EASTER_EGG_UNLOCKED] ?: false
    }.distinctUntilChanged()

    val appTheme: Flow<String> = context.dataStore.data.map { preferences ->
        LumiEasterEgg.normalizeTheme(preferences[APP_THEME], preferences[LUMI_EASTER_EGG_UNLOCKED] == true)
    }

    val startupScreen: Flow<String> = context.dataStore.data.map { preferences ->
        normalizeStartupScreen(preferences[STARTUP_SCREEN])
    }

    internal val startupNavigationSnapshot = context.dataStore.data.map { preferences ->
        StartupNavigationSnapshot(
            screen = normalizeStartupScreen(preferences[STARTUP_SCREEN]),
            bookshelfLayoutMode = com.huangder.lumibooks.domain.model.BookshelfLayout.normalize(
                preferences[BOOKSHELF_LAYOUT_MODE] ?: 2
            )
        )
    }

    val appAccentColor: Flow<String> = context.dataStore.data.map { preferences ->
        normalizeAppAccentHex(preferences[APP_ACCENT_COLOR])
    }

    val appFontSize: Flow<AppFontSize> = context.dataStore.data.map { preferences ->
        AppFontSize.fromStoredValue(preferences[APP_FONT_SIZE])
    }.distinctUntilChanged()

    val globalFontMode: Flow<String> = context.dataStore.data.map { preferences ->
        when (preferences[GLOBAL_FONT_MODE]) {
            "default" -> "default"
            else -> "system"
        }
    }

    val reduceTransparencyEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[REDUCE_TRANSPARENCY_ENABLED] ?: false
    }.distinctUntilChanged()

    val liquidGlassSamplingQuality: Flow<LiquidGlassSamplingQuality> = context.dataStore.data.map { preferences ->
        LiquidGlassSamplingQuality.fromStoredValue(preferences[LIQUID_GLASS_SAMPLING_QUALITY])
    }.distinctUntilChanged()

    val liquidGlassStyle: Flow<LiquidGlassStyle> = context.dataStore.data.map { preferences ->
        LiquidGlassStyle.fromStoredValue(preferences[LIQUID_GLASS_STYLE])
    }.distinctUntilChanged()

    val liquidGlassTransparency: Flow<Float> = context.dataStore.data.map { preferences ->
        preferences[LIQUID_GLASS_TRANSPARENCY] ?: 0.55f
    }

    val liquidGlassHdrHighlightEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[LIQUID_GLASS_HDR_HIGHLIGHT_ENABLED] ?: deviceSupportsHdr
    }

    val cardOutlinesEnabled: Flow<Boolean> = observeCardOutlinesEnabled(context)

    val darkMode: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[DARK_MODE] ?: "system"
    }

    val entranceAnimationsEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[ENTRANCE_ANIMATIONS_ENABLED] ?: true
    }

    /** Full motion policy. The legacy entrance flag remains the migration fallback. */
    val motionPreference: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[MOTION_PREFERENCE]
            ?.takeIf { it == "standard" || it == "fast" || it == "reduced" }
            ?: if (preferences[ENTRANCE_ANIMATIONS_ENABLED] == false) "reduced" else "standard"
    }

    /** Menu style is independent of the global reduced-motion preference. */
    val menuAnimationStyle: Flow<String> = context.dataStore.data.map { preferences ->
        MenuAnimationStyle.normalize(preferences[MENU_ANIMATION_STYLE])
    }.distinctUntilChanged()

    /** Opening transition for books. Defaults to the cover-to-window hero motion. */
    val bookOpenTransition: Flow<String> = context.dataStore.data.map { preferences ->
        BookOpenTransition.normalize(preferences[BOOK_OPEN_TRANSITION])
    }

    val eInkModeEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[E_INK_MODE_ENABLED] ?: false
    }

    val coverReadingProgressEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[COVER_READING_PROGRESS_ENABLED] ?: false
    }.distinctUntilChanged()

    val spaceHomeEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SPACE_HOME_ENABLED] ?: true
    }

    suspend fun saveSpaceHomeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SPACE_HOME_ENABLED] = enabled
        }
    }

    val spaceHapticsEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SPACE_HAPTICS_ENABLED] ?: true
    }

    suspend fun saveSpaceHapticsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SPACE_HAPTICS_ENABLED] = enabled
        }
    }

    suspend fun saveCoverReadingProgressEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[COVER_READING_PROGRESS_ENABLED] = enabled
        }
    }

    val twoPageSpreadEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[TWO_PAGE_SPREAD_ENABLED] ?: true
    }

    /** 栅格页面解码清晰度档位（正常 / 高清 / 原图）。 */
    val pageRenderMode: Flow<String> = context.dataStore.data.map { preferences ->
        PageRenderMode.normalizeKey(preferences[PAGE_RENDER_MODE])
    }

    val bookshelfLayoutMode: Flow<Int> = context.dataStore.data.map { preferences ->
        com.huangder.lumibooks.domain.model.BookshelfLayout.normalize(preferences[BOOKSHELF_LAYOUT_MODE] ?: 2)
    }

    /** Spine shelf: show the cover strip as is instead of blurred. */
    val spineSharpCovers: Flow<Boolean> = context.dataStore.data.map { it[SPINE_SHARP_COVERS] ?: false }

    suspend fun saveSpineSharpCovers(sharp: Boolean) {
        context.dataStore.edit { it[SPINE_SHARP_COVERS] = sharp }
    }

    /**
     * Layout mode for the import-book picker. Falls back to the bookshelf mode on
     * first use so the two stay consistent, then remembers the picker's own choice.
     */
    val importBooksLayoutMode: Flow<Int> = context.dataStore.data.map { preferences ->
        com.huangder.lumibooks.domain.model.BookshelfLayout.conventional(preferences[IMPORT_BOOKS_LAYOUT_MODE]
            ?: preferences[BOOKSHELF_LAYOUT_MODE]
            ?: 2)
    }

    /**
     * Layout mode for the authorized folder books page. Unlike the import picker it starts as a
     * plain list so the page opens as file-manager style rows until the user switches to a grid.
     */
    val folderBooksLayoutMode: Flow<Int> = context.dataStore.data.map { preferences ->
        (preferences[FOLDER_BOOKS_LAYOUT_MODE] ?: 1).coerceIn(1, 3)
    }

    /** Folder books page sorting field and direction; defaults keep the plain name order. */
    val folderBooksSortMode: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[FOLDER_BOOKS_SORT_MODE] ?: "NAME"
    }

    val folderBooksSortAscending: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[FOLDER_BOOKS_SORT_ASCENDING] ?: true
    }

    val predictiveBackEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[PREDICTIVE_BACK_ENABLED] ?: true
    }

    /** Read the sort, manual item order, and row placement from one preference snapshot. */
    internal val bookshelfSort: Flow<BookshelfSortPreferences> = context.dataStore.data.map { preferences ->
        val mode = preferences[BOOKSHELF_SORT_MODE] ?: "DATE_ADDED"
        val order = preferences[BOOKSHELF_CUSTOM_ORDER].orEmpty().lineSequence().filter { it.isNotEmpty() }.toList()
        val rows = runCatching { JSONObject(preferences[SPINE_ITEM_ROWS] ?: "{}") }
            .getOrElse { JSONObject() }
        val rowsByScene = buildMap {
            for (scene in rows.keys()) {
                val starts = rows.optJSONObject(scene) ?: continue
                put(scene, buildMap {
                    for (id in starts.keys()) {
                        val row = starts.optInt(id, -1)
                        if (row >= 0) put(id, row)
                    }
                })
            }
        }
        val stacked = runCatching { JSONObject(preferences[SPINE_ITEM_STACKED] ?: "{}") }
            .getOrElse { JSONObject() }
        val stackedByScene = buildMap {
            for (scene in stacked.keys()) {
                val ids = stacked.optJSONArray(scene) ?: continue
                put(scene, buildSet { for (i in 0 until ids.length()) ids.optString(i).takeIf { it.isNotEmpty() }?.let(::add) })
            }
        }
        BookshelfSortPreferences(mode, order, rowsByScene, stackedByScene)
    }.distinctUntilChanged()

    /** Last bookshelf filter and folder; local to this device, never synced. */
    internal val bookshelfLocation: Flow<BookshelfLocation> = context.dataStore.data.map { preferences ->
        BookshelfLocation(
            filter = preferences[BOOKSHELF_LAST_FILTER] ?: "all",
            folderId = preferences[BOOKSHELF_LAST_FOLDER_ID]?.takeIf { it.isNotEmpty() }
        )
    }.distinctUntilChanged()

    suspend fun saveBookshelfFilter(filter: String) {
        context.dataStore.edit { it[BOOKSHELF_LAST_FILTER] = filter }
    }

    suspend fun saveBookshelfFolder(folderId: String?) {
        context.dataStore.edit { preferences ->
            if (folderId.isNullOrEmpty()) preferences.remove(BOOKSHELF_LAST_FOLDER_ID)
            else preferences[BOOKSHELF_LAST_FOLDER_ID] = folderId
        }
    }

    /** Spine placement chosen per book ("upright", "leaning", "flat"); absent means automatic. */
    val spineItemPoses: Flow<Map<String, String>> = context.dataStore.data.map { preferences ->
        val json = runCatching { JSONObject(preferences[SPINE_ITEM_POSES] ?: "{}") }.getOrElse { JSONObject() }
        buildMap { for (id in json.keys()) json.optString(id).takeIf { it.isNotEmpty() }?.let { put(id, it) } }
    }.distinctUntilChanged()

    suspend fun saveSpineItemPose(itemId: String, pose: String?) {
        context.dataStore.edit { preferences ->
            val json = runCatching { JSONObject(preferences[SPINE_ITEM_POSES] ?: "{}") }.getOrElse { JSONObject() }
            if (pose == null) json.remove(itemId) else json.put(itemId, pose)
            preferences[SPINE_ITEM_POSES] = json.toString()
        }
    }

    /** Tile size chosen per book or folder id ("small", "medium", "wide"); absent means automatic. */
    val bookshelfTileSizes: Flow<Map<String, String>> = context.dataStore.data.map { preferences ->
        val json = runCatching { JSONObject(preferences[BOOKSHELF_TILE_SIZES] ?: "{}") }.getOrElse { JSONObject() }
        buildMap { for (id in json.keys()) json.optString(id).takeIf { it.isNotEmpty() }?.let { put(id, it) } }
    }.distinctUntilChanged()

    /** Sets or clears ([size] null) the tile size of each id in one write. */
    suspend fun saveBookshelfTileSizes(sizes: Map<String, String?>) {
        if (sizes.isEmpty()) return
        context.dataStore.edit { preferences ->
            val json = runCatching { JSONObject(preferences[BOOKSHELF_TILE_SIZES] ?: "{}") }.getOrElse { JSONObject() }
            sizes.forEach { (id, size) -> if (size == null) json.remove(id) else json.put(id, size) }
            preferences[BOOKSHELF_TILE_SIZES] = json.toString()
        }
    }

    /** Tiles occasionally flip to show an excerpt or progress on their back. */
    val bookshelfLiveTiles: Flow<Boolean> = context.dataStore.data.map { it[BOOKSHELF_LIVE_TILES] ?: true }
        .distinctUntilChanged()

    suspend fun saveBookshelfLiveTiles(enabled: Boolean) {
        context.dataStore.edit { it[BOOKSHELF_LIVE_TILES] = enabled }
    }

    /** Tile colour: a named start-screen accent, or "cover" for each cover's own tone. */
    val bookshelfTileColor: Flow<String> = context.dataStore.data.map { it[BOOKSHELF_TILE_COLOR] ?: "blur" }
        .distinctUntilChanged()

    suspend fun saveBookshelfTileColor(color: String) {
        context.dataStore.edit { it[BOOKSHELF_TILE_COLOR] = color }
    }

    /** Single DataStore read used to refresh the non-blocking Activity launch snapshot. */
    val launchThemeSnapshot: Flow<LaunchThemeSnapshot> = context.dataStore.data.map { preferences ->
        LaunchThemeSnapshot(
            iconStyle = AppIconStyle.normalize(
                preferences[APP_ICON_STYLE],
                preferences[LUMI_EASTER_EGG_UNLOCKED] ?: false
            ),
            easterEggUnlocked = preferences[LUMI_EASTER_EGG_UNLOCKED] ?: false,
            appTheme = LumiEasterEgg.normalizeTheme(preferences[APP_THEME], preferences[LUMI_EASTER_EGG_UNLOCKED] == true),
            appAccentColor = normalizeAppAccentHex(preferences[APP_ACCENT_COLOR]),
            appFontSize = AppFontSize.fromStoredValue(preferences[APP_FONT_SIZE]),
            globalFontMode = if (preferences[GLOBAL_FONT_MODE] == "default") "default" else "system",
            reduceTransparencyEnabled = preferences[REDUCE_TRANSPARENCY_ENABLED] ?: false,
            liquidGlassSamplingQuality = LiquidGlassSamplingQuality.fromStoredValue(preferences[LIQUID_GLASS_SAMPLING_QUALITY]),
            liquidGlassStyle = LiquidGlassStyle.fromStoredValue(preferences[LIQUID_GLASS_STYLE]),
            liquidGlassTransparency = preferences[LIQUID_GLASS_TRANSPARENCY] ?: 0.55f,
            liquidGlassHdrHighlightEnabled =
                preferences[LIQUID_GLASS_HDR_HIGHLIGHT_ENABLED] ?: deviceSupportsHdr,
            cardOutlinesEnabled = preferences[CARD_OUTLINES_ENABLED] ?: false,
            darkMode = preferences[DARK_MODE] ?: "system",
            menuAnimationStyle = MenuAnimationStyle.normalize(preferences[MENU_ANIMATION_STYLE]),
            motionPreference = preferences[MOTION_PREFERENCE]
                ?.takeIf { it == "standard" || it == "fast" || it == "reduced" }
                ?: if (preferences[ENTRANCE_ANIMATIONS_ENABLED] == false) "reduced" else "standard",
            eInkModeEnabled = preferences[E_INK_MODE_ENABLED] ?: false,
            predictiveBackEnabled = preferences[PREDICTIVE_BACK_ENABLED] ?: true
        )
    }.distinctUntilChanged()

    val splashEnabled: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[SPLASH_ENABLED] ?: true
    }

    val lastReadBook: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[LAST_READ_BOOK]
    }

    // Read routing fields from one DataStore revision, not independently combined flows.
    val welcomeLaunchSnapshot: Flow<WelcomeLaunchSnapshot> = context.dataStore.data.map { preferences ->
        WelcomeLaunchSnapshot(
            completedInstallTime = preferences[COMPLETED_WELCOME_INSTALL_TIME] ?: 0L,
            splashEnabled = preferences[SPLASH_ENABLED] ?: true,
            hasCompletedLanguageSetup = preferences[HAS_COMPLETED_WELCOME_LANGUAGE_SETUP] ?: false
        )
    }

    val hasSeenWelcome: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAS_SEEN_WELCOME] ?: false
    }

    val completedWelcomeInstallTime: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[COMPLETED_WELCOME_INSTALL_TIME] ?: 0L
    }

    /**
     * The language and e-ink setup was introduced after the original welcome flow.
     * Keep its completion state independent from the per-version welcome marker so
     * existing users see it once after updating, while future updates skip it.
     */
    val hasCompletedWelcomeLanguageSetup: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAS_COMPLETED_WELCOME_LANGUAGE_SETUP] ?: false
    }

    val mineruMode: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[MINERU_MODE] ?: "disabled"
    }

    val mineruConsentVersion: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[MINERU_CONSENT_VERSION] ?: 0
    }

    val mineruConsentAcceptedAt: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[MINERU_CONSENT_ACCEPTED_AT] ?: 0L
    }

    // 外部 TTS 听书设置
    val translationSettings: Flow<com.huangder.lumibooks.translation.TranslationSettings> = context.dataStore.data
        .map { com.huangder.lumibooks.translation.TranslationSettings.fromJson(it[AI_TRANSLATION_SETTINGS]) }
        .distinctUntilChanged()

    suspend fun saveTranslationSettings(settings: com.huangder.lumibooks.translation.TranslationSettings) {
        context.dataStore.edit { it[AI_TRANSLATION_SETTINGS] = settings.toJson() }
    }

    override val externalTtsSettings: Flow<ExternalTtsSettings> = context.dataStore.data.map { preferences ->
        ExternalTtsSettings(
            enabled = preferences[EXTERNAL_TTS_ENABLED] ?: false,
            protocol = ExternalTtsProtocol.fromKey(preferences[EXTERNAL_TTS_PROTOCOL]),
            baseUrl = preferences[EXTERNAL_TTS_BASE_URL] ?: "",
            model = preferences[EXTERNAL_TTS_MODEL] ?: "",
            voice = preferences[EXTERNAL_TTS_VOICE] ?: "",
            styleInstructions = preferences[EXTERNAL_TTS_STYLE] ?: "",
            allowHttp = preferences[EXTERNAL_TTS_ALLOW_HTTP] ?: false,
            consentVersion = preferences[EXTERNAL_TTS_CONSENT_VERSION] ?: 0,
            consentAcceptedAt = preferences[EXTERNAL_TTS_CONSENT_ACCEPTED_AT] ?: 0L
        )
    }

    val externalTtsCacheLimitMb: Flow<Int> = context.dataStore.data.map { preferences ->
        (preferences[EXTERNAL_TTS_CACHE_LIMIT_MB] ?: ExternalTtsConfig.DEFAULT_AUDIO_CACHE_LIMIT_MB)
            .coerceIn(
                ExternalTtsConfig.MIN_AUDIO_CACHE_LIMIT_MB,
                ExternalTtsConfig.MAX_AUDIO_CACHE_LIMIT_MB
            )
    }

    // WebDAV 同步设置
    val webdavConfig: Flow<WebdavConfig> = context.dataStore.data.map { preferences ->
        WebdavConfig(
            enabled = preferences[WEBDAV_ENABLED] ?: false,
            serverUrl = preferences[WEBDAV_SERVER_URL] ?: "",
            username = preferences[WEBDAV_USERNAME] ?: "",
            syncPath = preferences[WEBDAV_SYNC_PATH] ?: "LumiBooks",
            lastSyncTime = preferences[WEBDAV_LAST_SYNC_TIME] ?: 0L,
            syncMode = preferences[WEBDAV_SYNC_MODE] ?: "auto",
            syncBookFiles = preferences[WEBDAV_SYNC_BOOK_FILES] ?: true,
            syncBookCovers = preferences[WEBDAV_SYNC_BOOK_COVERS] ?: true,
            syncProfileAndSettings = preferences[WEBDAV_SYNC_PROFILE_SETTINGS] ?: true,
            syncLibraryOrganization = preferences[WEBDAV_SYNC_LIBRARY_ORGANIZATION] ?: true,
            syncReadingData = preferences[WEBDAV_SYNC_READING_DATA]
                ?: ((preferences[WEBDAV_SYNC_READING_RECORDS] ?: true) ||
                    (preferences[WEBDAV_SYNC_BOOKMARKS] ?: true) ||
                    (preferences[WEBDAV_SYNC_NOTES] ?: true)),
            syncReadingProgressOnly = preferences[WEBDAV_SYNC_READING_PROGRESS_ONLY] ?: false
        )
    }

    val webdavSyncedBookIds: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        val raw = preferences[WEBDAV_SYNCED_BOOK_IDS] ?: ""
        if (raw.isBlank()) emptySet()
        else raw.split(",").toSet()
    }

    override fun externalTtsResumePosition(bookId: String): Flow<ExternalTtsResumePosition?> =
        context.dataStore.data.map { preferences ->
            val raw = preferences[externalTtsResumeKey(bookId)] ?: return@map null
            parseResumePosition(raw, bookId)
        }

    override fun ttsListeningPosition(bookId: String): Flow<TtsListeningPosition?> =
        context.dataStore.data.map { preferences ->
            preferences[ttsListeningPositionKey(bookId)]?.let { TtsListeningPosition.decode(bookId, it) }
        }

    override val ttsStartChoice: Flow<TtsStartChoice?> = context.dataStore.data.map {
        TtsStartChoice.fromStoredValue(it[TTS_START_CHOICE])
    }

    val listeningPageSettings: Flow<ListeningPageSettings> = context.dataStore.data.map {
        ListeningPageSettings(
            ListeningDisplayStyle.fromStoredValue(it[TTS_PAGE_DEFAULT_STYLE]),
            SubtitleSeekGesture.fromStoredValue(it[TTS_SUBTITLE_SEEK_GESTURE])
        )
    }.distinctUntilChanged()

    suspend fun saveListeningDisplayStyle(style: ListeningDisplayStyle) {
        context.dataStore.edit { it[TTS_PAGE_DEFAULT_STYLE] = style.storedValue }
    }

    suspend fun saveSubtitleSeekGesture(gesture: SubtitleSeekGesture) {
        context.dataStore.edit { it[TTS_SUBTITLE_SEEK_GESTURE] = gesture.storedValue }
    }

    val ttsAllowConcurrentPlayback: Flow<Boolean> = context.dataStore.data.map {
        it[TTS_ALLOW_CONCURRENT_PLAYBACK] ?: false
    }

    suspend fun saveTtsAllowConcurrentPlayback(allow: Boolean) {
        context.dataStore.edit { it[TTS_ALLOW_CONCURRENT_PLAYBACK] = allow }
    }

    internal val ttsReaderHighlightStyle: Flow<TtsHighlightStyle> = context.dataStore.data.map { preferences ->
        TtsHighlightStyle.decode(preferences[TTS_READER_HIGHLIGHT_STYLE])
    }

    internal suspend fun saveTtsReaderHighlightStyle(style: TtsHighlightStyle) {
        context.dataStore.edit { it[TTS_READER_HIGHLIGHT_STYLE] = style.stored }
    }

    val ttsContinueOnReaderExit: Flow<Boolean?> = context.dataStore.data.map { it[TTS_CONTINUE_ON_READER_EXIT] }

    suspend fun saveTtsContinueOnReaderExit(keepListening: Boolean?) {
        context.dataStore.edit { preferences ->
            if (keepListening == null) preferences.remove(TTS_CONTINUE_ON_READER_EXIT)
            else preferences[TTS_CONTINUE_ON_READER_EXIT] = keepListening
        }
    }

    override suspend fun saveTtsStartChoice(choice: TtsStartChoice?) {
        context.dataStore.edit { preferences ->
            if (choice == null) preferences.remove(TTS_START_CHOICE)
            else preferences[TTS_START_CHOICE] = choice.storedValue
        }
    }

    val ttsReaderResumeChoice: Flow<TtsReaderResumeChoice?> = context.dataStore.data.onStart {
        // Reset choices remembered by the old opening dialog once, before any reader
        // sees them. Choices made in settings after this upgrade continue to persist.
        context.dataStore.edit { preferences ->
            if (preferences[TTS_READER_RESUME_HINT_MIGRATED] != true) {
                preferences.remove(TTS_READER_RESUME_CHOICE)
                preferences[TTS_READER_RESUME_HINT_MIGRATED] = true
            }
        }
    }.map {
        TtsReaderResumeChoice.fromStoredValue(it[TTS_READER_RESUME_CHOICE])
    }

    suspend fun saveTtsReaderResumeChoice(choice: TtsReaderResumeChoice?) {
        context.dataStore.edit { preferences ->
            preferences[TTS_READER_RESUME_HINT_MIGRATED] = true
            if (choice == null) preferences.remove(TTS_READER_RESUME_CHOICE)
            else preferences[TTS_READER_RESUME_CHOICE] = choice.storedValue
        }
    }

    override suspend fun saveTtsListeningPosition(position: TtsListeningPosition) {
        context.dataStore.edit { preferences ->
            preferences[ttsListeningPositionKey(position.bookId)] = position.encode()
        }
    }

    private fun ttsListeningPositionKey(bookId: String) =
        stringPreferencesKey("tts_listening_position_$bookId")

    private val resumableTtsBookKey = stringPreferencesKey("local_resumable_tts_book")

    override val resumableTtsBookId: Flow<String?> = context.dataStore.data.map { it[resumableTtsBookKey] }

    override suspend fun saveResumableTtsSession(position: TtsListeningPosition?) {
        context.dataStore.edit { preferences ->
            if (position == null) {
                preferences.remove(resumableTtsBookKey)
            } else {
                preferences[ttsListeningPositionKey(position.bookId)] = position.encode()
                preferences[resumableTtsBookKey] = position.bookId
            }
        }
    }

    fun bookPositionSource(bookId: String): Flow<BookPositionSource?> = context.dataStore.data.map {
        BookPositionUse.decode(it[bookPositionUseKey(bookId)])?.source
    }

    override suspend fun saveBookPositionUse(bookId: String, use: BookPositionUse) {
        context.dataStore.edit { preferences ->
            val key = bookPositionUseKey(bookId)
            if (use.canReplace(BookPositionUse.decode(preferences[key]))) preferences[key] = use.encode()
        }
    }

    private fun bookPositionUseKey(bookId: String) = stringPreferencesKey("local_book_position_use_$bookId")

    // 应用语言
    val appLanguage: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[APP_LANGUAGE] ?: "system"
    }

    // 个人信息
    val avatarUri: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[AVATAR_URI]
    }

    internal val externalImportDestinationKey: Flow<String?> = context.dataStore.data
        .map { it[EXTERNAL_IMPORT_DESTINATION] }
        .distinctUntilChanged()

    internal suspend fun saveExternalImportDestination(destination: ExternalImportDestination?) {
        context.dataStore.edit { preferences ->
            when (destination) {
                null -> preferences.remove(EXTERNAL_IMPORT_DESTINATION)
                is ExternalImportDestination.Folder -> {
                    val trees = preferences[AUTHORIZED_BOOK_DIRECTORIES].orEmpty().lineSequence()
                    if (destination.treeUri in trees) preferences[EXTERNAL_IMPORT_DESTINATION] = destination.key
                }
                ExternalImportDestination.CopyIntoApp ->
                    preferences[EXTERNAL_IMPORT_DESTINATION] = ExternalImportDestination.CopyIntoApp.key
            }
        }
    }

    val authorizedBookDirectories: Flow<List<String>> = context.dataStore.data.map { preferences ->
        preferences[AUTHORIZED_BOOK_DIRECTORIES]
            .orEmpty()
            .lineSequence()
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .toList()
    }

    val nickname: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[NICKNAME] ?: context.getString(R.string.default_nickname)
    }

    // 保存方法
    suspend fun saveBookshelfLayoutMode(mode: Int) {
        context.dataStore.edit { preferences ->
            preferences[BOOKSHELF_LAYOUT_MODE] = com.huangder.lumibooks.domain.model.BookshelfLayout.normalize(mode)
        }
    }

    suspend fun saveImportBooksLayoutMode(mode: Int) {
        context.dataStore.edit { preferences ->
            preferences[IMPORT_BOOKS_LAYOUT_MODE] = mode.coerceIn(1, 3)
        }
    }

    suspend fun saveFolderBooksLayoutMode(mode: Int) {
        context.dataStore.edit { preferences ->
            preferences[FOLDER_BOOKS_LAYOUT_MODE] = mode.coerceIn(1, 3)
        }
    }

    suspend fun saveFolderBooksSortMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[FOLDER_BOOKS_SORT_MODE] = mode
        }
    }

    suspend fun saveFolderBooksSortAscending(ascending: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[FOLDER_BOOKS_SORT_ASCENDING] = ascending
        }
    }

    suspend fun saveFontSize(fontSize: Float) {
        context.dataStore.edit { preferences ->
            preferences[FONT_SIZE] = fontSize
            preferences.updateActiveReaderThemeSuite { copy(fontSize = fontSize) }
        }
    }

    suspend fun saveLineHeight(lineHeight: Float) {
        context.dataStore.edit { preferences ->
            preferences[LINE_HEIGHT] = lineHeight
            preferences.updateActiveReaderThemeSuite { copy(lineHeight = lineHeight) }
        }
    }

    suspend fun saveLetterSpacing(letterSpacing: Float) {
        context.dataStore.edit { preferences ->
            preferences[LETTER_SPACING] = letterSpacing
            preferences.updateActiveReaderThemeSuite { copy(letterSpacing = letterSpacing) }
        }
    }

    suspend fun saveBookshelfSortMode(mode: String) {
        context.dataStore.edit { preferences -> preferences[BOOKSHELF_SORT_MODE] = mode }
    }

    suspend fun saveBookshelfCustomOrderAndSort(
        order: List<String>,
        mode: String,
        spineRowsByScene: Map<String, Map<String, Int>>,
        spineStackedByScene: Map<String, Set<String>>? = null
    ) {
        context.dataStore.edit { preferences ->
            preferences[BOOKSHELF_CUSTOM_ORDER] = order.joinToString("\n")
            preferences[BOOKSHELF_SORT_MODE] = mode
            preferences[SPINE_ITEM_ROWS] = JSONObject(spineRowsByScene).toString()
            if (spineStackedByScene != null) {
                preferences[SPINE_ITEM_STACKED] = JSONObject().apply {
                    spineStackedByScene.forEach { (scene, ids) ->
                        if (ids.isNotEmpty()) put(scene, org.json.JSONArray(ids.sorted()))
                    }
                }.toString()
            }
        }
    }

    val portablePreferenceChanges: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences.asMap()
            .filterKeys { isPortablePreferenceKey(it.name) }
            .entries
            .sortedBy { it.key.name }
            .fold(1) { hash, (key, value) -> 31 * hash + key.name.hashCode() + value.hashCode() }
    }.distinctUntilChanged()

    suspend fun saveTextAlignment(alignment: ReaderTextAlignment) {
        context.dataStore.edit { preferences ->
            preferences[TEXT_ALIGNMENT] = alignment.key
            preferences.updateActiveReaderThemeSuite { copy(textAlignment = alignment) }
        }
    }

    suspend fun saveFontType(fontType: String) {
        context.dataStore.edit { preferences ->
            preferences[FONT_TYPE] = fontType
            preferences.updateActiveReaderThemeSuite { copy(fontType = fontType) }
        }
    }

    /** 已下载远程字体的版本号（key -> version，JSON 存储，沿用 CustomFontPresetCodec 先例）。 */
    val remoteFontVersions: Flow<Map<String, Int>> = context.dataStore.data.map { preferences ->
        preferences[REMOTE_FONT_VERSIONS]?.let { raw ->
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().asSequence().associateWith { obj.optInt(it, 0) }
            }.getOrDefault(emptyMap())
        } ?: emptyMap()
    }

    suspend fun saveRemoteFontVersion(key: String, version: Int) {
        context.dataStore.edit { preferences ->
            val obj = runCatching { JSONObject(preferences[REMOTE_FONT_VERSIONS] ?: "{}") }
                .getOrDefault(JSONObject())
            obj.put(key, version)
            preferences[REMOTE_FONT_VERSIONS] = obj.toString()
        }
    }

    suspend fun saveMarginHoriz(marginHoriz: Float) {
        context.dataStore.edit { preferences ->
            preferences[MARGIN_HORIZ] = marginHoriz
            preferences[MARGIN_LEFT] = marginHoriz
            preferences[MARGIN_RIGHT] = marginHoriz
            preferences.updateActiveReaderThemeSuite {
                copy(marginLeft = marginHoriz, marginRight = marginHoriz)
            }
        }
    }

    suspend fun saveMarginVert(marginVert: Float) {
        context.dataStore.edit { preferences ->
            preferences[MARGIN_VERT] = marginVert
            preferences[MARGIN_TOP] = marginVert
            preferences[MARGIN_BOTTOM] = marginVert
            preferences.updateActiveReaderThemeSuite {
                copy(marginTop = marginVert, marginBottom = marginVert)
            }
        }
    }

    suspend fun saveMarginLeft(marginLeft: Float) {
        context.dataStore.edit { preferences ->
            preferences[MARGIN_LEFT] = marginLeft
            val right = preferences[MARGIN_RIGHT] ?: preferences[MARGIN_HORIZ] ?: 38f
            preferences[MARGIN_HORIZ] = (marginLeft + right) / 2f
            preferences.updateActiveReaderThemeSuite { copy(marginLeft = marginLeft) }
        }
    }

    suspend fun saveMarginRight(marginRight: Float) {
        context.dataStore.edit { preferences ->
            preferences[MARGIN_RIGHT] = marginRight
            val left = preferences[MARGIN_LEFT] ?: preferences[MARGIN_HORIZ] ?: 38f
            preferences[MARGIN_HORIZ] = (left + marginRight) / 2f
            preferences.updateActiveReaderThemeSuite { copy(marginRight = marginRight) }
        }
    }

    suspend fun saveMarginTop(marginTop: Float) {
        context.dataStore.edit { preferences ->
            preferences[MARGIN_TOP] = marginTop
            val bottom = preferences[MARGIN_BOTTOM] ?: preferences[MARGIN_VERT] ?: 64f
            preferences[MARGIN_VERT] = (marginTop + bottom) / 2f
            preferences.updateActiveReaderThemeSuite { copy(marginTop = marginTop) }
        }
    }

    suspend fun saveMarginBottom(marginBottom: Float) {
        context.dataStore.edit { preferences ->
            preferences[MARGIN_BOTTOM] = marginBottom
            val top = preferences[MARGIN_TOP] ?: preferences[MARGIN_VERT] ?: 64f
            preferences[MARGIN_VERT] = (top + marginBottom) / 2f
            preferences.updateActiveReaderThemeSuite { copy(marginBottom = marginBottom) }
        }
    }

    suspend fun saveReaderTheme(theme: String) {
        context.dataStore.edit { preferences ->
            preferences[READER_THEME] = theme
            preferences[READER_BACKGROUND_SELECTION] = theme
            preferences.updateActiveReaderThemeSuite {
                copy(backgroundSelection = theme, backgroundColorSelection = theme)
            }
        }
    }

    suspend fun saveBrightness(value: Float) {
        context.dataStore.edit { preferences ->
            preferences[BRIGHTNESS] = value
        }
    }

    suspend fun saveCustomFontPath(path: String?) {
        context.dataStore.edit { preferences ->
            if (path != null) preferences[CUSTOM_FONT_PATH] = path
            else preferences.remove(CUSTOM_FONT_PATH)
        }
    }

    suspend fun saveCustomFonts(presets: List<CustomFontPreset>) {
        context.dataStore.edit { preferences ->
            preferences[CUSTOM_FONTS] = CustomFontPresetCodec.encode(presets)
        }
    }

    suspend fun saveCustomHighlightColors(colors: List<String>) {
        context.dataStore.edit { preferences ->
            if (colors.isEmpty()) {
                preferences.remove(CUSTOM_HIGHLIGHT_COLORS)
            } else {
                preferences[CUSTOM_HIGHLIGHT_COLORS] = JSONArray(colors).toString()
            }
        }
    }

    suspend fun saveCustomHighlightPalettes(palettes: List<HighlightPalette>) {
        context.dataStore.edit { preferences ->
            if (palettes.isEmpty()) {
                preferences.remove(CUSTOM_HIGHLIGHT_PALETTES)
                preferences.remove(ACTIVE_HIGHLIGHT_PALETTE_ID)
            } else {
                preferences[CUSTOM_HIGHLIGHT_PALETTES] = HighlightPaletteCodec.encode(palettes)
            }
            preferences.remove(CUSTOM_HIGHLIGHT_COLORS)
        }
    }

    suspend fun saveActiveHighlightPaletteId(id: String?) {
        context.dataStore.edit { preferences ->
            if (id.isNullOrBlank()) preferences.remove(ACTIVE_HIGHLIGHT_PALETTE_ID)
            else preferences[ACTIVE_HIGHLIGHT_PALETTE_ID] = id
        }
    }

    suspend fun saveSelectionMenuItems(settings: SelectionMenuSettings) {
        val encoded = encodeSelectionMenuSettings(settings)
        context.dataStore.edit { it[SELECTION_MENU_ITEMS] = encoded }
    }

    suspend fun saveReaderControlSettings(settings: ReaderControlSettings) {
        val encoded = encodeReaderControlSettings(settings)
        context.dataStore.edit { it[READER_CONTROL_SETTINGS] = encoded }
    }

    suspend fun saveLongPressSelectionRange(range: LongPressSelectionRange) {
        context.dataStore.edit { preferences -> preferences[LONG_PRESS_SELECTION_RANGE] = range.storageKey }
    }

    suspend fun saveTtsFloatingWindow(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_WINDOW] = enabled
        }
    }

    suspend fun saveFloatingSubtitleSettings(settings: FloatingSubtitleSettings) {
        val value = settings.normalized()
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_WINDOW] = value.enabled
            preferences[TTS_FLOATING_X_FRACTION] = value.xFraction
            preferences[TTS_FLOATING_Y_FRACTION] = value.yFraction
            preferences[TTS_FLOATING_BACKGROUND_COLOR] = value.backgroundColorHex
            preferences[TTS_FLOATING_BACKGROUND_OPACITY] = value.backgroundOpacity
            preferences[TTS_FLOATING_CORNER_RADIUS_DP] = value.cornerRadiusDp
            preferences[TTS_FLOATING_WIDTH_DP] = value.widthDp
            preferences[TTS_FLOATING_HEIGHT_DP] = value.heightDp
            preferences[TTS_FLOATING_STYLE] = value.style.name
            preferences[TTS_FLOATING_FONT_SIZE_SP] = value.fontSizeSp
            preferences[TTS_FLOATING_HIGHLIGHT_COLOR] = value.highlightColorHex
            preferences[TTS_FLOATING_SHOW_NEXT_LINE] = value.showNextLine
            preferences[TTS_FLOATING_LOCKED] = value.locked
        }
    }

    suspend fun saveFloatingSubtitleLocked(locked: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_LOCKED] = locked
        }
    }

    suspend fun saveFloatingSubtitlePosition(xFraction: Float, yFraction: Float) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_X_FRACTION] = xFraction.coerceIn(0f, 1f)
            preferences[TTS_FLOATING_Y_FRACTION] = yFraction.coerceIn(0f, 1f)
        }
    }

    suspend fun saveFloatingSubtitleBackgroundColor(colorHex: String) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_BACKGROUND_COLOR] = FloatingSubtitleSettings.normalizeColor(colorHex)
        }
    }

    suspend fun saveFloatingSubtitleBackgroundOpacity(opacity: Float) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_BACKGROUND_OPACITY] = opacity.coerceIn(0f, 1f)
        }
    }

    suspend fun saveFloatingSubtitleCornerRadius(radiusDp: Float) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_CORNER_RADIUS_DP] = radiusDp.coerceIn(
                FloatingSubtitleSettings.MIN_CORNER_RADIUS_DP,
                FloatingSubtitleSettings.MAX_CORNER_RADIUS_DP
            )
        }
    }

    suspend fun saveFloatingSubtitleSize(widthDp: Float, heightDp: Float) {
        context.dataStore.edit { preferences ->
            preferences[TTS_FLOATING_WIDTH_DP] = widthDp.coerceIn(
                FloatingSubtitleSettings.MIN_WIDTH_DP,
                FloatingSubtitleSettings.MAX_WIDTH_DP
            )
            preferences[TTS_FLOATING_HEIGHT_DP] = heightDp.coerceIn(
                FloatingSubtitleSettings.MIN_HEIGHT_DP,
                FloatingSubtitleSettings.MAX_HEIGHT_DP
            )
        }
    }

    suspend fun saveReaderBackgroundSelection(selection: String) {
        context.dataStore.edit { preferences ->
            preferences[READER_BACKGROUND_SELECTION] = selection
            preferences.updateActiveReaderThemeSuite {
                copy(
                    backgroundSelection = selection,
                    backgroundColorSelection = if (selection.startsWith("custom:")) {
                        backgroundColorSelection
                    } else {
                        selection
                    }
                )
            }
        }
    }

    suspend fun saveCustomReaderBackgrounds(presets: List<ReaderBackgroundPreset>) {
        context.dataStore.edit { preferences ->
            preferences[CUSTOM_READER_BACKGROUNDS] = ReaderBackgroundPresetCodec.encode(presets)
        }
    }

    /** Image processing must not replace a newer asset list or resurrect a removed image. */
    suspend fun saveProcessedReaderBackground(
        expected: ReaderBackgroundPreset,
        processed: ReaderBackgroundPreset
    ) {
        context.dataStore.edit { preferences ->
            val backgrounds = ReaderBackgroundPresetCodec.decode(preferences[CUSTOM_READER_BACKGROUNDS])
            if (backgrounds.none { it == expected }) return@edit
            preferences[CUSTOM_READER_BACKGROUNDS] = ReaderBackgroundPresetCodec.encode(
                backgrounds.map { if (it == expected) processed else it }
            )
        }
    }

    /** Only collect an image after checking every persisted layout and mode atomically. */
    suspend fun removeUnusedReaderBackground(id: String): ReaderBackgroundPreset? {
        var removed: ReaderBackgroundPreset? = null
        context.dataStore.edit { preferences ->
            val backgrounds = ReaderBackgroundPresetCodec.decode(preferences[CUSTOM_READER_BACKGROUNDS])
            val preset = backgrounds.firstOrNull { it.id == id } ?: return@edit
            if (readThemeSuites(preferences).any { it.usesReaderBackground(preset.selectionKey) }) return@edit
            preferences[CUSTOM_READER_BACKGROUNDS] = ReaderBackgroundPresetCodec.encode(
                backgrounds.filterNot { it.id == id }
            )
            removed = preset
        }
        return removed
    }

    suspend fun saveReaderTextColor(color: Int?) {
        context.dataStore.edit { preferences ->
            if (color == null) preferences.remove(READER_TEXT_COLOR)
            else preferences[READER_TEXT_COLOR] = color
            preferences.updateActiveReaderThemeSuite { copy(textColor = color) }
        }
    }

    suspend fun savePdfPageMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[PDF_PAGE_MODE] = PdfPageMode.normalizeKey(mode)
        }
    }

    suspend fun saveShowReaderChapterProgress(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_READER_CHAPTER_PROGRESS] = show
        }
    }

    suspend fun saveShowReaderPageNumber(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_READER_PAGE_NUMBER] = show
        }
    }

    suspend fun saveShowReaderBattery(show: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SHOW_READER_BATTERY] = show
        }
    }

    suspend fun saveVolumeKeyActions(up: ReaderVolumeKeyAction, down: ReaderVolumeKeyAction) {
        context.dataStore.edit { preferences ->
            preferences[VOLUME_KEY_UP_ACTION] = up.storageValue
            preferences[VOLUME_KEY_DOWN_ACTION] = down.storageValue
            preferences.remove(VOLUME_KEY_PAGE_TURN)
        }
    }

    suspend fun saveBookmarkRemarkPromptEnabled(enabled: Boolean) {
        context.dataStore.edit { it[BOOKMARK_REMARK_PROMPT_ENABLED] = enabled }
    }

    suspend fun saveBionicReadingEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[BIONIC_READING_ENABLED] = enabled
        }
    }

    suspend fun savePageBottomAligned(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[READER_PAGE_BOTTOM_ALIGNED] = enabled
        }
    }

    suspend fun saveComicMode(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[COMIC_MODE] = enabled
        }
    }

    suspend fun saveLineGuideEnabled(bookId: String, enabled: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey("line_guide_enabled_$bookId")] = enabled }
    }

    suspend fun saveForeignLanguageMode(bookId: String, enabled: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey("foreign_language_mode_$bookId")] = enabled }
    }

    suspend fun saveLineGuideDimLevel(bookId: String, level: Int) {
        context.dataStore.edit { it[intPreferencesKey("line_guide_dim_$bookId")] = level.coerceIn(0, 4) }
    }

    suspend fun saveAutoReadingSpeed(bookId: String, speed: Float) {
        context.dataStore.edit {
            it[floatPreferencesKey("auto_reading_speed_$bookId")] = speed.coerceIn(0.25f, 12f)
        }
    }

    suspend fun saveScreenSleepTimeoutSeconds(seconds: Int) {
        if (seconds !in SCREEN_SLEEP_TIMEOUT_SECONDS_OPTIONS) return
        context.dataStore.edit { preferences ->
            preferences[SCREEN_SLEEP_TIMEOUT_SECONDS] = seconds
        }
    }

    /**
     * 保存四角信息区边距。null 字段会被移除，表示该边回到"跟随正文 / 旧版默认位置"。
     */
    suspend fun saveReaderCornerMargins(margins: ReaderCornerMargins) {
        context.dataStore.edit { preferences ->
            preferences.applyReaderCornerMargins(margins)
            preferences.updateActiveReaderThemeSuite { copy(cornerMargins = margins) }
        }
    }

    private fun MutablePreferences.applyReaderCornerMargins(margins: ReaderCornerMargins) {
        margins.leftDp?.let { this[READER_CORNER_MARGIN_LEFT] = it }
            ?: remove(READER_CORNER_MARGIN_LEFT)
        margins.rightDp?.let { this[READER_CORNER_MARGIN_RIGHT] = it }
            ?: remove(READER_CORNER_MARGIN_RIGHT)
        margins.topDp?.let { this[READER_CORNER_MARGIN_TOP] = it }
            ?: remove(READER_CORNER_MARGIN_TOP)
        margins.bottomDp?.let { this[READER_CORNER_MARGIN_BOTTOM] = it }
            ?: remove(READER_CORNER_MARGIN_BOTTOM)
    }

    suspend fun saveReaderCornerContent(
        corner: ReaderPageCorner,
        content: ReaderCornerContent
    ) {
        context.dataStore.edit { preferences ->
            if (content != ReaderCornerContent.NONE) {
                ReaderPageCorner.entries
                    .filter { it != corner }
                    .forEach { otherCorner ->
                        val key = readerCornerKey(otherCorner)
                        val current = preferences[key]
                            ?.let(ReaderCornerContent::fromKey)
                            ?: defaultReaderCornerContent(otherCorner)
                        if (current == content) preferences[key] = ReaderCornerContent.NONE.key
                    }
            }
            preferences[readerCornerKey(corner)] = content.key
        }
    }

    override suspend fun saveTtsPauseDuration(duration: TtsPauseDuration) {
        context.dataStore.edit { preferences -> preferences[TTS_PAUSE_DURATION] = duration.storedValue }
    }

    override suspend fun saveTtsProsodySettings(settings: TtsProsodySettings) {
        val normalized = settings.normalized()
        context.dataStore.edit { preferences ->
            preferences[TTS_SPEECH_RATE] = normalized.speechRate
            preferences[TTS_SPEECH_RATE_MODE] = normalized.speechRateMode.storedValue
            preferences[TTS_PITCH] = normalized.pitch
            preferences[TTS_PITCH_MODE] = normalized.pitchMode.storedValue
        }
    }

    suspend fun savePreferredTtsEngine(packageName: String?) {
        context.dataStore.edit { preferences ->
            if (packageName == null) preferences.remove(PREFERRED_TTS_ENGINE)
            else preferences[PREFERRED_TTS_ENGINE] = packageName
        }
    }

    suspend fun saveBodyFontWeight(weight: Float) {
        context.dataStore.edit { preferences ->
            val sanitized = (weight * 10f).roundToInt().coerceIn(1000, 9000) / 10f
            preferences[BODY_FONT_WEIGHT_PRECISE] = sanitized
            preferences[BODY_FONT_WEIGHT] = sanitized.roundToInt()
            preferences.updateActiveReaderThemeSuite { copy(bodyFontWeight = sanitized) }
        }
    }

    suspend fun saveApplyToBodyOnly(enabled: Boolean) {
        context.dataStore.edit { preferences -> preferences[APPLY_TO_BODY_ONLY] = enabled }
    }

    suspend fun resetAdvancedReaderSettings(
        targetSuiteId: String? = null,
        layout: ReaderLayoutTarget = ReaderLayoutTarget.READER_LAYOUT,
        modeDark: Boolean? = null
    ) {
        context.dataStore.edit { preferences ->
            val shouldApplyLegacyThemeFields = layout == ReaderLayoutTarget.READER_LAYOUT &&
                modeDark == null && (targetSuiteId == null ||
                    targetSuiteId == preferences[ACTIVE_READER_THEME_SUITE_ID]
                )
            if (shouldApplyLegacyThemeFields) {
                preferences[LINE_HEIGHT] = 1.5f
                preferences[LETTER_SPACING] = 0f
                preferences[TEXT_ALIGNMENT] = ReaderTextAlignment.NATURAL.key
                preferences[FONT_TYPE] = "system"
                preferences[MARGIN_HORIZ] = 38f
                preferences[MARGIN_VERT] = 64f
                preferences[MARGIN_LEFT] = 38f
                preferences[MARGIN_RIGHT] = 38f
                preferences[MARGIN_TOP] = 64f
                preferences[MARGIN_BOTTOM] = 64f
                preferences[PARAGRAPH_SPACING] = 2f
                preferences[FIRST_LINE_INDENT] = 2f
                preferences.remove(READER_TEXT_COLOR)
                preferences.applyReaderCornerMargins(ReaderCornerMargins())
            }
            preferences[SHOW_READER_CHAPTER_PROGRESS] = true
            preferences[SHOW_READER_PAGE_NUMBER] = true
            preferences[SHOW_READER_BATTERY] = true
            preferences[VOLUME_KEY_PAGE_TURN] = false
            preferences[VOLUME_KEY_UP_ACTION] = ReaderVolumeKeyAction.SYSTEM_VOLUME.storageValue
            preferences[VOLUME_KEY_DOWN_ACTION] = ReaderVolumeKeyAction.SYSTEM_VOLUME.storageValue
            preferences[BOOKMARK_REMARK_PROMPT_ENABLED] = true
            preferences[BIONIC_READING_ENABLED] = false
            preferences.remove(READER_PUNCTUATION_WIDTH)
            preferences.remove(SHOW_READER_STATUS_BAR)
            preferences[READER_PAGE_BOTTOM_ALIGNED] = false
            preferences[SCREEN_SLEEP_TIMEOUT_SECONDS] = DEFAULT_SCREEN_SLEEP_TIMEOUT_SECONDS
            preferences[READER_EDGE_TAP_MODE] = ReaderEdgeTapMode.LEFT_PREVIOUS_RIGHT_NEXT.key
            ReaderPageCorner.entries.forEach { corner ->
                preferences[readerCornerKey(corner)] = defaultReaderCornerContent(corner).key
            }
            fun ReaderThemeSettings.resetTypography() = copy(
                textColor = null, fontType = "system", lineHeight = 1.5f,
                letterSpacing = 0f, textAlignment = ReaderTextAlignment.NATURAL,
                paragraphSpacing = 2f, paragraphSpacingEdited = false, firstLineIndent = 2f,
                marginLeft = 38f, marginRight = 38f,
                marginTop = 64f, marginBottom = 64f,
                cornerMargins = ReaderCornerMargins()
            ).withDefaultAnnotationGeometry()
            if (targetSuiteId == null) {
                preferences.updateActiveReaderThemeSuite { resetTypography() }
            } else {
                val suites = readThemeSuites(preferences)
                preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(
                    suites.map { suite ->
                        if (suite.id != targetSuiteId) suite else if (modeDark != null) {
                            suite.withModeSettings(
                                layout, modeDark, suite.settingsFor(layout, modeDark).resetTypography()
                            )
                        } else suite.withSettings(layout, suite.settingsFor(layout).resetTypography())
                    }
                )
            }
        }
    }

    private fun readerCornerKey(corner: ReaderPageCorner): Preferences.Key<String> = when (corner) {
        ReaderPageCorner.TOP_LEFT -> READER_TOP_LEFT_CONTENT
        ReaderPageCorner.TOP_RIGHT -> READER_TOP_RIGHT_CONTENT
        ReaderPageCorner.BOTTOM_LEFT -> READER_BOTTOM_LEFT_CONTENT
        ReaderPageCorner.BOTTOM_RIGHT -> READER_BOTTOM_RIGHT_CONTENT
    }

    /** 四角信息区（页眉/页脚）边距；缺省字段表示跟随正文 / 沿用旧版默认位置。 */
    private fun Preferences.readerCornerMargins(): ReaderCornerMargins = ReaderCornerMargins(
        leftDp = this[READER_CORNER_MARGIN_LEFT],
        rightDp = this[READER_CORNER_MARGIN_RIGHT],
        topDp = this[READER_CORNER_MARGIN_TOP],
        bottomDp = this[READER_CORNER_MARGIN_BOTTOM]
    )

    suspend fun migrateAdvancedReaderDefaults() {
        context.dataStore.edit { preferences ->
            val currentVersion = preferences[ADVANCED_DEFAULTS_VERSION] ?: 0
            if (currentVersion >= 2) return@edit

            if (currentVersion < 1) {
                if (preferences[PARAGRAPH_SPACING] == 8f) {
                    preferences[PARAGRAPH_SPACING] = 2f
                }
                if (preferences[MARGIN_HORIZ] == 44f || preferences[MARGIN_HORIZ] == 40f) {
                    preferences[MARGIN_HORIZ] = 38f
                }
                if (preferences[MARGIN_VERT] == 72f || preferences[MARGIN_VERT] == 68f) {
                    preferences[MARGIN_VERT] = 64f
                }
            }

            val horizontal = preferences[MARGIN_HORIZ] ?: 38f
            val vertical = preferences[MARGIN_VERT] ?: 64f
            if (preferences[MARGIN_LEFT] == null) preferences[MARGIN_LEFT] = horizontal
            if (preferences[MARGIN_RIGHT] == null) preferences[MARGIN_RIGHT] = horizontal
            if (preferences[MARGIN_TOP] == null) preferences[MARGIN_TOP] = vertical
            if (preferences[MARGIN_BOTTOM] == null) preferences[MARGIN_BOTTOM] = vertical
            preferences[ADVANCED_DEFAULTS_VERSION] = 2
        }
    }

    suspend fun migrateReaderThemeSuites() {
        context.dataStore.edit { preferences ->
            val currentVersion = preferences[READER_THEME_SUITES_VERSION] ?: 0
            if (currentVersion >= 1 && preferences[READER_THEME_SUITES] != null) {
                var normalized = readThemeSuites(preferences)
                val activeId = preferences[ACTIVE_READER_THEME_SUITE_ID]
                    ?.takeIf { id -> normalized.any { it.id == id } }
                    ?: ReaderThemeSuites.DAY_ID
                if (currentVersion < 2) {
                    val legacy = preferences.toReaderThemeSettings(
                        normalized.firstOrNull { it.id == activeId }
                            ?.settings
                            ?.backgroundSelection
                            ?: ReaderThemeSuites.DAY_ID
                    )
                    normalized = normalized.map { suite ->
                        if (suite.id == activeId) {
                            suite.copy(
                                settings = suite.settings.copy(
                                    backgroundColorSelection = legacy.backgroundColorSelection,
                                    backgroundImageOpacity = legacy.backgroundImageOpacity,
                                    backgroundImageBlurDp = legacy.backgroundImageBlurDp,
                                    bodyFontWeight = legacy.bodyFontWeight
                                )
                            )
                        } else {
                            suite
                        }
                    }
                }
                // v4：「原排版」内置套装挪到第一位，让用户一眼看到书籍原排版的默认配色。
                if (currentVersion < 4) {
                    normalized = ReaderThemeSuites.withPublisherFirst(normalized)
                }
                if (currentVersion < 5) {
                    // These margins used to be global. Seed every layout/mode to
                    // preserve existing placement until each suite is customized.
                    val margins = preferences.readerCornerMargins()
                    normalized = normalized.map { suite ->
                        suite.copy(
                            settings = suite.settings.copy(cornerMargins = margins),
                            bookLayoutSettings = suite.bookLayoutSettings.copy(cornerMargins = margins),
                            lightSettings = suite.lightSettings?.copy(cornerMargins = margins),
                            darkSettings = suite.darkSettings?.copy(cornerMargins = margins),
                            bookLayoutLightSettings = suite.bookLayoutLightSettings?.copy(cornerMargins = margins),
                            bookLayoutDarkSettings = suite.bookLayoutDarkSettings?.copy(cornerMargins = margins)
                        )
                    }
                }
                preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(normalized)
                preferences[ACTIVE_READER_THEME_SUITE_ID] = activeId
                ensureActiveBookLayoutSuite(preferences, normalized)
                preferences[READER_THEME_SUITES_VERSION] = READER_THEME_SUITES_VERSION_VALUE
                return@edit
            }

            val backgroundSelection = preferences[READER_BACKGROUND_SELECTION]
                ?: preferences[READER_THEME]
                ?: ReaderThemeSuites.DAY_ID
            val currentSettings = preferences.toReaderThemeSettings(backgroundSelection)
            val migrated = ReaderThemeSuites.fromLegacy(currentSettings)
            preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(migrated.suites)
            preferences[ACTIVE_READER_THEME_SUITE_ID] = migrated.activeSuiteId
            ensureActiveBookLayoutSuite(preferences, migrated.suites)
            preferences[READER_THEME_SUITES_VERSION] = READER_THEME_SUITES_VERSION_VALUE
        }
    }

    /**
     * 书籍原排版的活动套装配额：升级时一次性落到「原排版」，
     * 之后跟随用户在书籍原排版里的选择，不再改写。
     */
    private fun ensureActiveBookLayoutSuite(
        preferences: androidx.datastore.preferences.core.MutablePreferences,
        suites: List<ReaderThemeSuite>
    ) {
        if (preferences[ACTIVE_BOOK_LAYOUT_THEME_SUITE_ID] != null) return
        preferences[ACTIVE_BOOK_LAYOUT_THEME_SUITE_ID] = ReaderThemeSuites.resolveActiveId(
            suites,
            ReaderThemeSuites.PUBLISHER_ID,
            ReaderLayoutTarget.BOOK_LAYOUT
        )
    }

    suspend fun saveReaderThemeSuiteState(
        suites: List<ReaderThemeSuite>,
        activeSuiteId: String,
        applyActiveSuite: Boolean,
        /** 非空时同步写入书籍原排版的活动套装；为空表示保持原样。 */
        activeBookLayoutSuiteId: String? = null
    ) {
        context.dataStore.edit { preferences ->
            val normalized = ReaderThemeSuites.normalized(suites)
            val resolvedActiveId = ReaderThemeSuites.resolveActiveId(
                normalized,
                activeSuiteId,
                ReaderLayoutTarget.READER_LAYOUT
            )
            preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(normalized)
            preferences[ACTIVE_READER_THEME_SUITE_ID] = resolvedActiveId
            activeBookLayoutSuiteId?.let { requestedBookLayoutId ->
                preferences[ACTIVE_BOOK_LAYOUT_THEME_SUITE_ID] = ReaderThemeSuites.resolveActiveId(
                    normalized,
                    requestedBookLayoutId,
                    ReaderLayoutTarget.BOOK_LAYOUT
                )
            }
            preferences[READER_THEME_SUITES_VERSION] = READER_THEME_SUITES_VERSION_VALUE
            if (applyActiveSuite) {
                normalized.firstOrNull { it.id == resolvedActiveId }
                    ?.settings
                    ?.let { settings -> preferences.applyReaderThemeSettings(settings) }
            }
        }
    }

    suspend fun ensureReaderMigrations() {
        if (readerMigrationsComplete) return
        readerMigrationMutex.withLock {
            if (readerMigrationsComplete) return
            migrateAdvancedReaderDefaults()
            migrateReaderThemeSuites()
            readerMigrationsComplete = true
        }
    }

    /** Saves one layout set of a suite without changing which suite is active. */
    suspend fun updateReaderThemeSuite(
        suiteId: String,
        layout: ReaderLayoutTarget,
        settings: ReaderThemeSettings,
        modeDark: Boolean? = null
    ) {
        context.dataStore.edit { preferences ->
            val suites = readThemeSuites(preferences)
            if (suites.none { it.id == suiteId }) return@edit
            val updated = ReaderThemeSuites.normalized(suites.map { suite ->
                if (suite.id != suiteId) suite
                else if (modeDark != null) {
                    suite.withModeSettings(layout, modeDark, settings)
                } else {
                    suite.withSettings(layout, settings)
                }
            })
            preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(updated)
            preferences[READER_THEME_SUITES_VERSION] = READER_THEME_SUITES_VERSION_VALUE
            // Legacy flat keys keep mirroring the reader-layout set only.
            if (layout == ReaderLayoutTarget.READER_LAYOUT && modeDark == null &&
                preferences[ACTIVE_READER_THEME_SUITE_ID] == suiteId
            ) {
                preferences.applyReaderThemeSettings(updated.first { it.id == suiteId }.settings)
            }
        }
    }

    suspend fun updateReaderThemeSuiteDarkMask(suiteId: String, opacity: Float) {
        context.dataStore.edit { preferences ->
            val suites = readThemeSuites(preferences)
            if (suites.none { it.id == suiteId }) return@edit
            val updated = ReaderThemeSuites.normalized(suites.map { suite ->
                if (suite.id == suiteId) suite.copy(darkMaskOpacity = opacity) else suite
            })
            preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(updated)
            preferences[READER_THEME_SUITES_VERSION] = READER_THEME_SUITES_VERSION_VALUE
        }
    }

    /** Publish a copied image and its selection in the same preferences transaction. */
    suspend fun addReaderThemeSuiteBackground(
        suiteId: String,
        layout: ReaderLayoutTarget,
        preset: ReaderBackgroundPreset,
        modeDark: Boolean? = null
    ) {
        context.dataStore.edit { preferences ->
            val suites = readThemeSuites(preferences)
            if (suites.none { it.id == suiteId }) return@edit
            val updated = suites.map { suite ->
                if (suite.id != suiteId) suite else {
                    val current = if (modeDark != null) suite.settingsFor(layout, modeDark)
                        else suite.settingsFor(layout)
                    val settings = current.copy(
                        backgroundSelection = preset.selectionKey,
                        backgroundColorSelection = if (preset.type == ReaderBackgroundType.COLOR) {
                            preset.selectionKey
                        } else current.backgroundColorSelection
                    )
                    if (modeDark != null) {
                        suite.withModeSettings(layout, modeDark, settings)
                    } else suite.withSettings(layout, settings)
                }
            }
            val backgrounds = ReaderBackgroundPresetCodec.decode(preferences[CUSTOM_READER_BACKGROUNDS])
            preferences[CUSTOM_READER_BACKGROUNDS] = ReaderBackgroundPresetCodec.encode(
                backgrounds.filterNot { it.id == preset.id } + preset
            )
            preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(updated)
            preferences[READER_THEME_SUITES_VERSION] = READER_THEME_SUITES_VERSION_VALUE
            if (layout == ReaderLayoutTarget.READER_LAYOUT && modeDark == null &&
                preferences[ACTIVE_READER_THEME_SUITE_ID] == suiteId
            ) {
                preferences.applyReaderThemeSettings(updated.first { it.id == suiteId }.settings)
            }
        }
    }

    suspend fun renameReaderThemeSuite(suiteId: String, name: String) {
        val normalizedName = name.trim()
        if (normalizedName.isBlank()) return
        context.dataStore.edit { preferences ->
            val updated = readThemeSuites(preferences).map { suite ->
                if (suite.id == suiteId && !suite.isBuiltIn) suite.copy(customName = normalizedName)
                else suite
            }
            preferences[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(updated)
        }
    }

    /** Activates and applies an already persisted suite. */
    suspend fun setActiveReaderThemeSuite(suiteId: String) {
        context.dataStore.edit { preferences ->
            val suite = readThemeSuites(preferences).firstOrNull { it.id == suiteId } ?: return@edit
            preferences[ACTIVE_READER_THEME_SUITE_ID] = suite.id
            preferences.applyReaderThemeSettings(suite.settings)
        }
    }

    fun readerThemeSuiteBookScoped(bookId: String): Flow<Boolean> =
        context.dataStore.data.map { it[booleanPreferencesKey("reader_theme_suite_book_scoped_$bookId")] ?: false }

    suspend fun saveReaderButtonContrastEnabled(enabled: Boolean) {
        context.dataStore.edit { it[READER_BUTTON_CONTRAST_ENABLED] = enabled }
    }

    suspend fun setReaderThemeSuiteBookScoped(
        bookId: String,
        enabled: Boolean,
        activeSuiteId: String? = null,
        activeBookLayoutSuiteId: String? = null
    ) {
        val scopedKey = booleanPreferencesKey("reader_theme_suite_book_scoped_$bookId")
        val activeKey = stringPreferencesKey("reader_theme_suite_book_active_$bookId")
        val activeBookLayoutKey =
            stringPreferencesKey("reader_theme_suite_book_active_book_layout_$bookId")
        context.dataStore.edit { preferences ->
            if (enabled) {
                preferences[scopedKey] = true
                activeSuiteId?.let { preferences[activeKey] = it }
                activeBookLayoutSuiteId?.let { preferences[activeBookLayoutKey] = it }
            } else {
                preferences.remove(scopedKey)
                preferences.remove(activeKey)
                preferences.remove(activeBookLayoutKey)
            }
        }
    }

    suspend fun saveReaderThemeSuiteBookActiveId(
        bookId: String,
        suiteId: String,
        layout: ReaderLayoutTarget = ReaderLayoutTarget.READER_LAYOUT
    ) {
        val key = when (layout) {
            ReaderLayoutTarget.READER_LAYOUT -> "reader_theme_suite_book_active_$bookId"
            ReaderLayoutTarget.BOOK_LAYOUT -> "reader_theme_suite_book_active_book_layout_$bookId"
        }
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey(key)] = suiteId
        }
    }

    suspend fun savePreserveEpubBackground(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PRESERVE_EPUB_BACKGROUND] = enabled
        }
    }

    suspend fun savePageImageCrop(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PAGE_IMAGE_CROP] = enabled
        }
    }


    suspend fun saveReaderBackgroundState(
        theme: String,
        selection: String,
        presets: List<ReaderBackgroundPreset>? = null
    ) {
        context.dataStore.edit { preferences ->
            val availablePresets = presets ?: ReaderBackgroundPresetCodec.decode(
                preferences[CUSTOM_READER_BACKGROUNDS]
            )
            val selectedType = availablePresets.firstOrNull { it.selectionKey == selection }?.type
            preferences[READER_THEME] = theme
            preferences[READER_BACKGROUND_SELECTION] = selection
            preferences.updateActiveReaderThemeSuite {
                copy(
                    backgroundSelection = selection,
                    backgroundColorSelection = if (selectedType == ReaderBackgroundType.IMAGE) {
                        backgroundColorSelection
                    } else {
                        selection
                    }
                )
            }
            if (presets != null) {
                preferences[CUSTOM_READER_BACKGROUNDS] = ReaderBackgroundPresetCodec.encode(presets)
            }
        }
    }

    val defaultRenderMode: Flow<EpubRenderMode> = context.dataStore.data.map { preferences ->
        EpubRenderMode.fromStorage(preferences[DEFAULT_RENDER_MODE]) ?: EpubRenderMode.DEFAULT
    }.distinctUntilChanged()

    suspend fun saveDefaultRenderMode(mode: EpubRenderMode) {
        context.dataStore.edit { it[DEFAULT_RENDER_MODE] = mode.storageValue }
    }

    /** 单本书选择（含旧版设置）优先，未设置时使用全局默认排版。 */
    private fun resolveRenderMode(
        preferences: Preferences,
        bookId: String
    ): EpubRenderMode {
        val modeKey = stringPreferencesKey("epub_render_mode_$bookId")
        val optimizeKey = booleanPreferencesKey("optimize_layout_$bookId")
        val cssKey = booleanPreferencesKey("use_epub_css_$bookId")
        return EpubRenderMode.fromStorage(preferences[modeKey]) ?: when {
            preferences[cssKey] == true || preferences[optimizeKey] == false -> EpubRenderMode.BOOK_LAYOUT
            preferences.contains(optimizeKey) || preferences.contains(cssKey) -> EpubRenderMode.READER_LAYOUT
            else -> EpubRenderMode.fromStorage(preferences[DEFAULT_RENDER_MODE]) ?: EpubRenderMode.DEFAULT
        }
    }

    fun renderMode(bookId: String): Flow<EpubRenderMode> {
        return context.dataStore.data.map { preferences ->
            resolveRenderMode(preferences, bookId)
        }
    }

    suspend fun migrateRenderMode(bookId: String): EpubRenderMode {
        val modeKey = stringPreferencesKey("epub_render_mode_$bookId")
        var resolved = EpubRenderMode.DEFAULT
        context.dataStore.edit { preferences ->
            resolved = resolveRenderMode(preferences, bookId)
            preferences[modeKey] = resolved.storageValue
        }
        return resolved
    }

    suspend fun saveRenderMode(bookId: String, mode: EpubRenderMode) {
        val key = stringPreferencesKey("epub_render_mode_$bookId")
        context.dataStore.edit { preferences ->
            preferences[key] = mode.storageValue
        }
    }

    /** Keep the opening layout for this book. Markdown has a single built-in presentation. */
    suspend fun initializeBookLayoutMode(bookId: String, useDefaultRenderMode: Boolean = true) {
        val key = stringPreferencesKey("epub_render_mode_$bookId")
        context.dataStore.edit { preferences ->
            if (!preferences.contains(key)) {
                val mode = if (useDefaultRenderMode) {
                    resolveRenderMode(preferences, bookId)
                } else EpubRenderMode.BOOK_LAYOUT
                preferences[key] = mode.storageValue
            }
        }
    }

    fun txtEncoding(bookId: String): Flow<String> {
        val key = stringPreferencesKey("txt_encoding_$bookId")
        return context.dataStore.data.map { preferences -> preferences[key] ?: "auto" }
    }

    /** Per-book CBZ reading direction; absent until the user picks one. */
    suspend fun saveEpubComicReader(bookId: String, enabled: Boolean) {
        context.dataStore.edit { it[booleanPreferencesKey("epub_comic_reader_$bookId")] = enabled }
    }

    fun cbzReadingDirection(bookId: String): Flow<String?> {
        val key = stringPreferencesKey("cbz_reading_direction_$bookId")
        return context.dataStore.data.map { preferences -> preferences[key] }
    }

    suspend fun saveCbzReadingDirection(bookId: String, directionKey: String) {
        val key = stringPreferencesKey("cbz_reading_direction_$bookId")
        context.dataStore.edit { preferences -> preferences[key] = directionKey }
    }

    /** Saves the per-book zoom ratio used by PDF and CBZ readers. */
    suspend fun saveRasterZoom(bookId: String, locked: Boolean, scale: Float) {
        val lockedKey = booleanPreferencesKey("raster_zoom_locked_$bookId")
        val scaleKey = floatPreferencesKey("raster_zoom_scale_$bookId")
        context.dataStore.edit { preferences ->
            preferences[lockedKey] = locked
            preferences[scaleKey] = scale.coerceIn(1f, 5f)
        }
    }

    suspend fun saveTxtEncoding(bookId: String, encoding: String) {
        val key = stringPreferencesKey("txt_encoding_$bookId")
        context.dataStore.edit { preferences -> preferences[key] = encoding }
    }

    fun txtEncodingHintShown(bookId: String): Flow<Boolean> {
        val key = booleanPreferencesKey("txt_encoding_hint_shown_$bookId")
        return context.dataStore.data.map { preferences -> preferences[key] ?: false }
    }

    suspend fun markTxtEncodingHintShown(bookId: String, doNotShowAgain: Boolean = false) {
        val key = booleanPreferencesKey("txt_encoding_hint_shown_$bookId")
        recordReaderFirstOpenHintAcknowledgement(key, doNotShowAgain)
    }

    fun epubLayoutHintShown(bookId: String): Flow<Boolean> {
        val key = booleanPreferencesKey("epub_layout_hint_shown_$bookId")
        return context.dataStore.data.map { preferences -> preferences[key] ?: false }
    }

    suspend fun markEpubLayoutHintShown(bookId: String, doNotShowAgain: Boolean = false) {
        val key = booleanPreferencesKey("epub_layout_hint_shown_$bookId")
        recordReaderFirstOpenHintAcknowledgement(key, doNotShowAgain)
    }

    fun mobiLayoutHintShown(bookId: String): Flow<Boolean> {
        val key = booleanPreferencesKey("mobi_layout_hint_shown_$bookId")
        return context.dataStore.data.map { preferences -> preferences[key] ?: false }
    }

    suspend fun markMobiLayoutHintShown(bookId: String, doNotShowAgain: Boolean = false) {
        val key = booleanPreferencesKey("mobi_layout_hint_shown_$bookId")
        recordReaderFirstOpenHintAcknowledgement(key, doNotShowAgain)
    }

    private suspend fun recordReaderFirstOpenHintAcknowledgement(
        bookHintKey: Preferences.Key<Boolean>,
        doNotShowAgain: Boolean
    ) {
        context.dataStore.edit { preferences ->
            val currentCount = preferences.readerFirstOpenHintAcknowledgementCount()
            preferences[bookHintKey] = true
            preferences[READER_FIRST_OPEN_HINT_ACKNOWLEDGEMENT_COUNT] = if (doNotShowAgain) {
                currentCount
            } else {
                (currentCount + 1).coerceAtMost(ReaderFirstOpenHintPolicy.MAX_ACKNOWLEDGEMENTS)
            }
            if (doNotShowAgain) {
                preferences[READER_FIRST_OPEN_HINTS_DISABLED] = true
            }
        }
    }

    private fun Preferences.readerFirstOpenHintAcknowledgementCount(): Int {
        this[READER_FIRST_OPEN_HINT_ACKNOWLEDGEMENT_COUNT]?.let {
            return it.coerceIn(0, ReaderFirstOpenHintPolicy.MAX_ACKNOWLEDGEMENTS)
        }

        // Preserve acknowledgements recorded by releases that only stored per-book flags.
        return asMap().count { (key, value) ->
            value == true && (
                key.name.startsWith("txt_encoding_hint_shown_") ||
                    key.name.startsWith("epub_layout_hint_shown_") ||
                    key.name.startsWith("mobi_layout_hint_shown_")
                )
        }.coerceAtMost(ReaderFirstOpenHintPolicy.MAX_ACKNOWLEDGEMENTS)
    }

    fun optimizeLayout(bookId: String): Flow<Boolean> {
        val key = booleanPreferencesKey("optimize_layout_$bookId")
        return context.dataStore.data.map { preferences ->
            preferences[key] ?: true
        }
    }

    suspend fun saveOptimizeLayout(bookId: String, enabled: Boolean) {
        val key = booleanPreferencesKey("optimize_layout_$bookId")
        context.dataStore.edit { preferences ->
            preferences[key] = enabled
        }
    }

    /** 是否加载 EPUB 自带 CSS 样式（per-book，默认 false） */
    fun useEpubCss(bookId: String): Flow<Boolean> {
        val key = booleanPreferencesKey("use_epub_css_$bookId")
        return context.dataStore.data.map { it[key] ?: false }
    }

    suspend fun saveUseEpubCss(bookId: String, enabled: Boolean) {
        val key = booleanPreferencesKey("use_epub_css_$bookId")
        context.dataStore.edit { it[key] = enabled }
    }

    fun readerWritingMode(bookId: String): Flow<ReaderWritingMode> {
        val key = stringPreferencesKey("reader_writing_mode_$bookId")
        return context.dataStore.data.map { preferences ->
            ReaderWritingMode.fromKey(preferences[key])
        }
    }

    suspend fun saveReaderWritingMode(bookId: String, mode: ReaderWritingMode) {
        val key = stringPreferencesKey("reader_writing_mode_$bookId")
        context.dataStore.edit { preferences -> preferences[key] = mode.key }
    }

    /** 简繁转换模式："original" | "simplified" | "traditional" */
    fun chineseMode(): Flow<String> {
        val key = stringPreferencesKey("chinese_mode")
        return context.dataStore.data.map { it[key] ?: "original" }
    }

    suspend fun saveChineseMode(mode: String) {
        val key = stringPreferencesKey("chinese_mode")
        context.dataStore.edit { it[key] = mode }
    }

    /** 翻页效果："slide" | "continuous" | "scroll" | "fade" | "curl" | "wave" */
    fun pageTransition(): Flow<String> = context.dataStore.data.map {
        ReaderPageTransition.normalizeKey(it[PAGE_TRANSITION])
    }

    fun txtTocRuleSelection(bookId: String): Flow<String> {
        val key = stringPreferencesKey("txt_toc_rule_$bookId")
        return context.dataStore.data.map { preferences -> preferences[key] ?: "auto" }
    }

    suspend fun saveTxtTocRuleSelection(bookId: String, ruleId: String?) {
        val key = stringPreferencesKey("txt_toc_rule_$bookId")
        context.dataStore.edit { preferences ->
            preferences[key] = ruleId?.takeIf { it.isNotBlank() } ?: "auto"
        }
    }

    fun txtTocCustomRules(): Flow<List<TxtTocRule>> = context.dataStore.data.map { preferences ->
        readTxtTocCustomRules(preferences)
    }.distinctUntilChanged()

    private fun readTxtTocCustomRules(preferences: Preferences): List<TxtTocRule> =
        runCatching { TxtTocRuleCodec.decode(preferences[TXT_TOC_CUSTOM_RULES] ?: "") }
            .getOrDefault(emptyList()).sortedBy { it.order }

    suspend fun saveTxtTocCustomRules(rules: List<TxtTocRule>) {
        context.dataStore.edit { writeTxtTocCustomRules(it, rules) }
    }

    private fun writeTxtTocCustomRules(preferences: MutablePreferences, rules: List<TxtTocRule>) {
        require(rules.map { it.id }.distinct().size == rules.size) { "TXT TOC rule IDs must be unique" }
        require(rules.none { TxtTocRuleBuiltIns.byId(it.id) != null }) { "Built-in rule IDs are reserved" }
        require(rules.none { it.dialect != TxtTocDialect.LUMI }) { "Compatible rules use their own store" }
        rules.forEach { TxtTocRuleCompiler.compile(it).getOrThrow() }
        preferences[TXT_TOC_CUSTOM_RULES] = TxtTocRuleCodec.encode(rules)
    }

    /**
     * Compatible (third-party dialect) rules live in their own preference key. Keeping them apart
     * from [txtTocCustomRules] means older builds never try to compile a foreign dialect while
     * loading the native rule list.
     */
    fun txtTocThirdPartyRules(): Flow<List<TxtTocRule>> = context.dataStore.data.map { preferences ->
        readTxtTocThirdPartyRules(preferences)
    }.distinctUntilChanged()

    private fun readTxtTocThirdPartyRules(preferences: Preferences): List<TxtTocRule> =
        LegadoTxtTocRuleCodec.decode(preferences[TXT_TOC_LEGADO_RULES] ?: "")

    suspend fun txtTocThirdPartyRulesOnce(): List<TxtTocRule> = txtTocThirdPartyRules().first()

    suspend fun saveTxtTocThirdPartyRules(rules: List<TxtTocRule>) {
        context.dataStore.edit { writeTxtTocThirdPartyRules(it, rules) }
    }

    private fun writeTxtTocThirdPartyRules(preferences: MutablePreferences, rules: List<TxtTocRule>) {
        require(rules.all { it.dialect == TxtTocDialect.LEGADO }) {
            "Compatible rule storage only accepts compatible rules"
        }
        require(rules.map { it.id }.distinct().size == rules.size) { "TXT TOC rule IDs must be unique" }
        rules.forEach { TxtTocRuleCompiler.compile(it).getOrThrow() }
        preferences[TXT_TOC_LEGADO_RULES] = LegadoTxtTocRuleCodec.encode(rules)
    }

    suspend fun clearTxtTocThirdPartyRules() {
        context.dataStore.edit { preferences -> preferences.remove(TXT_TOC_LEGADO_RULES) }
    }

    /**
     * One-time acknowledgement that compatible rules only parse the user's own local files and
     * that Lumi neither ships nor accepts online book sources.
     */
    fun txtTocCompatNoticeAcknowledged(): Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[TXT_TOC_COMPAT_NOTICE] ?: false
    }.distinctUntilChanged()

    suspend fun acknowledgeTxtTocCompatNotice() {
        context.dataStore.edit { preferences -> preferences[TXT_TOC_COMPAT_NOTICE] = true }
    }

    /**
     * Short hash of the installed compatible rules. Automatic TXT indexes fold it in so importing
     * or removing compatible rules re-parses books instead of serving a stale chapter index.
     */
    suspend fun txtTocThirdPartyRulesSalt(): String {
        val rules = txtTocThirdPartyRulesOnce()
        val custom = txtTocCustomRules().first()
        if (rules.isEmpty() && custom.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(TxtTocRuleCodec.encode(custom, rules).toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(8)
    }

    internal suspend fun exportTxtTocRules(keys: Set<TxtTocRuleKey>? = null): String {
        val preferences = context.dataStore.data.first()
        return TxtTocRuleCodec.encode(
            readTxtTocCustomRules(preferences).filter { keys == null || TxtTocRuleKey(it.dialect, it.id) in keys },
            readTxtTocThirdPartyRules(preferences).filter { keys == null || TxtTocRuleKey(it.dialect, it.id) in keys }
        )
    }

    /** Deletes custom and compatible TOC rules in one pass. */
    internal suspend fun deleteTxtTocRules(keys: Set<TxtTocRuleKey>) {
        if (keys.isEmpty()) return
        context.dataStore.edit { preferences ->
            val custom = readTxtTocCustomRules(preferences)
            val remainingCustom = custom.filterNot { TxtTocRuleKey(it.dialect, it.id) in keys }
            if (remainingCustom.size != custom.size) {
                writeTxtTocCustomRules(preferences, remainingCustom)
            }
            val compat = readTxtTocThirdPartyRules(preferences)
            val remainingCompat = compat.filterNot { TxtTocRuleKey(it.dialect, it.id) in keys }
            if (remainingCompat.size != compat.size) {
                writeTxtTocThirdPartyRules(preferences, remainingCompat)
            }
        }
    }

    suspend fun updateTxtTocRule(rule: TxtTocRule) {
        context.dataStore.edit { preferences ->
            val rules = when (rule.dialect) {
                TxtTocDialect.LUMI -> readTxtTocCustomRules(preferences)
                TxtTocDialect.LEGADO -> readTxtTocThirdPartyRules(preferences)
            }
            check(rules.any { it.id == rule.id }) { "TXT TOC rule was deleted" }
            val updated = rules.map { current ->
                if (current.id != rule.id) current else current.copy(
                    name = rule.name,
                    chapterRegex = rule.chapterRegex,
                    volumeRegex = rule.volumeRegex,
                    chapterTitleTemplate = rule.chapterTitleTemplate,
                    volumeTitleTemplate = rule.volumeTitleTemplate,
                    example = rule.example
                )
            }
            when (rule.dialect) {
                TxtTocDialect.LUMI -> writeTxtTocCustomRules(preferences, updated)
                TxtTocDialect.LEGADO -> writeTxtTocThirdPartyRules(preferences, updated)
            }
        }
    }

    suspend fun moveTxtTocRule(id: String, dialect: TxtTocDialect, delta: Int) {
        context.dataStore.edit { preferences ->
            val rules = when (dialect) {
                TxtTocDialect.LUMI -> readTxtTocCustomRules(preferences)
                TxtTocDialect.LEGADO -> readTxtTocThirdPartyRules(preferences)
            }
            val moved = rules.moveRule(id, delta, TxtTocRule::id)
            if (moved === rules) return@edit
            when (dialect) {
                TxtTocDialect.LUMI -> writeTxtTocCustomRules(preferences, moved.mapIndexed { index, rule ->
                    rule.copy(order = index)
                })
                TxtTocDialect.LEGADO -> writeTxtTocThirdPartyRules(preferences, moved.mapIndexed { index, rule ->
                    rule.copy(order = index, serialNumber = index)
                })
            }
        }
    }

    /**
     * Validates and merges an imported rule file. The payload shape decides where the rules land:
     * native rules go to the Lumi store, compatible rules to their own; online book sources are
     * rejected outright because Lumi has no book-source features.
     */
    suspend fun importTxtTocRules(payload: String): TxtTocRuleImportResult {
        val parsed = try {
            TxtTocRuleImport.parse(payload)
        } catch (error: TxtTocRuleImportException) {
            throw IllegalStateException(context.getString(error.reason.messageRes()), error)
        }
        context.dataStore.edit { preferences ->
            if (parsed.lumiRules.isNotEmpty()) {
                require(parsed.lumiRules.none { TxtTocRuleBuiltIns.byId(it.id) != null }) {
                    context.getString(R.string.txt_toc_import_builtin_reserved)
                }
                val current = readTxtTocCustomRules(preferences).associateBy { it.id }.toMutableMap()
                parsed.lumiRules.forEach { current[it.id] = it }
                val merged = current.values.sortedBy { it.order }.mapIndexed { index, rule -> rule.copy(order = index) }
                writeTxtTocCustomRules(preferences, merged)
            }
            if (parsed.thirdPartyRules.isNotEmpty()) {
                val merged = LegadoTxtTocRuleCodec.merge(readTxtTocThirdPartyRules(preferences), parsed.thirdPartyRules)
                writeTxtTocThirdPartyRules(preferences, merged)
            }
        }
        return parsed
    }

    /**
     * Imports the compatible rule preset shipped in the APK. It is never seeded automatically:
     * the user has to ask for it. Returns the number of rules written.
     */
    suspend fun importTxtTocCompatibilityPreset(): Int {
        val payload = runCatching {
            context.assets.open(LegadoTxtTocRuleCodec.PRESET_ASSET)
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }
        }.getOrNull() ?: return 0
        val parsed = TxtTocRuleImport.parse(payload)
        if (parsed.thirdPartyRules.isEmpty()) return 0
        var added = 0
        context.dataStore.edit { preferences ->
            val existing = readTxtTocThirdPartyRules(preferences)
            val merged = LegadoTxtTocRuleCodec.mergePreset(existing, parsed.thirdPartyRules)
            added = merged.size - existing.size
            if (added > 0) writeTxtTocThirdPartyRules(preferences, merged)
        }
        return added
    }

    private fun TxtTocRuleImportException.Reason.messageRes(): Int = when (this) {
        TxtTocRuleImportException.Reason.EMPTY -> R.string.txt_toc_import_empty
        TxtTocRuleImportException.Reason.NOT_JSON -> R.string.txt_toc_import_not_json
        TxtTocRuleImportException.Reason.UNKNOWN_FORMAT -> R.string.txt_toc_import_unknown_format
        TxtTocRuleImportException.Reason.BOOK_SOURCE_UNSUPPORTED ->
            R.string.txt_toc_import_book_source_unsupported
    }

    suspend fun upsertTxtTocRule(rule: TxtTocRule): List<TxtTocRule> {
        val preferences = context.dataStore.edit {
            val current = readTxtTocCustomRules(it)
            val custom = rule.copy(origin = TxtTocRuleOrigin.CUSTOM)
            val updated = if (current.any { it.id == rule.id }) {
                current.map { existing -> if (existing.id == rule.id) custom else existing }
            } else current + custom
            writeTxtTocCustomRules(it, updated.mapIndexed { index, item -> item.copy(order = index) })
        }
        return readTxtTocCustomRules(preferences)
    }

    suspend fun deleteTxtTocRule(ruleId: String) {
        context.dataStore.edit { preferences ->
            val updated = readTxtTocCustomRules(preferences).filterNot { it.id == ruleId }
                .mapIndexed { index, item -> item.copy(order = index) }
            writeTxtTocCustomRules(preferences, updated)
        }
    }

    suspend fun resolveTxtTocRule(bookId: String): TxtTocRule? {
        val preferences = context.dataStore.data.first()
        val selectedId = preferences[stringPreferencesKey("txt_toc_rule_$bookId")] ?: "auto"
        if (selectedId == "auto") return null
        val builtIn = TxtTocRuleBuiltIns.byId(selectedId)?.takeIf { it.enabled }
        if (builtIn != null) return builtIn
        val custom = runCatching { TxtTocRuleCodec.decode(preferences[TXT_TOC_CUSTOM_RULES] ?: "") }
            .getOrDefault(emptyList())
        return custom.firstOrNull { it.id == selectedId && it.enabled }
            ?: LegadoTxtTocRuleCodec.decode(preferences[TXT_TOC_LEGADO_RULES] ?: "")
                .firstOrNull { it.id == selectedId && it.enabled }
    }

    suspend fun savePageTransition(mode: String) {
        context.dataStore.edit { it[PAGE_TRANSITION] = ReaderPageTransition.normalizeKey(mode) }
    }

    suspend fun savePageTransitionDuration(mode: String, durationMs: Int) {
        val normalizedMode = when (mode) {
            ReaderPageAnimationSettings.MODE_SCROLL -> ReaderPageAnimationSettings.MODE_SCROLL
            ReaderPageAnimationSettings.MODE_FADE -> ReaderPageAnimationSettings.MODE_FADE
            ReaderPageAnimationSettings.MODE_CURL -> ReaderPageAnimationSettings.MODE_CURL
            ReaderPageAnimationSettings.MODE_WAVE -> ReaderPageAnimationSettings.MODE_WAVE
            else -> ReaderPageAnimationSettings.MODE_SLIDE
        }
        val key = when (normalizedMode) {
            ReaderPageAnimationSettings.MODE_SCROLL -> PAGE_TRANSITION_SCROLL_DURATION_MS
            ReaderPageAnimationSettings.MODE_FADE -> PAGE_TRANSITION_FADE_DURATION_MS
            ReaderPageAnimationSettings.MODE_CURL -> PAGE_TRANSITION_CURL_DURATION_MS
            ReaderPageAnimationSettings.MODE_WAVE -> PAGE_TRANSITION_WAVE_DURATION_MS
            else -> PAGE_TRANSITION_SLIDE_DURATION_MS
        }
        context.dataStore.edit { preferences ->
            preferences[key] = ReaderPageAnimationSettings.sanitizeDuration(normalizedMode, durationMs)
        }
    }

    /** 阅读页显示效果："auto" | "day" | "night" */
    fun displayMode(): Flow<String> {
        val key = stringPreferencesKey("reader_display_mode")
        return context.dataStore.data.map { it[key] ?: "auto" }
    }

    suspend fun saveDisplayMode(mode: String) {
        val key = stringPreferencesKey("reader_display_mode")
        context.dataStore.edit { it[key] = mode }
    }

    /** 段间距（dp），默认 2dp */
    fun paragraphSpacing(): Flow<Float> {
        return context.dataStore.data.map { it[PARAGRAPH_SPACING] ?: 2f }
    }

    suspend fun saveParagraphSpacing(value: Float) {
        context.dataStore.edit { preferences ->
            preferences[PARAGRAPH_SPACING] = value
            preferences.updateActiveReaderThemeSuite { copy(paragraphSpacing = value, paragraphSpacingEdited = true) }
        }
    }

    /** 首行缩进字符数，默认 2 */
    fun firstLineIndent(): Flow<Float> {
        return context.dataStore.data.map { it[FIRST_LINE_INDENT] ?: 2f }
    }

    suspend fun saveFirstLineIndent(value: Float) {
        context.dataStore.edit { preferences ->
            preferences[FIRST_LINE_INDENT] = value
            preferences.updateActiveReaderThemeSuite { copy(firstLineIndent = value) }
        }
    }

    suspend fun saveDailyGoal(goal: Int) {
        context.dataStore.edit { preferences ->
            preferences[DAILY_GOAL] = goal
        }
    }

    suspend fun saveAppTheme(theme: String) {
        context.dataStore.edit { preferences ->
            if (LumiEasterEgg.canSelect(theme, preferences[LUMI_EASTER_EGG_UNLOCKED] == true)) {
                preferences[APP_THEME] = theme
            }
        }
    }

    suspend fun unlockLumiEasterEgg() {
        context.dataStore.edit { it[LUMI_EASTER_EGG_UNLOCKED] = true }
        LaunchThemeController.updateEasterEggSnapshot(context, true)
    }

    suspend fun saveStartupScreen(screen: String) {
        context.dataStore.edit { preferences ->
            preferences[STARTUP_SCREEN] = normalizeStartupScreen(screen)
        }
    }

    suspend fun saveAppIconStyle(style: String): Boolean {
        var accepted = false
        val normalized = AppIconStyle.normalize(style)
        val saved = context.dataStore.edit { preferences ->
            if (!LumiEasterEgg.canSelect(style, preferences[LUMI_EASTER_EGG_UNLOCKED] == true)) return@edit
            preferences[APP_ICON_STYLE] = normalized
            accepted = true
        }
        if (!accepted) return false
        LaunchThemeController.updateEasterEggSnapshot(context, saved[LUMI_EASTER_EGG_UNLOCKED] == true)
        LaunchThemeController.updateIconStyleSnapshot(context, normalized)
        return LaunchThemeController.applyIconStyle(context, normalized)
    }

    suspend fun saveShowBottomBarLabels(show: Boolean) {
        context.dataStore.edit { it[SHOW_BOTTOM_BAR_LABELS] = show }
    }

    suspend fun saveAnimateBottomBarIcons(enabled: Boolean) {
        context.dataStore.edit { it[ANIMATE_BOTTOM_BAR_ICONS] = enabled }
    }

    suspend fun saveAppUiIconStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[APP_UI_ICON_STYLE] = AppUiIconStyle.normalize(style)
        }
    }

    override suspend fun saveTtsProviderSelection(selection: TtsProviderSelection) {
        context.dataStore.edit { preferences ->
            preferences[TTS_PROVIDER_SELECTION] = selection.storedValue
        }
    }

    suspend fun saveAppAccentColor(color: String) {
        context.dataStore.edit { preferences ->
            preferences[APP_ACCENT_COLOR] = normalizeAppAccentHex(color)
        }
    }

    suspend fun saveAppFontSize(size: AppFontSize) {
        context.dataStore.edit { preferences ->
            preferences[APP_FONT_SIZE] = size.storedValue
        }
    }

    suspend fun saveGlobalFontMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[GLOBAL_FONT_MODE] = if (mode == "system") "system" else "default"
        }
    }

    suspend fun enableLiquidGlassTheme(transparency: Float = 0.65f) {
        context.dataStore.edit { preferences ->
            preferences[APP_THEME] = "liquid_glass"
            preferences[LIQUID_GLASS_TRANSPARENCY] = transparency.coerceIn(0f, 1f)
        }
    }

    /**
     * New installs start on Liquid Glass. Only fills in a theme that has never been written, so
     * calling it again (or after the user picked a theme) changes nothing. Callers must only use
     * it for a confirmed first install: upgraded users without a stored theme keep "lumi".
     * Returns true when the default was applied.
     */
    suspend fun applyFreshInstallDefaults(): Boolean {
        var applied = false
        context.dataStore.edit { preferences ->
            if (preferences[APP_THEME] == null) {
                preferences[APP_THEME] = "liquid_glass"
                if (preferences[LIQUID_GLASS_TRANSPARENCY] == null) preferences[LIQUID_GLASS_TRANSPARENCY] = 0.65f
                applied = true
            }
        }
        return applied
    }

    suspend fun saveReduceTransparencyEnabled(enabled: Boolean) {
        val saved = context.dataStore.edit { preferences ->
            preferences[REDUCE_TRANSPARENCY_ENABLED] = enabled
        }
        LaunchThemeController.updateReduceTransparencySnapshot(
            context, saved[REDUCE_TRANSPARENCY_ENABLED] ?: false
        )
    }

    suspend fun saveLiquidGlassSamplingQuality(quality: LiquidGlassSamplingQuality) {
        context.dataStore.edit { it[LIQUID_GLASS_SAMPLING_QUALITY] = quality.storedValue }
        LaunchThemeController.updateLiquidGlassSamplingQualitySnapshot(context, quality)
    }

    suspend fun saveLiquidGlassStyle(style: LiquidGlassStyle) {
        val saved = context.dataStore.edit { preferences ->
            preferences[LIQUID_GLASS_STYLE] = style.storedValue
        }
        // Keep the first frame correct even when the process exits before the app collector runs.
        LaunchThemeController.updateLiquidGlassStyleSnapshot(
            context, LiquidGlassStyle.fromStoredValue(saved[LIQUID_GLASS_STYLE])
        )
    }

    suspend fun saveLiquidGlassTransparency(transparency: Float) {
        context.dataStore.edit { preferences ->
            preferences[LIQUID_GLASS_TRANSPARENCY] = transparency.coerceIn(0f, 1f)
        }
    }

    suspend fun saveLiquidGlassHdrHighlightEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[LIQUID_GLASS_HDR_HIGHLIGHT_ENABLED] = enabled
        }
    }

    suspend fun saveDarkMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[DARK_MODE] = mode
        }
    }

    suspend fun saveEntranceAnimationsEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[ENTRANCE_ANIMATIONS_ENABLED] = enabled
            preferences[MOTION_PREFERENCE] = if (enabled) "standard" else "reduced"
        }
    }

    suspend fun saveMotionPreference(preference: String) {
        val normalized = when (preference) {
            "fast" -> "fast"
            "reduced" -> "reduced"
            else -> "standard"
        }
        context.dataStore.edit { preferences ->
            preferences[MOTION_PREFERENCE] = normalized
            // Keep older builds and exported settings in sync.
            preferences[ENTRANCE_ANIMATIONS_ENABLED] = normalized != "reduced"
        }
    }

    suspend fun saveBookOpenTransition(transition: String) {
        val normalized = BookOpenTransition.normalize(transition)
        context.dataStore.edit { preferences ->
            preferences[BOOK_OPEN_TRANSITION] = normalized
        }
    }

    suspend fun saveMenuAnimationStyle(style: String) {
        context.dataStore.edit { preferences ->
            preferences[MENU_ANIMATION_STYLE] = MenuAnimationStyle.normalize(style)
        }
    }

    suspend fun saveEInkModeEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[E_INK_MODE_ENABLED] = enabled
        }
    }

    suspend fun saveTwoPageSpreadEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[TWO_PAGE_SPREAD_ENABLED] = enabled
        }
    }

    /** 栅格页面解码清晰度档位（全局，所有 PDF / CBZ 共用）。 */
    suspend fun savePageRenderMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[PAGE_RENDER_MODE] = mode
        }
    }

    suspend fun savePredictiveBackEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[PREDICTIVE_BACK_ENABLED] = enabled
        }
    }

    suspend fun saveSplashEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[SPLASH_ENABLED] = enabled
        }
        LaunchThemeController.deferSplashEnabled(context, enabled)
    }

    suspend fun saveLastReadBook(bookId: String) {
        context.dataStore.edit { preferences ->
            preferences[LAST_READ_BOOK] = bookId
        }
    }

    suspend fun saveHasSeenWelcome(seen: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAS_SEEN_WELCOME] = seen
        }
    }

    suspend fun saveWelcomeLanguageSetupCompleted(completed: Boolean = true) {
        context.dataStore.edit { preferences ->
            preferences[HAS_COMPLETED_WELCOME_LANGUAGE_SETUP] = completed
        }
        LaunchThemeController.updateWelcomeLanguageSetup(context, completed)
    }

    suspend fun completeWelcomeFlow(installTime: Long) {
        context.dataStore.edit { preferences ->
            preferences[HAS_SEEN_WELCOME] = true
            preferences[COMPLETED_WELCOME_INSTALL_TIME] = installTime
        }
        LaunchThemeController.updateWelcomeCompletedInstallTime(context, installTime)
    }

    /** Version of the bundled multi-language Lumi guide already installed in the library. */
    val builtinGuidesSeededVersion: Flow<Int> =
        context.dataStore.data.map { preferences -> preferences[BUILTIN_GUIDES_SEEDED_VERSION] ?: 0 }

    suspend fun markBuiltinGuidesSeeded(version: Int) {
        context.dataStore.edit { preferences -> preferences[BUILTIN_GUIDES_SEEDED_VERSION] = version }
    }

    val builtinGuidesFolderCoverVersion: Flow<Int> =
        context.dataStore.data.map { preferences -> preferences[BUILTIN_GUIDES_FOLDER_COVER_VERSION] ?: 0 }

    suspend fun markBuiltinGuidesFolderCoverSeeded(version: Int) {
        context.dataStore.edit { preferences ->
            preferences[BUILTIN_GUIDES_FOLDER_COVER_VERSION] = version
        }
    }

    suspend fun saveMineruMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[MINERU_MODE] = when (mode) {
                "agent", "precise" -> mode
                else -> "disabled"
            }
        }
    }

    suspend fun acceptMineruConsent(version: Int, acceptedAt: Long = System.currentTimeMillis()) {
        context.dataStore.edit { preferences ->
            preferences[MINERU_CONSENT_VERSION] = version.coerceAtLeast(0)
            preferences[MINERU_CONSENT_ACCEPTED_AT] = acceptedAt.coerceAtLeast(0L)
        }
    }

    suspend fun disableMineru() {
        context.dataStore.edit { preferences ->
            preferences[MINERU_MODE] = "disabled"
            preferences[MINERU_CONSENT_VERSION] = 0
            preferences[MINERU_CONSENT_ACCEPTED_AT] = 0L
        }
    }

    // 外部 TTS
    suspend fun saveExternalTtsSettings(settings: ExternalTtsSettings) {
        val normalized = settings.normalized()
        context.dataStore.edit { preferences ->
            preferences[EXTERNAL_TTS_ENABLED] = normalized.enabled
            preferences[EXTERNAL_TTS_PROTOCOL] = normalized.protocol.key
            preferences[EXTERNAL_TTS_BASE_URL] = normalized.baseUrl
            preferences[EXTERNAL_TTS_MODEL] = normalized.model
            preferences[EXTERNAL_TTS_VOICE] = normalized.voice
            preferences[EXTERNAL_TTS_STYLE] = normalized.styleInstructions
            preferences[EXTERNAL_TTS_ALLOW_HTTP] = normalized.allowHttp
            preferences[EXTERNAL_TTS_CONSENT_VERSION] = normalized.consentVersion
            preferences[EXTERNAL_TTS_CONSENT_ACCEPTED_AT] = normalized.consentAcceptedAt
            if (normalized.enabled &&
                normalized.consentVersion >= ExternalTtsConfig.CONSENT_VERSION
            ) {
                preferences[TTS_PROVIDER_SELECTION] = TtsProviderSelection.AiModel.storedValue
            }
        }
    }

    suspend fun saveCardOutlinesEnabled(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[CARD_OUTLINES_ENABLED] = enabled
        }
    }

    suspend fun disableExternalTts() {
        context.dataStore.edit { preferences ->
            preferences[EXTERNAL_TTS_ENABLED] = false
            val selected = TtsProviderSelection.fromStoredValue(preferences[TTS_PROVIDER_SELECTION])
            if (selected == TtsProviderSelection.AiModel) {
                preferences[TTS_PROVIDER_SELECTION] = TtsProviderSelection.SystemDefault.storedValue
            }
        }
    }

    // WebDAV
    suspend fun saveWebdavConfig(config: WebdavConfig) {
        val normalized = config.normalized()
        context.dataStore.edit { preferences ->
            preferences[WEBDAV_ENABLED] = normalized.enabled
            preferences[WEBDAV_SERVER_URL] = normalized.serverUrl
            preferences[WEBDAV_USERNAME] = normalized.username
            preferences[WEBDAV_SYNC_PATH] = normalized.syncPath
            preferences[WEBDAV_LAST_SYNC_TIME] = normalized.lastSyncTime
            preferences[WEBDAV_SYNC_MODE] = normalized.syncMode
            preferences[WEBDAV_SYNC_BOOK_FILES] = normalized.syncBookFiles
            preferences[WEBDAV_SYNC_BOOK_COVERS] = normalized.syncBookCovers
            preferences[WEBDAV_SYNC_PROFILE_SETTINGS] = normalized.syncProfileAndSettings
            preferences[WEBDAV_SYNC_LIBRARY_ORGANIZATION] = normalized.syncLibraryOrganization
            preferences[WEBDAV_SYNC_READING_DATA] = normalized.syncReadingData
            preferences[WEBDAV_SYNC_READING_PROGRESS_ONLY] = normalized.syncReadingProgressOnly
        }
    }

    suspend fun setWebdavSyncContent(content: WebdavSyncContent, enabled: Boolean) {
        context.dataStore.edit { preferences ->
            val key = when (content) {
                WebdavSyncContent.BOOK_FILES -> WEBDAV_SYNC_BOOK_FILES
                WebdavSyncContent.BOOK_COVERS -> WEBDAV_SYNC_BOOK_COVERS
                WebdavSyncContent.PROFILE_AND_SETTINGS -> WEBDAV_SYNC_PROFILE_SETTINGS
                WebdavSyncContent.LIBRARY_ORGANIZATION -> WEBDAV_SYNC_LIBRARY_ORGANIZATION
                WebdavSyncContent.READING_DATA -> WEBDAV_SYNC_READING_DATA
                WebdavSyncContent.READING_PROGRESS_ONLY -> WEBDAV_SYNC_READING_PROGRESS_ONLY
            }
            preferences[key] = enabled
        }
    }

    suspend fun saveWebdavSyncMode(mode: String) {
        context.dataStore.edit { preferences ->
            preferences[WEBDAV_SYNC_MODE] = mode
        }
    }

    suspend fun disableWebdav() {
        context.dataStore.edit { preferences ->
            preferences[WEBDAV_ENABLED] = false
        }
    }

    suspend fun clearWebdavConfig() {
        context.dataStore.edit { preferences ->
            preferences[WEBDAV_ENABLED] = false
            preferences.remove(WEBDAV_SERVER_URL)
            preferences.remove(WEBDAV_USERNAME)
            preferences.remove(WEBDAV_SYNC_PATH)
            preferences.remove(WEBDAV_LAST_SYNC_TIME)
            preferences.remove(WEBDAV_SYNCED_BOOK_IDS)
        }
    }

    suspend fun updateWebdavLastSyncTime(timeMillis: Long) {
        context.dataStore.edit { preferences ->
            preferences[WEBDAV_LAST_SYNC_TIME] = timeMillis
        }
    }

    suspend fun saveWebdavSyncedBookIds(ids: Set<String>) {
        context.dataStore.edit { preferences ->
            preferences[WEBDAV_SYNCED_BOOK_IDS] = ids.joinToString(",")
        }
    }

    suspend fun saveExternalTtsCacheLimitMb(limitMb: Int) {
        context.dataStore.edit { preferences ->
            preferences[EXTERNAL_TTS_CACHE_LIMIT_MB] = limitMb.coerceIn(
                ExternalTtsConfig.MIN_AUDIO_CACHE_LIMIT_MB,
                ExternalTtsConfig.MAX_AUDIO_CACHE_LIMIT_MB
            )
        }
    }

    override suspend fun saveExternalTtsResumePosition(position: ExternalTtsResumePosition) {
        val key = externalTtsResumeKey(position.bookId)
        val encoded = buildString {
            append("ch=${position.chapterIndex}|pg=${position.pageIndex}|off=${position.characterOffset}")
            if (position.clauseIndex > 0) append("|clause=${position.clauseIndex}")
            position.spokenCharacterOffset?.let { append("|spoken=$it") }
            position.pageFingerprint?.let { append("|page=$it") }
            position.cacheKey?.let { append("|cache=$it|frame=${position.pcmFrameOffset.coerceAtLeast(0L)}") }
        }
        context.dataStore.edit { preferences ->
            preferences[key] = encoded
        }
    }

    override suspend fun clearExternalTtsResumePosition(bookId: String) {
        val key = externalTtsResumeKey(bookId)
        context.dataStore.edit { preferences ->
            preferences.remove(key)
        }
    }

    private fun externalTtsResumeKey(bookId: String) =
        stringPreferencesKey("external_tts_resume_$bookId")

    private fun parseResumePosition(raw: String, bookId: String): ExternalTtsResumePosition? {
        return try {
            val parts = raw.split("|").associate { part ->
                val (key, value) = part.split("=", limit = 2)
                key to value
            }
            val pageFingerprint = parts["page"]?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
            val cacheKey = parts["cache"]?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
            if (parts.containsKey("page") && pageFingerprint == null) return null
            if (parts.containsKey("cache") && cacheKey == null) return null
            ExternalTtsResumePosition(
                bookId = bookId,
                chapterIndex = parts["ch"]?.toIntOrNull() ?: return null,
                pageIndex = parts["pg"]?.toIntOrNull() ?: return null,
                characterOffset = parts["off"]?.toIntOrNull() ?: return null,
                spokenCharacterOffset = parts["spoken"]?.toIntOrNull()?.takeIf { it >= 0 },
                clauseIndex = parts["clause"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                pageFingerprint = pageFingerprint,
                cacheKey = cacheKey,
                pcmFrameOffset = parts["frame"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            )
        } catch (_: Exception) { null }
    }

    suspend fun saveAppLanguage(language: String) {
        // 同步写入 SharedPreferences（供 attachBaseContext 同步读取）
        com.huangder.lumibooks.util.LocaleHelper.saveLanguage(context, language)
        context.dataStore.edit { preferences ->
            preferences[APP_LANGUAGE] = language
        }
    }

    suspend fun saveAvatarUri(uri: String) {
        context.dataStore.edit { preferences ->
            preferences[AVATAR_URI] = uri
        }
    }

    suspend fun addAuthorizedBookDirectory(uri: String) {
        context.dataStore.edit { preferences ->
            val directories = preferences[AUTHORIZED_BOOK_DIRECTORIES]
                .orEmpty()
                .lineSequence()
                .map(String::trim)
                .filter(String::isNotEmpty)
                .toMutableSet()
            directories += uri
            preferences[AUTHORIZED_BOOK_DIRECTORIES] = directories.sorted().joinToString("\n")
        }
    }

    suspend fun removeAuthorizedBookDirectory(uri: String) {
        context.dataStore.edit { preferences ->
            val directories = preferences[AUTHORIZED_BOOK_DIRECTORIES]
                .orEmpty()
                .lineSequence()
                .map(String::trim)
                .filter(String::isNotEmpty)
                .filterNot { it == uri }
                .distinct()
                .sorted()
                .toList()
            preferences[AUTHORIZED_BOOK_DIRECTORIES] = directories.joinToString("\n")
            if (preferences[EXTERNAL_IMPORT_DESTINATION] == uri) {
                preferences.remove(EXTERNAL_IMPORT_DESTINATION)
            }
        }
    }

    suspend fun saveNickname(name: String) {
        context.dataStore.edit { preferences ->
            preferences[NICKNAME] = name
        }
    }

    // 已接受的条款/政策版本
    val acceptedTermsVersion: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[ACCEPTED_TERMS_VERSION] ?: 0
    }

    val acceptedPrivacyVersion: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[ACCEPTED_PRIVACY_VERSION] ?: 0
    }

    internal val hasAcceptedBundledPolicies: Flow<Boolean> = context.dataStore.data.map { preferences ->
        (preferences[ACCEPTED_TERMS_VERSION] ?: 0) >= com.huangder.lumibooks.ui.settings.BundledPolicy.TERMS.version &&
            (preferences[ACCEPTED_PRIVACY_VERSION] ?: 0) >= com.huangder.lumibooks.ui.settings.BundledPolicy.PRIVACY.version
    }

    internal suspend fun acceptPolicyVersions(terms: Int? = null, privacy: Int? = null) {
        context.dataStore.edit { preferences ->
            if (terms != null) {
                preferences[ACCEPTED_TERMS_VERSION] = maxOf(terms, preferences[ACCEPTED_TERMS_VERSION] ?: 0)
            }
            if (privacy != null) {
                preferences[ACCEPTED_PRIVACY_VERSION] = maxOf(privacy, preferences[ACCEPTED_PRIVACY_VERSION] ?: 0)
            }
        }
    }

    /** 首次启动后标记已触发过启动检查（避免重复弹窗） */
    val hasCheckedUpdateOnStart: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[HAS_CHECKED_UPDATE_ON_START] ?: false
    }

    /** Acknowledged remote notice IDs; each notice ID is shown only once. */
    val acknowledgedNoticeIds: Flow<Set<String>> = context.dataStore.data.map { preferences ->
        preferences[ACKNOWLEDGED_NOTICE_IDS] ?: emptySet()
    }

    internal val receivedNotices: Flow<List<ReceivedNotice>> = context.dataStore.data
        .map { it[RECEIVED_NOTICES] }
        .distinctUntilChanged()
        .map(::decodeReceivedNotices)

    internal suspend fun recordReceivedNotice(notice: ReceivedNotice) {
        context.dataStore.edit { preferences ->
            val existing = decodeReceivedNotices(preferences[RECEIVED_NOTICES])
            if (existing.none { it.id == notice.id }) {
                preferences[RECEIVED_NOTICES] = encodeReceivedNotices(existing + notice)
            }
        }
    }

    /** App update versionCode ignored by the user. Same version will not auto-pop again. */
    val ignoredAppUpdateVersionCode: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[IGNORED_APP_UPDATE_VERSION_CODE] ?: 0L
    }

    /** Device-local update channel; stable unless the user opted into pre-releases. */
    val appUpdateChannel: Flow<UpdateChecker.Channel> = context.dataStore.data.map { preferences ->
        UpdateChecker.Channel.fromStorage(preferences[APP_UPDATE_CHANNEL])
    }

    suspend fun saveAppUpdateChannel(channel: UpdateChecker.Channel) {
        context.dataStore.edit { preferences ->
            preferences[APP_UPDATE_CHANNEL] = channel.storageValue
        }
    }

    suspend fun saveAcceptedTermsVersion(version: Int) {
        context.dataStore.edit { preferences ->
            preferences[ACCEPTED_TERMS_VERSION] = version
        }
    }

    suspend fun saveAcceptedPrivacyVersion(version: Int) {
        context.dataStore.edit { preferences ->
            preferences[ACCEPTED_PRIVACY_VERSION] = version
        }
    }

    suspend fun saveHasCheckedUpdateOnStart(checked: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[HAS_CHECKED_UPDATE_ON_START] = checked
        }
    }

    suspend fun acknowledgeNotice(id: String) {
        val normalized = id.trim()
        if (normalized.isBlank()) return
        context.dataStore.edit { preferences ->
            val existing = preferences[ACKNOWLEDGED_NOTICE_IDS] ?: emptySet()
            preferences[ACKNOWLEDGED_NOTICE_IDS] = existing + normalized
        }
    }

    suspend fun ignoreAppUpdate(versionCode: Long) {
        if (versionCode <= 0L) return
        context.dataStore.edit { preferences ->
            preferences[IGNORED_APP_UPDATE_VERSION_CODE] = versionCode
        }
    }

    private fun readThemeSuites(preferences: Preferences): List<ReaderThemeSuite> {
        val decoded = ReaderThemeSuiteCodec.decode(preferences[READER_THEME_SUITES])
        val version = preferences[READER_THEME_SUITES_VERSION] ?: 0
        // Before v6, the built-in sepia theme inherited the reflow serif in book layout.
        val suites = if (version < 6) {
            decoded.map { it.withPublisherFontForLegacySepia() }
        } else {
            decoded
        }
        return ReaderThemeSuites.normalized(
            suites.ifEmpty { ReaderThemeSuites.defaults() }
        )
    }

    private fun Preferences.toReaderThemeSettings(
        backgroundSelection: String = this[READER_BACKGROUND_SELECTION]
            ?: this[READER_THEME]
            ?: ReaderThemeSuites.DAY_ID
    ) = ReaderThemeSettings(
        backgroundSelection = backgroundSelection,
        backgroundColorSelection = this[READER_BACKGROUND_COLOR_SELECTION]
            ?: resolveLegacyBackgroundColorSelection(backgroundSelection),
        backgroundImageOpacity = this[READER_BACKGROUND_IMAGE_OPACITY] ?: 1f,
        backgroundImageBlurDp = this[READER_BACKGROUND_IMAGE_BLUR_DP] ?: 0f,
        textColor = this[READER_TEXT_COLOR],
        fontSize = this[FONT_SIZE] ?: 16f,
        fontType = this[FONT_TYPE] ?: "system",
        bodyFontWeight = this[BODY_FONT_WEIGHT_PRECISE]
            ?: (this[BODY_FONT_WEIGHT] ?: 400).toFloat(),
        lineHeight = this[LINE_HEIGHT] ?: 1.5f,
        letterSpacing = this[LETTER_SPACING] ?: 0f,
        textAlignment = ReaderTextAlignment.fromKey(this[TEXT_ALIGNMENT]),
        paragraphSpacing = this[PARAGRAPH_SPACING] ?: 2f,
        firstLineIndent = this[FIRST_LINE_INDENT] ?: 2f,
        marginLeft = this[MARGIN_LEFT] ?: this[MARGIN_HORIZ] ?: 38f,
        marginRight = this[MARGIN_RIGHT] ?: this[MARGIN_HORIZ] ?: 38f,
        marginTop = this[MARGIN_TOP] ?: this[MARGIN_VERT] ?: 64f,
        marginBottom = this[MARGIN_BOTTOM] ?: this[MARGIN_VERT] ?: 64f,
        cornerMargins = readerCornerMargins()
    )

    private fun MutablePreferences.updateActiveReaderThemeSuite(
        transform: ReaderThemeSettings.() -> ReaderThemeSettings
    ) {
        if (this[READER_THEME_SUITES] == null) return
        val suites = readThemeSuites(this)
        val activeId = this[ACTIVE_READER_THEME_SUITE_ID]
            ?.takeIf { id -> suites.any { it.id == id } }
            ?: ReaderThemeSuites.DAY_ID
        val updated = suites.map { suite ->
            if (suite.id == activeId) suite.copy(settings = suite.settings.transform()) else suite
        }
        this[READER_THEME_SUITES] = ReaderThemeSuiteCodec.encode(updated)
    }

    suspend fun exportPortablePreferences(deviceId: String): List<PortablePreference> {
        val result = mutableListOf<PortablePreference>()
        context.dataStore.edit { preferences ->
            val previous = parsePortablePreferenceMetadata(preferences[PORTABLE_PREFERENCE_METADATA])
            val now = System.currentTimeMillis()
            val current = preferences.asMap()
                .asSequence()
                .filter { (key, _) -> isPortablePreferenceKey(key.name) }
                .mapNotNull { (key, value) -> encodePortablePreference(key.name, value) }
                .associateBy { it.key }
            val metadata = JSONObject()
            for ((key, encoded) in current) {
                val fingerprint = encoded.portableFingerprint()
                val unchanged = previous[key]?.takeIf {
                    !it.deleted && encoded.matchesPortableFingerprint(it.fingerprint)
                }
                val updatedAt = unchanged?.updatedAt ?: now
                val owner = unchanged?.deviceId ?: deviceId
                result += encoded.copy(updatedAt = updatedAt, deviceId = owner)
                metadata.put(key, portablePreferenceMetadataJson(fingerprint, updatedAt, owner, false))
            }
            for ((key, old) in previous) {
                if (key in current || !isPortablePreferenceKey(key)) continue
                val updatedAt = if (old.deleted) old.updatedAt else now
                val owner = if (old.deleted) old.deviceId else deviceId
                result += PortablePreference(key, PortablePreference.TYPE_DELETED, "", updatedAt, owner)
                metadata.put(key, portablePreferenceMetadataJson("", updatedAt, owner, true))
            }
            preferences[PORTABLE_PREFERENCE_METADATA] = metadata.toString()
        }
        return result
    }

    suspend fun applyPortablePreferences(
        entries: List<PortablePreference>,
        expectedThemePreferences: List<PortablePreference>? = null
    ) {
        if (entries.isEmpty()) return
        val saved = context.dataStore.edit { preferences ->
            val alreadyUnlocked = preferences[LUMI_EASTER_EGG_UNLOCKED] == true
            val metadata = JSONObject(preferences[PORTABLE_PREFERENCE_METADATA] ?: "{}")
            val canApplyTheme = expectedThemePreferences == null || !entries.any { isReaderThemePreference(it.key) } ||
                preferences.themeFingerprints() == expectedThemePreferences
                    .filter { isReaderThemePreference(it.key) && !it.deleted }
                    .associate { it.key to it.portableFingerprint() }
            for (entry in entries) {
                if (!isPortablePreferenceKey(entry.key)) continue
                if (!canApplyTheme && isReaderThemePreference(entry.key)) continue
                val oldMetadata = metadata.optJSONObject(entry.key)
                val currentValue = preferences.asMap().entries
                    .firstOrNull { it.key.name == entry.key }
                    ?.let { (key, value) -> encodePortablePreference(key.name, value) }
                val previousFingerprint = oldMetadata?.optString("fingerprint")
                val currentFingerprint = currentValue?.let {
                    if (it.matchesPortableFingerprint(previousFingerprint)) previousFingerprint else it.portableFingerprint()
                }
                if (!shouldApplyIncomingPortablePreference(
                        hasPreviousMetadata = oldMetadata != null,
                        hasCurrentValue = currentValue != null,
                        currentFingerprint = currentFingerprint,
                        previousFingerprint = previousFingerprint,
                        previousWasDeleted = oldMetadata?.optBoolean("deleted") == true
                    )
                ) continue
                applyPortablePreference(preferences, entry)
                val fingerprint = if (entry.deleted) "" else entry.portableFingerprint()
                metadata.put(
                    entry.key,
                    portablePreferenceMetadataJson(
                        fingerprint,
                        entry.updatedAt,
                        entry.deviceId,
                        entry.deleted
                    )
                )
            }
            preferences[PORTABLE_PREFERENCE_METADATA] = metadata.toString()
            if (alreadyUnlocked) preferences[LUMI_EASTER_EGG_UNLOCKED] = true
            val unlocked = preferences[LUMI_EASTER_EGG_UNLOCKED] == true
            preferences[APP_THEME] = LumiEasterEgg.normalizeTheme(preferences[APP_THEME], unlocked)
            preferences[APP_ICON_STYLE] = AppIconStyle.normalize(preferences[APP_ICON_STYLE], unlocked)
        }
        LaunchThemeController.updateReduceTransparencySnapshot(
            context, saved[REDUCE_TRANSPARENCY_ENABLED] ?: false
        )
    }

    suspend fun replacePortablePreferences(entries: List<PortablePreference>, deviceId: String) {
        val incomingKeys = entries.mapTo(mutableSetOf()) { it.key }
        val removals = exportPortablePreferences(deviceId)
            .filterNot { it.key in incomingKeys }
            .map { PortablePreference(it.key, PortablePreference.TYPE_DELETED, "", System.currentTimeMillis(), deviceId) }
        applyPortablePreferences(entries + removals)
    }

    suspend fun readLegacyPortablePreferences(file: File, deviceId: String): List<PortablePreference> {
        if (!file.isFile) return emptyList()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        return try {
            val legacyStore = PreferenceDataStoreFactory.create(scope = scope) { file }
            val preferences = legacyStore.data.first()
            val timestamp = file.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
            preferences.asMap().mapNotNull { (key, value) ->
                if (!isPortablePreferenceKey(key.name)) null
                else encodePortablePreference(key.name, value)?.copy(updatedAt = timestamp, deviceId = deviceId)
            }
        } finally {
            scope.cancel()
        }
    }

    private fun encodePortablePreference(key: String, value: Any): PortablePreference? {
        val (type, encoded) = when (value) {
            is Boolean -> PortablePreference.TYPE_BOOLEAN to value.toString()
            is Int -> PortablePreference.TYPE_INT to value.toString()
            is Long -> PortablePreference.TYPE_LONG to value.toString()
            is Float -> PortablePreference.TYPE_FLOAT to value.toString()
            is Double -> PortablePreference.TYPE_DOUBLE to value.toString()
            is String -> PortablePreference.TYPE_STRING to value
            is Set<*> -> PortablePreference.TYPE_STRING_SET to JSONArray(
                value.filterIsInstance<String>().sorted()
            ).toString()
            else -> return null
        }
        return PortablePreference(key, type, encoded, 0L, "")
    }

    private fun applyPortablePreference(preferences: MutablePreferences, entry: PortablePreference) {
        if (entry.deleted) {
            val existing = preferences.asMap().keys.firstOrNull { it.name == entry.key }
            if (existing != null) {
                @Suppress("UNCHECKED_CAST")
                preferences.remove(existing as Preferences.Key<Any>)
            }
            return
        }
        when (entry.type) {
            PortablePreference.TYPE_BOOLEAN -> preferences[booleanPreferencesKey(entry.key)] =
                entry.value.toBooleanStrictOrNull() ?: return
            PortablePreference.TYPE_INT -> preferences[intPreferencesKey(entry.key)] =
                entry.value.toIntOrNull() ?: return
            PortablePreference.TYPE_LONG -> preferences[longPreferencesKey(entry.key)] =
                entry.value.toLongOrNull() ?: return
            PortablePreference.TYPE_FLOAT -> preferences[floatPreferencesKey(entry.key)] =
                entry.value.toFloatOrNull() ?: return
            PortablePreference.TYPE_DOUBLE -> preferences[doublePreferencesKey(entry.key)] =
                entry.value.toDoubleOrNull() ?: return
            PortablePreference.TYPE_STRING -> preferences[stringPreferencesKey(entry.key)] = entry.value
            PortablePreference.TYPE_STRING_SET -> {
                val array = runCatching { JSONArray(entry.value) }.getOrNull() ?: return
                preferences[stringSetPreferencesKey(entry.key)] = buildSet {
                    for (index in 0 until array.length()) add(array.optString(index))
                }
            }
        }
    }

    private fun isPortablePreferenceKey(key: String): Boolean {
        if (key.startsWith("local_replacement_rules_")) return false
        if (key.startsWith(SharedReplacementRules.LOCAL_KEY_PREFIX)) return false
        // Action ordering belongs to this installation, not to another device's progress.
        if (key.startsWith("local_book_position_use_")) return false
        if (key == resumableTtsBookKey.name) return false
        if (key == PORTABLE_PREFERENCE_METADATA.name) return false
        if (key == TTS_READER_RESUME_HINT_MIGRATED.name) return false
        if (key.startsWith("webdav_")) return false
        if (key.startsWith(com.huangder.lumibooks.reading.journal.ReadingJournalSettings.LOCAL_KEY_PREFIX)) return false
        if (key == AUTHORIZED_BOOK_DIRECTORIES.name || key == EXTERNAL_IMPORT_DESTINATION.name) return false
        if (key in nonPortablePreferenceKeys) return false
        return true
    }

    private fun portablePreferenceFingerprint(type: String, value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("$type\u0000$value".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun PortablePreference.portableFingerprint(): String =
        portablePreferenceFingerprint(type, withoutProcessedBackgrounds().value)

    private fun PortablePreference.matchesPortableFingerprint(fingerprint: String?): Boolean {
        val normalized = withoutProcessedBackgrounds()
        return portablePreferenceFingerprint(type, normalized.value) == fingerprint ||
            (normalized.value != value && portablePreferenceFingerprint(type, value) == fingerprint)
    }

    private fun Preferences.themeFingerprints(): Map<String, String> = asMap().entries
        .filter { (key, _) -> isReaderThemePreference(key.name) }
        .mapNotNull { (key, value) -> encodePortablePreference(key.name, value) }
        .associate { it.key to it.portableFingerprint() }

    private data class PortablePreferenceMetadata(
        val fingerprint: String,
        val updatedAt: Long,
        val deviceId: String,
        val deleted: Boolean
    )

    private fun parsePortablePreferenceMetadata(raw: String?): Map<String, PortablePreferenceMetadata> {
        val root = runCatching { JSONObject(raw ?: "{}") }.getOrElse { JSONObject() }
        return buildMap {
            for (key in root.keys()) {
                val item = root.optJSONObject(key) ?: continue
                put(
                    key,
                    PortablePreferenceMetadata(
                        fingerprint = item.optString("fingerprint"),
                        updatedAt = item.optLong("updatedAt"),
                        deviceId = item.optString("deviceId"),
                        deleted = item.optBoolean("deleted")
                    )
                )
            }
        }
    }

    private fun portablePreferenceMetadataJson(
        fingerprint: String,
        updatedAt: Long,
        deviceId: String,
        deleted: Boolean
    ) = JSONObject().apply {
        put("fingerprint", fingerprint)
        put("updatedAt", updatedAt)
        put("deviceId", deviceId)
        put("deleted", deleted)
    }

    private val nonPortablePreferenceKeys = setOf(
            "accepted_terms_version",
            "accepted_privacy_version",
            "has_checked_update_on_start",
            "acknowledged_notice_ids",
            RECEIVED_NOTICES.name,
            "ignored_app_update_version_code",
            "has_seen_welcome",
            "completed_welcome_install_time",
            "has_completed_welcome_language_setup",
            "builtin_guides_seeded_version",
            "mineru_consent_version",
            "mineru_consent_accepted_at",
            "external_tts_consent_version",
            "external_tts_consent_accepted_at",
            "preferred_tts_engine",
            "tts_floating_x_fraction",
            "tts_floating_y_fraction",
            "tts_floating_width_dp",
            "tts_floating_height_dp",
            "remote_font_versions",
            "bookshelf_last_filter",
            "bookshelf_last_folder_id"
        )

    private fun Preferences.resolveLegacyBackgroundColorSelection(selection: String): String {
        val preset = ReaderBackgroundPresetCodec.decode(this[CUSTOM_READER_BACKGROUNDS])
            .firstOrNull { it.selectionKey == selection }
        return when (preset?.type) {
            ReaderBackgroundType.COLOR -> selection
            ReaderBackgroundType.IMAGE -> ReaderThemeSuites.DAY_ID
            null -> selection.takeUnless { it.startsWith("custom:") } ?: ReaderThemeSuites.DAY_ID
        }
    }

    private fun MutablePreferences.applyReaderThemeSettings(settings: ReaderThemeSettings) {
        this[FONT_SIZE] = settings.fontSize
        this[LINE_HEIGHT] = settings.lineHeight
        this[LETTER_SPACING] = settings.letterSpacing
        this[TEXT_ALIGNMENT] = settings.textAlignment.key
        this[FONT_TYPE] = settings.fontType
        this[BODY_FONT_WEIGHT_PRECISE] = settings.bodyFontWeight
        this[BODY_FONT_WEIGHT] = settings.bodyFontWeight.roundToInt()
        this[MARGIN_LEFT] = settings.marginLeft
        this[MARGIN_RIGHT] = settings.marginRight
        this[MARGIN_TOP] = settings.marginTop
        this[MARGIN_BOTTOM] = settings.marginBottom
        this[MARGIN_HORIZ] = (settings.marginLeft + settings.marginRight) / 2f
        this[MARGIN_VERT] = (settings.marginTop + settings.marginBottom) / 2f
        applyReaderCornerMargins(settings.cornerMargins)
        this[PARAGRAPH_SPACING] = settings.paragraphSpacing
        this[FIRST_LINE_INDENT] = settings.firstLineIndent
        this[READER_BACKGROUND_SELECTION] = settings.backgroundSelection
        this[READER_BACKGROUND_COLOR_SELECTION] = settings.backgroundColorSelection
        this[READER_BACKGROUND_IMAGE_OPACITY] = settings.backgroundImageOpacity
        this[READER_BACKGROUND_IMAGE_BLUR_DP] = settings.backgroundImageBlurDp
        this[READER_THEME] = settings.backgroundSelection
            .takeIf { id -> id in ReaderThemeSuites.THEME_IDS }
            ?: ReaderThemeSuites.DAY_ID
        settings.textColor?.let { this[READER_TEXT_COLOR] = it }
            ?: remove(READER_TEXT_COLOR)

        if (settings.fontType.startsWith("custom:")) {
            val fontId = settings.fontType.removePrefix("custom:")
            CustomFontPresetCodec.decode(this[CUSTOM_FONTS])
                .firstOrNull { it.id == fontId }
                ?.path
                ?.let { this[CUSTOM_FONT_PATH] = it }
        }
    }

    /** 清除所有偏好设置 */
    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
        LaunchThemeController.updateReduceTransparencySnapshot(context, false)
        LaunchThemeController.updateWelcomeSnapshot(
            context = context,
            completedInstallTime = 0L,
            splashEnabled = true,
            hasCompletedLanguageSetup = false
        )
        LaunchThemeController.deferSplashEnabled(context, true)
    }
}
